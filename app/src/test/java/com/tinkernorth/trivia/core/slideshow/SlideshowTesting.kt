// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.model.SlideSeconds

// An arbitrary moment on the monotonic clock, far from zero so no time in a test is negative.
internal const val T0 = 1_000_000L

internal val SESSION =
    SessionMetadata(
        sessionId = "0d6f3c1e-5b7a-4c2d-9e8f-1a2b3c4d5e6f",
        packId = "space-explorers",
        packTitle = "Space Explorers",
        packVersionHash = "5f".repeat(32),
        createdAtMs = 1_760_000_000_000,
        themeChoice = "pack",
    )

// Three questions whose slides all differ in length, so a mixed-up index or duration shows.
internal val SLIDES =
    listOf(
        Slide(0, SlideKind.Question, 30_000),
        Slide(0, SlideKind.Answer, 20_000),
        Slide(1, SlideKind.Question, 45_000),
        Slide(1, SlideKind.Answer, 15_000),
        Slide(2, SlideKind.Question, 10_000),
        Slide(2, SlideKind.Answer, 5_000),
    )

/** The snapshot of [SESSION] standing at [slideIndex] of [SLIDES] (or a timeline with the given seconds). */
internal fun snapshotAt(
    status: SessionStatus,
    slideIndex: Int,
    slideElapsedMs: Long,
    questionSeconds: Int,
    answerSeconds: Int,
    questionCount: Int = 3,
): SessionSnapshot =
    SessionSnapshot(
        sessionId = SESSION.sessionId,
        packId = SESSION.packId,
        packTitle = SESSION.packTitle,
        packVersionHash = SESSION.packVersionHash,
        questionCount = questionCount,
        slideIndex = slideIndex,
        slideElapsedMs = slideElapsedMs,
        status = status,
        questionSeconds = questionSeconds,
        answerSeconds = answerSeconds,
        createdAtMs = SESSION.createdAtMs,
        themeChoice = SESSION.themeChoice,
    )

/** A show of [questions] questions whose slides all run [seconds]. */
internal fun evenSlides(
    questions: Int,
    seconds: Int,
): List<Slide> = timelineFor(List(questions) { QuestionDurations(SlideSeconds(seconds, seconds)) }, null)

/**
 * Plays the part of the SessionCoordinator for long runs: applies each event, keeps every effect,
 * and holds the one pending tick the effects asked for.
 */
internal class SlideshowRun(
    var state: SlideshowState,
) {
    val effects = mutableListOf<SlideshowEffect>()
    val scheduledTicks = mutableListOf<Long>()
    var pendingTickMs: Long? = null
        private set

    fun send(event: SlideshowEvent) {
        val reduction = reduce(state, event)
        state = reduction.next
        effects += reduction.effects
        reduction.effects.forEach(::track)
    }

    fun shownSlides(): List<Int> = effects.filterIsInstance<SlideshowEffect.ShowSlide>().map(SlideshowEffect.ShowSlide::index)

    private fun track(effect: SlideshowEffect) {
        when (effect) {
            is SlideshowEffect.ScheduleTick -> {
                pendingTickMs = effect.atMs
                scheduledTicks += effect.atMs
            }
            SlideshowEffect.CancelTick -> pendingTickMs = null
            else -> Unit
        }
    }
}
