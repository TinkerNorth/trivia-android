// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.util.Log
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.BUILT_IN_THEME_IDS
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.session.SlidePicture
import com.tinkernorth.trivia.core.session.effectiveTheme
import com.tinkernorth.trivia.core.session.encodeSessionAssets
import com.tinkernorth.trivia.core.session.keptSessionOf
import com.tinkernorth.trivia.core.session.pictureFilesOf
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect
import com.tinkernorth.trivia.core.slideshow.SlideshowEvent
import com.tinkernorth.trivia.core.slideshow.SlideshowPhase
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import com.tinkernorth.trivia.core.slideshow.musicVolume
import com.tinkernorth.trivia.core.slideshow.questionDurationsOf
import com.tinkernorth.trivia.core.slideshow.reduce
import com.tinkernorth.trivia.core.slideshow.timelineFor
import com.tinkernorth.trivia.source.media.BitmapLoader
import com.tinkernorth.trivia.source.music.MusicGateway
import com.tinkernorth.trivia.source.store.SessionStore
import com.tinkernorth.trivia.source.store.SlideshowPreferences
import com.tinkernorth.trivia.source.store.SlideshowPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the trivia session for the whole process, so turning the screen, a TV switching display modes or
 * the player screen coming back never stops or doubles the clock. It owns the slideshow machine's state
 * and runs its effects: the slide on screen, the snapshot in the session store, the music, the one tick
 * timer (a single delayed job per slide end, on the monotonic clock), decoding pictures ahead, and
 * deleting a session. It starts preparations and adopts what they make: a new session's READY snapshot
 * is written and made durable before the session it replaces is deleted, and a preparation cancelled or
 * failed leaves the old session as it was. A kept session is read back on demand, paused where it stood.
 * The Settings changes reach a live show: seconds per slide, the end behaviour, the music level and the
 * slide theme. Every command is safe from any thread.
 */
@Singleton
class SessionCoordinator internal constructor(
    private val store: SessionStore,
    private val files: SessionFilesGateway,
    private val prepare: suspend (PreparationRequest) -> PreparationResult,
    private val music: MusicGateway,
    private val prefetch: (File, List<SlidePicture>) -> Unit,
    private val preferences: StateFlow<SlideshowPreferences>,
    private val scope: CoroutineScope,
    private val environment: SessionEnvironment,
) {
    @Inject
    constructor(
        store: SessionStore,
        files: SessionFilesGateway,
        preparation: PreparationCoordinator,
        music: MusicGateway,
        bitmaps: BitmapLoader,
        preferences: SlideshowPreferencesStore,
        scope: CoroutineScope,
        environment: SessionEnvironment,
    ) : this(store, files, preparation::prepare, music, bitmaps::prefetch, preferences.state, scope, environment)

    private val lock = Any()
    private val uiState = MutableStateFlow(SessionUiModel())
    val state: StateFlow<SessionUiModel> = uiState.asStateFlow()

    // Everything below is guarded by lock.
    private var applied: SlideshowPreferences = preferences.value
    private var machine = SlideshowState(endBehaviour = applied.endBehaviour)
    private var loaded: LoadedSession? = null
    private var shownSlide: Int? = null
    private var tick: Job? = null
    private var restoring = false
    private var afterRestore: ((Long) -> SlideshowEvent)? = null
    private var preparation: Job? = null
    private var lastRequest: PreparationRequest? = null
    private var failure: PreparationFailure? = null

    // The app's own themes, read once off the main thread; until then a session shows its pack's theme.
    @Volatile private var builtInThemes: Map<String, SlideTheme> = emptyMap()

    init {
        music.setFocusLossListener(::onFocusLost)
        music.setTrackFailureListener(::onTrackFailed)
        scope.launch(environment.io) { readBuiltInThemes() }
        scope.launch { preferences.collect(::onPreferences) }
    }

    /** Prepares [entry]'s pack from [catalog] as a new session; a session already there waits, paused, until it is ready. */
    fun start(
        entry: PackEntry,
        catalog: Catalog,
    ) {
        val settings = preferences.value
        startPreparing(PreparationRequest(entry, catalog, settings.slideTheme, settings.secondsPerSlide))
    }

    /** Prepares the last pack again, after a failure. */
    fun retry() {
        synchronized(lock) { lastRequest }?.let(::startPreparing)
    }

    /** Abandons a preparation in progress, or its failure: its folder goes, and a session already there stays. */
    fun cancelPreparation() {
        synchronized(lock) {
            if (preparation == null && failure == null) return
            preparation?.cancel()
            preparation = null
            failure = null
            publishLocked()
        }
    }

    /** Plays from the ready card. */
    fun startPrepared() = dispatch(SlideshowEvent::Start)

    fun pause() = dispatch(SlideshowEvent::Pause)

    fun resume() = dispatchOrRestore(SlideshowEvent::Resume)

    fun next() = dispatch(SlideshowEvent::Next)

    fun previous() = dispatch(SlideshowEvent::Previous)

    fun startOver() = dispatchOrRestore(SlideshowEvent::StartOver)

    /** Another app or the assistant took the audio: the show pauses, as if the host had paused it. */
    fun onFocusLost() = dispatch(SlideshowEvent::FocusLost)

    /** The player screen went out of sight (Home, another app): the show pauses, and its exact place is saved. */
    fun onHostStopped() = dispatch(SlideshowEvent::Pause)

    /** Ends the trivia: the session, its snapshot and its folder go, and so does a preparation in progress. */
    fun stop() {
        synchronized(lock) {
            preparation?.cancel()
            preparation = null
            failure = null
            afterRestore = null
            if (loaded != null) dispatchLocked(SlideshowEvent.Stop) else forgetStoredLocked()
            publishLocked()
        }
    }

    /** Reads the kept session back, when there is one and none is on: it comes back paused where it stood. */
    fun restoreIfNeeded() = restore(then = null)

    // ── Commands into the machine ───────────────────────────────────────────

    private fun dispatch(event: (Long) -> SlideshowEvent) {
        synchronized(lock) {
            dispatchLocked(event(environment.nowMs()))
            publishLocked()
        }
    }

    // A command from the main menu may come before the kept session is read back: it is applied once it is.
    private fun dispatchOrRestore(event: (Long) -> SlideshowEvent) {
        val needsRestore = synchronized(lock) { loaded == null && store.state.value != null }
        if (needsRestore) restore(then = event) else dispatch(event)
    }

    private fun dispatchLocked(event: SlideshowEvent) {
        val reduction = reduce(machine, event)
        machine = reduction.next
        reduction.effects.forEach(::runLocked)
    }

    private fun runLocked(effect: SlideshowEffect) {
        when (effect) {
            is SlideshowEffect.ShowSlide -> shownSlide = effect.index
            is SlideshowEffect.Persist -> store.write(effect.snapshot)
            SlideshowEffect.MusicPlay -> music.play()
            SlideshowEffect.MusicPause -> music.pause()
            SlideshowEffect.MusicRestart -> music.restart()
            SlideshowEffect.MusicStop -> music.stop()
            is SlideshowEffect.Prefetch -> prefetchLocked(effect.fromIndex)
            is SlideshowEffect.ScheduleTick -> scheduleTickLocked(effect.atMs)
            SlideshowEffect.CancelTick -> cancelTickLocked()
            SlideshowEffect.ShowEnd -> shownSlide = null
            SlideshowEffect.DeleteSession -> deleteSessionLocked()
        }
    }

    // ── The tick ────────────────────────────────────────────────────────────

    private fun scheduleTickLocked(atMs: Long) {
        tick?.cancel()
        tick =
            scope.launch {
                delay((atMs - environment.nowMs()).coerceAtLeast(0))
                fireTick()
            }
    }

    private fun cancelTickLocked() {
        tick?.cancel()
        tick = null
    }

    private fun CoroutineScope.fireTick() {
        synchronized(lock) {
            // A tick cancelled or replaced while it waited for the lock no longer counts.
            if (!isActive) return
            dispatchLocked(SlideshowEvent.Tick(environment.nowMs()))
            publishLocked()
        }
    }

    // ── Preparing and adopting ──────────────────────────────────────────────

    private fun startPreparing(request: PreparationRequest) {
        synchronized(lock) {
            preparation?.cancel()
            lastRequest = request
            failure = null
            // A playing session waits, paused, until the new one is ready or the host gives up on it.
            dispatchLocked(SlideshowEvent.Pause(environment.nowMs()))
            preparation = scope.launch { prepareAndAdopt(request) }
            publishLocked()
        }
    }

    private suspend fun prepareAndAdopt(request: PreparationRequest) {
        val job = currentCoroutineContext().job
        when (val result = prepare(request)) {
            is PreparationResult.Prepared -> adopt(result.session, job)
            is PreparationResult.Failed ->
                synchronized(lock) {
                    if (preparation !== job) return
                    preparation = null
                    failure = result.failure
                    publishLocked()
                }
        }
    }

    private suspend fun adopt(
        prepared: PreparedSession,
        job: Job,
    ) {
        val newId = prepared.session.metadata.sessionId
        val replaced = synchronized(lock) { if (preparation === job) switchToLocked(prepared) else Abandoned }
        withContext(NonCancellable + environment.io) {
            when (replaced) {
                // Cancelled as it finished: the folder it handed over goes.
                Abandoned -> files.delete(newId)
                is Replaced -> {
                    // The old session's files go only once the new snapshot is on the disk.
                    val durable = store.flush()
                    val oldId = replaced.sessionId
                    if (durable && oldId != null && oldId != newId) files.delete(oldId)
                    files.release(newId)
                }
            }
        }
    }

    // The new session takes the old one's place; returns the session it replaced.
    private fun switchToLocked(prepared: PreparedSession): Replaced {
        val previous = loaded?.metadata?.sessionId ?: store.state.value?.sessionId
        preparation = null
        cancelTickLocked()
        shownSlide = null
        load(prepared.session)
        machine = SlideshowState(endBehaviour = applied.endBehaviour)
        dispatchLocked(SlideshowEvent.Prepared(slidesOf(prepared.session), prepared.session.metadata))
        publishLocked()
        Log.i(TAG, "session ready: ${prepared.session.pack.questions.size} questions")
        return Replaced(previous)
    }

    // ── Restoring ───────────────────────────────────────────────────────────

    private fun restore(then: ((Long) -> SlideshowEvent)?) {
        synchronized(lock) {
            if (loaded != null) {
                then?.let { dispatchLocked(it(environment.nowMs())) }
                publishLocked()
                return
            }
            val snapshot = store.state.value ?: return
            if (then != null) afterRestore = then
            if (restoring) return
            restoring = true
            publishLocked()
            scope.launch(environment.io) { finishRestore(snapshot) }
        }
    }

    private fun finishRestore(snapshot: SessionSnapshot) {
        val id = snapshot.sessionId
        val packBytes = files.read(id, PACK_FILE)
        val assetsBytes = files.read(id, ASSETS_FILE)
        val kept = keptSessionOf(snapshot, packBytes, assetsBytes, files.folderOf(id), environment.json, environment.allowCleartext)
        synchronized(lock) {
            restoring = false
            val stillKept = store.state.value?.sessionId == id && loaded == null
            when {
                // Stopped or replaced while it was being read.
                !stillKept -> Unit
                kept == null -> {
                    Log.w(TAG, "kept session could not be read back, dropped")
                    forgetStoredLocked()
                }
                else -> {
                    load(kept)
                    machine = SlideshowState(endBehaviour = applied.endBehaviour)
                    dispatchLocked(SlideshowEvent.Restore(snapshot, slidesOf(kept)))
                    afterRestore?.let { dispatchLocked(it(environment.nowMs())) }
                    Log.i(TAG, "session restored at slide ${machine.index}")
                }
            }
            afterRestore = null
            publishLocked()
        }
    }

    // ── Settings ────────────────────────────────────────────────────────────

    private fun onPreferences(settings: SlideshowPreferences) {
        synchronized(lock) {
            val before = applied
            applied = settings
            val session = loaded
            if (session != null && settings.musicLevel != before.musicLevel) music.setVolume(volumeFor(settings.musicLevel, session))
            if (settings.endBehaviour != before.endBehaviour) dispatchLocked(SlideshowEvent.EndBehaviourChanged(settings.endBehaviour))
            if (session != null && settings.secondsPerSlide != before.secondsPerSlide) {
                dispatchLocked(SlideshowEvent.DurationsChanged(slidesOf(session), environment.nowMs()))
            }
            publishLocked()
        }
    }

    private fun readBuiltInThemes() {
        val themes = BUILT_IN_THEME_IDS.mapNotNull { id -> environment.builtInTheme(id)?.let { id to it } }.toMap()
        synchronized(lock) {
            builtInThemes = themes
            publishLocked()
        }
    }

    // ── Sessions ────────────────────────────────────────────────────────────

    private fun load(session: LoadedSession) {
        loaded = session
        music.setTrack(session.musicFile)
        music.setVolume(volumeFor(applied.musicLevel, session))
    }

    private fun onTrackFailed(file: File) {
        val fallback =
            synchronized(lock) {
                val session = loaded ?: return
                if (file != session.musicFile) return
                val assets = session.assets.copy(music = null, report = session.assets.report.copy(musicFailed = true))
                session.copy(music = null, assets = assets).also {
                    load(it)
                    publishLocked()
                }
            }
        scope.launch(environment.io) {
            try {
                files.write(fallback.metadata.sessionId, ASSETS_FILE, encodeSessionAssets(fallback.assets, environment.json))
            } catch (_: IOException) {
                Log.w(TAG, "Bundled music choice could not be saved")
            }
        }
    }

    private fun slidesOf(session: LoadedSession): List<Slide> = timelineFor(questionDurationsOf(session.pack), applied.secondsPerSlide)

    private fun themeOf(session: LoadedSession): SlideTheme = effectiveTheme(applied.slideTheme, session.packTheme, builtInThemes::get)

    private fun prefetchLocked(fromIndex: Int) {
        val session = loaded ?: return
        val theme = themeOf(session)
        val slides = (fromIndex..fromIndex + 1).mapNotNull(machine.slides::getOrNull)
        val pictures =
            slides.flatMap { slide ->
                pictureFilesOf(session.pack.questions[slide.questionIndex], slide.kind, theme, session.assets)
            }
        prefetch(session.folder, pictures.distinct())
    }

    private fun deleteSessionLocked() {
        val id = loaded?.metadata?.sessionId ?: store.state.value?.sessionId
        loaded = null
        shownSlide = null
        store.clear()
        if (id != null) scope.launch(environment.io) { files.delete(id) }
        Log.i(TAG, "session stopped")
    }

    // The kept session, never read back, goes: its snapshot first, so a crash leaves only a folder to sweep.
    private fun forgetStoredLocked() {
        val id = store.state.value?.sessionId ?: return
        store.clear()
        scope.launch(environment.io) { files.delete(id) }
    }

    private fun publishLocked() {
        val session = loaded
        uiState.value =
            SessionUiModel(
                phase = phaseLocked(),
                slideshow = machine,
                session = session,
                theme = session?.let(::themeOf),
                currentSlide = shownSlide,
                failure = failure,
            )
    }

    private fun phaseLocked(): SessionPhase =
        when {
            preparation != null -> SessionPhase.Preparing
            failure != null -> SessionPhase.Failed
            restoring && loaded == null -> SessionPhase.Restoring
            else -> phaseOf(machine.phase)
        }
}

// What adopting a prepared session came to.
private sealed interface Adoption

// The preparation was cancelled or replaced as it finished.
private data object Abandoned : Adoption

// The new session is on; [sessionId] is the one it replaced, if any.
private data class Replaced(
    val sessionId: String?,
) : Adoption

private fun phaseOf(phase: SlideshowPhase): SessionPhase =
    when (phase) {
        SlideshowPhase.Preparing, SlideshowPhase.Stopped -> SessionPhase.None
        SlideshowPhase.Ready -> SessionPhase.Ready
        SlideshowPhase.Playing -> SessionPhase.Playing
        SlideshowPhase.Paused -> SessionPhase.Paused
        SlideshowPhase.Finished -> SessionPhase.Finished
    }

// The bundled track is normalised, so it plays at the level as it is; a pack's own track brings its gain.
private fun volumeFor(
    level: MusicLevel,
    session: LoadedSession,
): Float = musicVolume(level, session.music?.gainDb ?: 0f)

private const val TAG = "SessionCoordinator"
