// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.slideshow.SlideshowPhase
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import com.tinkernorth.trivia.core.slideshow.progressAt
import com.tinkernorth.trivia.core.slideshow.slideElapsedMs

/**
 * How much of the countdown bar is left at [nowMs], from 1 (the slide has just begun) to 0 (its time is
 * up). With [wholeSeconds], for a viewer who has turned animations off, the bar steps once a second
 * instead of draining smoothly.
 */
fun countdownLeft(
    state: SlideshowState,
    nowMs: Long,
    wholeSeconds: Boolean,
): Float {
    val sinceLastSecond = if (wholeSeconds) slideElapsedMs(state, nowMs) % MS_PER_SECOND else 0
    return 1f - progressAt(state, nowMs - sinceLastSecond)
}

/**
 * When the countdown bar must be drawn again: null while the show is not playing (the bar holds still),
 * 0 for the next frame when it drains smoothly, otherwise the milliseconds to its next whole-second step.
 */
fun countdownRedrawDelayMs(
    state: SlideshowState,
    nowMs: Long,
    wholeSeconds: Boolean,
): Long? {
    if (state.phase != SlideshowPhase.Playing) return null
    if (!wholeSeconds) return 0
    return MS_PER_SECOND - slideElapsedMs(state, nowMs) % MS_PER_SECOND
}

private const val MS_PER_SECOND = 1_000L
