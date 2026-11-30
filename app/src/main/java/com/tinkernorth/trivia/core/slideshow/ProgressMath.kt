// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

internal fun SlideshowState.slideDurationMs(): Long = slideLimitMs ?: slides.getOrNull(index)?.durationMs ?: 0

/**
 * How much of the current slide has run at [nowMs], from 0 to 1, for the countdown bar: 0 before the
 * show starts, frozen while paused, and 1 once the show has finished.
 */
fun progressAt(
    state: SlideshowState,
    nowMs: Long,
): Float {
    val durationMs = state.slideDurationMs()
    if (durationMs <= 0) return 0f
    return when (state.phase) {
        SlideshowPhase.Playing, SlideshowPhase.Paused -> slideElapsedMs(state, nowMs).toFloat() / durationMs
        SlideshowPhase.Finished -> 1f
        SlideshowPhase.Preparing, SlideshowPhase.Ready, SlideshowPhase.Stopped -> 0f
    }
}

/** How long the current slide still runs at [nowMs]; nothing while preparing, once finished or stopped. */
fun remainingInSlideMs(
    state: SlideshowState,
    nowMs: Long,
): Long {
    val durationMs = state.slideDurationMs()
    return if (state.phase in UNDERWAY) durationMs - slideElapsedMs(state, nowMs) else 0
}

/** How long the whole show still runs at [nowMs]: the rest of the current slide and every slide after it. */
fun remainingTotalMs(
    state: SlideshowState,
    nowMs: Long,
): Long = if (state.phase in UNDERWAY) remainingInSlideMs(state, nowMs) + state.slides.remainingAfter(state.index) else 0

/**
 * [durationMs] as the whole minutes of "About 38 minutes left" or "About 60 minutes": the nearest
 * minute, a half minute rounding up, and never 0 while any time is left.
 */
fun aboutMinutes(durationMs: Long): Int {
    if (durationMs <= 0) return 0
    val nearestMinutes = (durationMs + MS_PER_MINUTE / 2) / MS_PER_MINUTE
    return nearestMinutes.coerceAtLeast(1).toInt()
}

// The phases with time still to run: the ready card's whole show, and a show playing or paused.
private val UNDERWAY = setOf(SlideshowPhase.Ready, SlideshowPhase.Playing, SlideshowPhase.Paused)

private const val MS_PER_MINUTE = 60 * MS_PER_SECOND
