// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

// The slideshow as a pure reducer: every (phase x event) pair is total, `reduce` reads no clock and
// does no IO, and effects come back as data for the SessionCoordinator to run against the screen,
// the music, its one tick timer and the session store. Times are milliseconds on the monotonic
// clock the events carry. The transitions live in three files: this one (the session's life),
// SlideshowTiming.kt (the clock) and SlideshowMoves.kt (the host stepping through slides).
//
// Two rules earn a comment because getting either wrong drifts or stalls the show:
//   - Each slide starts at the previous slide's SCHEDULED end, never at the tick's `now`, so the
//     latency of 120 ticks never adds up; a tick that wakes before the end only re-arms the timer.
//   - Effects come in one fixed order: the music, the tick timer, the screen, prefetch, then the
//     record on disk. The tests pin the lists, so a reordering is a behaviour change.

enum class SlideshowPhase {
    Preparing, // nothing to show yet: the pack is being prepared or the session restored
    Ready, // prepared; the ready card waits for Start
    Playing,
    Paused,
    Finished, // past the last slide; the end screen shows
    Stopped, // the session is gone and every event is ignored
}

/** What happens after the last slide (Settings, "When the trivia ends"). */
enum class EndBehaviour {
    ShowEnd,
    StartOver,
}

data class SlideshowState(
    val phase: SlideshowPhase = SlideshowPhase.Preparing,
    val slides: List<Slide> = emptyList(),
    val index: Int = 0,
    // Time spent in the current slide before the running segment began.
    val elapsedBeforeMs: Long = 0,
    // When the running segment began; set only while Playing.
    val runningSinceMs: Long? = null,
    val endBehaviour: EndBehaviour = EndBehaviour.ShowEnd,
    // Brought by Prepared or Restore, so every Persist carries a whole snapshot.
    val session: SessionMetadata? = null,
    // The current slide shortened to leave room for the final answer before the movie.
    val slideLimitMs: Long? = null,
)

sealed interface SlideshowEvent {
    data class Prepared(
        val slides: List<Slide>,
        val session: SessionMetadata,
    ) : SlideshowEvent

    // Plays from the ready card's position: the first slide, or where a restored session stood.
    data class Start(
        val nowMs: Long,
    ) : SlideshowEvent

    // The tick timer fired; it may wake early or late.
    data class Tick(
        val nowMs: Long,
    ) : SlideshowEvent

    data class Pause(
        val nowMs: Long,
    ) : SlideshowEvent

    data class Resume(
        val nowMs: Long,
    ) : SlideshowEvent

    data class Next(
        val nowMs: Long,
    ) : SlideshowEvent

    data class Previous(
        val nowMs: Long,
    ) : SlideshowEvent

    data class StartOver(
        val nowMs: Long,
    ) : SlideshowEvent

    // A kept session after the process died; [slides] are rebuilt from its archived pack.
    data class Restore(
        val snapshot: SessionSnapshot,
        val slides: List<Slide>,
    ) : SlideshowEvent

    data object Stop : SlideshowEvent

    // Another app or the assistant took the audio.
    data class FocusLost(
        val nowMs: Long,
    ) : SlideshowEvent

    // The host changed Seconds per slide; [slides] is the same show with the new durations.
    data class DurationsChanged(
        val slides: List<Slide>,
        val nowMs: Long,
    ) : SlideshowEvent

    data class EndBehaviourChanged(
        val endBehaviour: EndBehaviour,
    ) : SlideshowEvent
}

sealed interface SlideshowEffect {
    data class ShowSlide(
        val index: Int,
    ) : SlideshowEffect

    data class Persist(
        val snapshot: SessionSnapshot,
    ) : SlideshowEffect

    data object MusicPlay : SlideshowEffect

    data object MusicPause : SlideshowEffect

    // The track from the top, playing.
    data object MusicRestart : SlideshowEffect

    data object MusicStop : SlideshowEffect

    // Decode the pictures of slide [fromIndex] and the one after it, and nothing further ahead.
    data class Prefetch(
        val fromIndex: Int,
    ) : SlideshowEffect

    // Arms the one tick timer for [atMs], replacing any pending tick; a time already past fires at once.
    data class ScheduleTick(
        val atMs: Long,
    ) : SlideshowEffect

    data object CancelTick : SlideshowEffect

    data object ShowEnd : SlideshowEffect

    // Delete the session's folder and its snapshot.
    data object DeleteSession : SlideshowEffect
}

data class SlideshowReduction(
    val next: SlideshowState,
    val effects: List<SlideshowEffect> = emptyList(),
)

internal fun reduce(
    state: SlideshowState,
    event: SlideshowEvent,
): SlideshowReduction =
    when (event) {
        is SlideshowEvent.Prepared -> prepared(state, event)
        is SlideshowEvent.Start -> start(state, event.nowMs)
        is SlideshowEvent.Tick -> tick(state, event.nowMs)
        is SlideshowEvent.Pause -> pause(state, event.nowMs)
        is SlideshowEvent.Resume -> resume(state, event.nowMs)
        is SlideshowEvent.Next -> next(state, event.nowMs)
        is SlideshowEvent.Previous -> previous(state, event.nowMs)
        is SlideshowEvent.StartOver -> startOver(state, event.nowMs)
        is SlideshowEvent.Restore -> restore(state, event)
        SlideshowEvent.Stop -> stop(state)
        // Losing the audio pauses exactly like the host pausing: only a playing show reacts.
        is SlideshowEvent.FocusLost -> pause(state, event.nowMs)
        is SlideshowEvent.DurationsChanged -> durationsChanged(state, event)
        is SlideshowEvent.EndBehaviourChanged -> endBehaviourChanged(state, event.endBehaviour)
    }

/** The slide comes on screen, and its pictures and the next slide's are decoded ahead. */
internal fun showing(index: Int): List<SlideshowEffect> = listOf(SlideshowEffect.ShowSlide(index), SlideshowEffect.Prefetch(index))

/** The record of [state] on disk; nothing when there is no session to keep. */
internal fun persisting(state: SlideshowState): List<SlideshowEffect> = listOfNotNull(snapshotFrom(state)?.let(SlideshowEffect::Persist))

private fun prepared(
    s: SlideshowState,
    event: SlideshowEvent.Prepared,
): SlideshowReduction {
    if (s.phase != SlideshowPhase.Preparing || event.slides.isEmpty()) return SlideshowReduction(s)
    val ready =
        s.copy(
            phase = SlideshowPhase.Ready,
            slides = event.slides,
            index = 0,
            elapsedBeforeMs = 0,
            runningSinceMs = null,
            session = event.session,
        )
    return SlideshowReduction(ready, listOf(SlideshowEffect.Prefetch(0)) + persisting(ready))
}

private fun start(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction =
    if (s.phase == SlideshowPhase.Ready) {
        playFrom(s, s.index, sinceMs = nowMs, elapsedMs = s.elapsedBeforeMs, music = SlideshowEffect.MusicPlay)
    } else {
        SlideshowReduction(s)
    }

// A kept session comes back where it stood, but never playing: the host presses play. Only a fresh
// state takes one, so a live session is never replaced by an older record of itself.
private fun restore(
    s: SlideshowState,
    event: SlideshowEvent.Restore,
): SlideshowReduction {
    if (s.phase != SlideshowPhase.Preparing || event.slides.isEmpty()) return SlideshowReduction(s)
    val snapshot = event.snapshot
    val index = snapshot.slideIndex.coerceIn(0, event.slides.lastIndex)
    val duration = event.slides[index].durationMs
    val limit = snapshot.slideLimitMs?.coerceIn(0, duration)
    val elapsed = snapshot.slideElapsedMs.coerceIn(0, limit ?: duration)
    val restored =
        s.copy(
            slides = event.slides,
            index = index,
            elapsedBeforeMs = elapsed,
            runningSinceMs = null,
            session = metadataOf(snapshot),
            slideLimitMs = limit,
        )
    return when (snapshot.status) {
        SessionStatus.Ready -> SlideshowReduction(restored.copy(phase = SlideshowPhase.Ready), listOf(SlideshowEffect.Prefetch(index)))
        SessionStatus.Playing, SessionStatus.Paused -> SlideshowReduction(restored.copy(phase = SlideshowPhase.Paused), showing(index))
        SessionStatus.Finished -> SlideshowReduction(restored.copy(phase = SlideshowPhase.Finished), listOf(SlideshowEffect.ShowEnd))
    }
}

private fun startOver(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction =
    when (s.phase) {
        SlideshowPhase.Ready, SlideshowPhase.Playing, SlideshowPhase.Paused, SlideshowPhase.Finished ->
            playFrom(
                s.copy(slides = (s.slides as? MovieSlides)?.atCycle(0) ?: s.slides),
                0,
                sinceMs = nowMs,
                music = SlideshowEffect.MusicRestart,
            )
        SlideshowPhase.Preparing, SlideshowPhase.Stopped -> SlideshowReduction(s)
    }

private fun stop(s: SlideshowState): SlideshowReduction =
    if (s.phase == SlideshowPhase.Stopped) {
        SlideshowReduction(s)
    } else {
        SlideshowReduction(
            SlideshowState(phase = SlideshowPhase.Stopped),
            listOf(SlideshowEffect.MusicStop, SlideshowEffect.CancelTick, SlideshowEffect.DeleteSession),
        )
    }

private fun endBehaviourChanged(
    s: SlideshowState,
    endBehaviour: EndBehaviour,
): SlideshowReduction =
    if (s.phase == SlideshowPhase.Stopped) SlideshowReduction(s) else SlideshowReduction(s.copy(endBehaviour = endBehaviour))
