// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

/** How far into the current slide the show is at [nowMs]: frozen unless playing, and never past the slide's end. */
fun slideElapsedMs(
    state: SlideshowState,
    nowMs: Long,
): Long {
    val durationMs = state.slideDurationMs()
    val sinceMs = state.runningSinceMs
    val runningMs = if (state.phase == SlideshowPhase.Playing && sinceMs != null) nowMs - sinceMs else 0
    return (state.elapsedBeforeMs + runningMs).coerceIn(0, durationMs)
}

/** Plays slide [index] from [sinceMs] with [elapsedMs] of it already behind it, and shows it. */
internal fun playFrom(
    s: SlideshowState,
    index: Int,
    sinceMs: Long,
    elapsedMs: Long = 0,
    music: SlideshowEffect? = null,
): SlideshowReduction {
    val playing =
        s.copy(phase = SlideshowPhase.Playing, index = index, elapsedBeforeMs = elapsedMs, runningSinceMs = sinceMs, slideLimitMs = null)
    val endMs = sinceMs + s.slides[index].durationMs - elapsedMs
    return SlideshowReduction(playing, listOfNotNull(music, SlideshowEffect.ScheduleTick(endMs)) + showing(index) + persisting(playing))
}

internal fun tick(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction {
    val sinceMs = s.runningSinceMs
    if (s.phase != SlideshowPhase.Playing || sinceMs == null) return SlideshowReduction(s)
    val endMs = sinceMs + s.slideDurationMs() - s.elapsedBeforeMs
    // An early or spurious wake-up only re-arms the timer for the same end.
    return if (nowMs < endMs) SlideshowReduction(s, listOf(SlideshowEffect.ScheduleTick(endMs))) else advance(s, endMs, nowMs)
}

/** The end of the show: the last slide stays complete behind the end screen, and the music stops. */
internal fun finish(s: SlideshowState): SlideshowReduction {
    val last = if (s.slides is MovieSlides) s.index else s.slides.lastIndex
    val finished =
        s.copy(
            phase = SlideshowPhase.Finished,
            index = last,
            elapsedBeforeMs = if (s.slides is MovieSlides) s.slideDurationMs() else s.slides[last].durationMs,
            runningSinceMs = null,
        )
    val effects = listOf(SlideshowEffect.MusicStop, SlideshowEffect.CancelTick, SlideshowEffect.ShowEnd) + persisting(finished)
    return SlideshowReduction(finished, effects)
}

internal fun pause(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction {
    if (s.phase != SlideshowPhase.Playing) return SlideshowReduction(s)
    val paused = s.copy(phase = SlideshowPhase.Paused, elapsedBeforeMs = slideElapsedMs(s, nowMs), runningSinceMs = null)
    return SlideshowReduction(paused, listOf(SlideshowEffect.MusicPause, SlideshowEffect.CancelTick) + persisting(paused))
}

internal fun resume(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction {
    if (s.phase != SlideshowPhase.Paused) return SlideshowReduction(s)
    val playing = s.copy(phase = SlideshowPhase.Playing, runningSinceMs = nowMs)
    val remainingMs = s.slides[s.index].durationMs - s.elapsedBeforeMs
    val effects = listOf(SlideshowEffect.MusicPlay, SlideshowEffect.ScheduleTick(nowMs + remainingMs)) + persisting(playing)
    return SlideshowReduction(playing, effects)
}

// The same slides with new durations: the show stays on its slide, with the time already spent kept
// up to the new length. A playing slide that is now over ends at once through an immediate tick.
internal fun durationsChanged(
    s: SlideshowState,
    event: SlideshowEvent.DurationsChanged,
): SlideshowReduction {
    val isTheSameShow = event.slides.size == s.slides.size && event.slides.isNotEmpty()
    if (s.phase !in LIVE_PHASES || !isTheSameShow) return SlideshowReduction(s)
    val durationMs = event.slides[s.index].durationMs
    val elapsedMs = slideElapsedMs(s, event.nowMs).coerceAtMost(durationMs)
    if (s.phase != SlideshowPhase.Playing) {
        val kept = s.copy(slides = event.slides, elapsedBeforeMs = elapsedMs, slideLimitMs = null)
        return SlideshowReduction(kept, persisting(kept))
    }
    val playing = s.copy(slides = event.slides, elapsedBeforeMs = elapsedMs, runningSinceMs = event.nowMs, slideLimitMs = null)
    val effects = listOf(SlideshowEffect.ScheduleTick(event.nowMs + durationMs - elapsedMs)) + persisting(playing)
    return SlideshowReduction(playing, effects)
}

// Walks on from the slide that ended at [endedAtMs] to the slide [nowMs] falls in; each slide starts
// at the previous one's scheduled end, so a late tick costs no time. At most one lap: a slide reached
// that is already over too is due at once, and its immediate tick walks on from there.
private fun advance(
    s: SlideshowState,
    endedAtMs: Long,
    nowMs: Long,
): SlideshowReduction {
    var current = s
    var index = s.index
    var startMs = endedAtMs
    var restarted = false
    var steps = 0
    while (true) {
        val isLast = index == s.slides.lastIndex
        if (isLast) {
            val movie = current.slides as? MovieSlides
            when {
                movie != null -> current = current.copy(slides = movie.atCycle(movie.cycle + 1))
                s.endBehaviour == EndBehaviour.ShowEnd -> return finish(s)
                else -> restarted = true
            }
        }
        index = if (isLast) 0 else index + 1
        steps += 1
        val endMs = startMs + current.slides[index].durationMs
        val holdsNow = nowMs < endMs
        if (holdsNow || steps == s.slides.size) break
        startMs = endMs
    }
    return playFrom(current, index, sinceMs = startMs, music = SlideshowEffect.MusicRestart.takeIf { restarted })
}

private val LIVE_PHASES = setOf(SlideshowPhase.Ready, SlideshowPhase.Playing, SlideshowPhase.Paused, SlideshowPhase.Finished)
