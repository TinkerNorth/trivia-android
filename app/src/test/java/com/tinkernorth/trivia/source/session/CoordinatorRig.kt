// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.content.Context
import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.source.store.SessionStore
import com.tinkernorth.trivia.source.store.SlideshowPreferences
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import io.mockk.every
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import java.io.File

/**
 * A SessionCoordinator on virtual time, with the real session store (over a map) and session folders
 * (under [root]), a stand-in for preparation and a music gateway that only listens. Each coordinator it
 * makes runs in its own process scope, and [restarted] ends that scope as a process death would.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CoordinatorRig(
    private val test: TestScope,
    val root: File,
) {
    val files = SessionFilesGateway({ root }) { Long.MAX_VALUE }
    private val prefsFile = mapBackedPrefs().first
    var store = SessionStore(prefsFile, APP_JSON)
        private set
    val music = FakeMusic()
    val prefetched = mutableListOf<List<File>>()
    val preferences = MutableStateFlow(SlideshowPreferences())
    val preparations = FakePreparations(files)
    private var process: CoroutineScope? = null

    var wallAdjustmentMs = 0L
    val wallNow: Long get() = now + wallAdjustmentMs

    val now: Long get() = T0 + test.testScheduler.currentTime

    fun coordinator(): SessionCoordinator {
        process?.cancel()
        val scope = CoroutineScope(test.backgroundScope.coroutineContext + SupervisorJob(test.backgroundScope.coroutineContext.job))
        process = scope
        val environment =
            SessionEnvironment(
                nowMs = { now },
                io = StandardTestDispatcher(test.testScheduler),
                json = APP_JSON,
                allowCleartext = true,
                builtInTheme = ::builtInTheme,
                wallNowMs = { wallNow },
            )
        return SessionCoordinator(store, files, preparations::prepare, music, { folder, pictures ->
            prefetched +=
                pictures.map { File(folder, it.name) }.distinct()
        }, preferences, scope, environment)
    }

    /** The process died and came back: everything it ran is gone, and the store is read from its file again. */
    fun restarted(): SessionCoordinator {
        process?.cancel()
        store = SessionStore(prefsFile, APP_JSON)
        return coordinator()
    }

    /** A coordinator whose night session waits on the ready card. */
    fun ready(): SessionCoordinator {
        val coordinator = coordinator()
        coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
        test.runCurrent()
        return coordinator
    }

    fun advance(ms: Long) {
        test.advanceTimeBy(ms)
        test.runCurrent()
    }

    fun folderOf(id: String): File = File(root, id)

    /** The snapshot the store holds now. */
    val stored: SessionSnapshot? get() = store.state.value

    val storedId: String? get() = stored?.sessionId

    /** From now on the session store's writes reach memory but never the disk. */
    fun failDiskWrites(beforeCommit: () -> Unit = {}) {
        val editor = prefsFile.getSharedPreferences(SessionStore.PREFS_NAME, Context.MODE_PRIVATE).edit()
        every { editor.commit() } answers {
            beforeCommit()
            false
        }
    }
}

internal val SessionCoordinator.phase: SessionPhase get() = state.value.phase

internal val SessionCoordinator.slide: Int? get() = state.value.currentSlide

internal val SessionCoordinator.sessionId: String? get() = state.value.session?.let { it.metadata.sessionId }

internal fun SessionCoordinator.slideDurationsMs(): List<Long> {
    val ui = state.value
    return ui.slideshow.slides.map(Slide::durationMs)
}
