// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

// Next past the last slide ends the show as running out would: the end screen, or slide 0 again in a
// show that starts over (with the music from the top while playing; a paused show stays paused).
internal fun next(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction {
    val isLast = s.index == s.slides.lastIndex
    return when {
        s.phase != SlideshowPhase.Playing && s.phase != SlideshowPhase.Paused -> SlideshowReduction(s)
        !isLast -> moveTo(s, s.index + 1, nowMs)
        s.slides is MovieSlides -> moveTo(s.copy(slides = s.slides.atCycle(s.slides.cycle + 1)), 0, nowMs)
        s.endBehaviour == EndBehaviour.ShowEnd -> finish(s)
        s.phase == SlideshowPhase.Playing -> playFrom(s, 0, sinceMs = nowMs, music = SlideshowEffect.MusicRestart)
        else -> moveTo(s, 0, nowMs)
    }
}

// Previous on the first slide starts it again.
internal fun previous(
    s: SlideshowState,
    nowMs: Long,
): SlideshowReduction =
    if (s.phase == SlideshowPhase.Playing || s.phase == SlideshowPhase.Paused) {
        val slides = s.slides
        if (s.index == 0 && slides is MovieSlides && slides.cycle > 0) {
            moveTo(s.copy(slides = slides.atCycle(slides.cycle - 1)), slides.lastIndex, nowMs)
        } else {
            moveTo(s, (s.index - 1).coerceAtLeast(0), nowMs)
        }
    } else {
        SlideshowReduction(s)
    }

// Slide [index] from its start: playing on from [nowMs], or waiting there while paused.
private fun moveTo(
    s: SlideshowState,
    index: Int,
    nowMs: Long,
): SlideshowReduction {
    if (s.phase == SlideshowPhase.Playing) return playFrom(s, index, sinceMs = nowMs)
    val moved = s.copy(index = index, elapsedBeforeMs = 0, slideLimitMs = null)
    return SlideshowReduction(moved, showing(index) + persisting(moved))
}
