// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.core.slideshow.SlideshowPhase
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountdownTest {
    // A 30 s slide, running since T0 with 10 s already behind it.
    private val playing = SlideshowState(SlideshowPhase.Playing, SLIDES, index = 0, elapsedBeforeMs = 10_000, runningSinceMs = T0)

    @Test
    fun `a playing bar drains smoothly with the time spent in the slide`() {
        assertEquals(1f - 10_500f / 30_000, countdownLeft(playing, T0 + 500, wholeSeconds = false), DELTA)
        assertEquals(0f, countdownLeft(playing, T0 + 20_000, wholeSeconds = false), DELTA)
    }

    @Test
    fun `without animations it steps once a whole second`() {
        assertEquals(1f - 10_000f / 30_000, countdownLeft(playing, T0 + 999, wholeSeconds = true), DELTA)
        assertEquals(1f - 11_000f / 30_000, countdownLeft(playing, T0 + 1_000, wholeSeconds = true), DELTA)
        assertEquals(0f, countdownLeft(playing, T0 + 25_000, wholeSeconds = true), DELTA)
    }

    @Test
    fun `a paused bar holds where it stopped, and a show not yet started is full`() {
        val paused = playing.copy(phase = SlideshowPhase.Paused, elapsedBeforeMs = 15_000, runningSinceMs = null)
        assertEquals(0.5f, countdownLeft(paused, T0 + 99_000, wholeSeconds = false), DELTA)
        assertEquals(0.5f, countdownLeft(paused, T0 + 99_000, wholeSeconds = true), DELTA)
        assertEquals(1f, countdownLeft(playing.copy(phase = SlideshowPhase.Ready, runningSinceMs = null), T0, wholeSeconds = false), DELTA)
    }

    @Test
    fun `a playing bar is drawn every frame, or at its next whole second without animations`() {
        assertEquals(0L, countdownRedrawDelayMs(playing, T0 + 500, wholeSeconds = false))
        assertEquals(500L, countdownRedrawDelayMs(playing, T0 + 500, wholeSeconds = true))
        assertEquals(1_000L, countdownRedrawDelayMs(playing, T0 + 2_000, wholeSeconds = true))
    }

    @Test
    fun `a bar that is not playing is not drawn again`() {
        for (phase in SlideshowPhase.entries - SlideshowPhase.Playing) {
            assertNull(phase.name, countdownRedrawDelayMs(playing.copy(phase = phase), T0, wholeSeconds = false))
        }
    }

    private companion object {
        const val T0 = 1_000_000L
        const val DELTA = 0.0001f
        val SLIDES = listOf(Slide(0, SlideKind.Question, 30_000), Slide(0, SlideKind.Answer, 30_000))
    }
}
