// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

/**
 * If a question and its answer cannot both run in full before the movie, divide the available time
 * in their normal proportion. The slide timer and countdown keep running on the monotonic clock.
 */
internal fun SlideshowReduction.fitMovieWindow(
    remainingMs: Long,
    nowMs: Long,
): SlideshowReduction {
    val since = next.runningSinceMs ?: return this
    // Only a change to the playing slide needs a new limit. An early tick merely re-arms its
    // original timer, so waking it repeatedly cannot move the final answer later.
    if (effects.none { it is SlideshowEffect.Persist }) return this
    val slide = next.slides[next.index]
    val elapsed = (next.elapsedBeforeMs + nowMs - since).coerceIn(0, slide.durationMs)
    val left = slide.durationMs - elapsed
    val answer = if (slide.kind == SlideKind.Question) next.slides[next.index + 1].durationMs else 0L
    val window = remainingMs.coerceAtLeast(0)
    val limit = if (window < left + answer) elapsed + window * left / (left + answer) else null
    if (limit == null && next.slideLimitMs == null) return this

    val paced = next.copy(slideLimitMs = limit)
    val end = since + paced.slideDurationMs() - paced.elapsedBeforeMs
    return SlideshowReduction(
        paced,
        effects.map { effect ->
            when (effect) {
                is SlideshowEffect.ScheduleTick -> SlideshowEffect.ScheduleTick(end)
                is SlideshowEffect.Persist -> SlideshowEffect.Persist(checkNotNull(snapshotFrom(paced)))
                else -> effect
            }
        },
    )
}
