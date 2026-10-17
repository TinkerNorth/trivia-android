// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressMathTest {
    private val ready = SlideshowState(SlideshowPhase.Ready, SLIDES, session = SESSION)

    // Slide 2 runs 45 s; with 5 s banked and running since T0 it ends at T0 + 40 s.
    private val playing =
        SlideshowState(SlideshowPhase.Playing, SLIDES, index = 2, elapsedBeforeMs = 5_000, runningSinceMs = T0, session = SESSION)
    private val paused = SlideshowState(SlideshowPhase.Paused, SLIDES, index = 2, elapsedBeforeMs = 15_000, session = SESSION)
    private val finished = SlideshowState(SlideshowPhase.Finished, SLIDES, index = 5, elapsedBeforeMs = 5_000, session = SESSION)

    // ── The countdown bar ───────────────────────────────────────────────────

    @Test
    fun `nothing has run before the show starts or after it stops`() {
        for (state in listOf(SlideshowState(), ready, SlideshowState(phase = SlideshowPhase.Stopped))) {
            assertEquals(state.phase.name, 0f, progressAt(state, T0), 0f)
        }
    }

    @Test
    fun `a playing slide fills with the time spent in it`() {
        assertEquals(1f / 9, progressAt(playing, T0), DELTA)
        assertEquals(1f / 3, progressAt(playing, T0 + 10_000), DELTA)
        assertEquals(1f, progressAt(playing, T0 + 40_000), DELTA)
    }

    @Test
    fun `a playing slide stays within 0 and 1 whatever the clock says`() {
        assertEquals(1f, progressAt(playing, T0 + 99_000), 0f)
        assertEquals(0f, progressAt(playing, T0 - 99_000), 0f)
    }

    @Test
    fun `a paused slide stays where it stopped`() {
        assertEquals(1f / 3, progressAt(paused, T0), DELTA)
        assertEquals(1f / 3, progressAt(paused, T0 + 99_000), DELTA)
    }

    @Test
    fun `a finished show is full`() {
        assertEquals(1f, progressAt(finished, T0), 0f)
    }

    // ── Time left ───────────────────────────────────────────────────────────

    @Test
    fun `what is left of a slide counts down while playing and holds while paused`() {
        assertEquals(30_000L, remainingInSlideMs(playing, T0 + 10_000))
        assertEquals(0L, remainingInSlideMs(playing, T0 + 50_000))
        assertEquals(30_000L, remainingInSlideMs(paused, T0 + 99_000))
        assertEquals(30_000L, remainingInSlideMs(ready, T0))
    }

    @Test
    fun `the show left is the rest of the slide and every slide after it`() {
        assertEquals(30_000L + 15_000 + 10_000 + 5_000, remainingTotalMs(playing, T0 + 10_000))
        assertEquals(60_000L, remainingTotalMs(paused, T0))
        assertEquals(SLIDES.totalMs(), remainingTotalMs(ready, T0))
    }

    @Test
    fun `no time is left while preparing, once finished or once stopped`() {
        for (state in listOf(SlideshowState(), finished, SlideshowState(phase = SlideshowPhase.Stopped))) {
            assertEquals(state.phase.name, 0L, remainingInSlideMs(state, T0))
            assertEquals(state.phase.name, 0L, remainingTotalMs(state, T0))
        }
    }

    // ── About so many minutes ───────────────────────────────────────────────

    @Test
    fun `minutes round to the nearest, a half minute up, and never to 0 while time is left`() {
        val cases =
            listOf(
                0L to 0,
                -5L to 0,
                1L to 1,
                29_999L to 1,
                89_999L to 1,
                90_000L to 2,
                2_249_999L to 37,
                2_250_000L to 38,
                3_600_000L to 60,
            )
        for ((durationMs, minutes) in cases) {
            assertEquals(durationMs.toString(), minutes, aboutMinutes(durationMs))
        }
    }

    @Test
    fun `sixty questions read about 60 minutes on the ready card and about 38 minutes left 22 minutes in`() {
        val show = evenSlides(questions = 60, seconds = 30)
        val readyShow = SlideshowState(SlideshowPhase.Ready, show, session = SESSION)
        assertEquals(60, aboutMinutes(remainingTotalMs(readyShow, T0)))
        val twentyTwoMinutesIn = SlideshowState(SlideshowPhase.Playing, show, index = 44, runningSinceMs = T0, session = SESSION)
        assertEquals(38, aboutMinutes(remainingTotalMs(twentyTwoMinutesIn, T0)))
    }

    private companion object {
        const val DELTA = 0.0001f
    }
}
