// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtboardFitTest {
    @Test
    fun `a 1080p TV shows the artboard at its own size over the whole screen`() {
        assertEquals(ArtboardFit(1f, 0f, 0f), artboardFitOf(1920, 1080, 1920, 1080))
    }

    @Test
    fun `a 4K TV shows it twice as large, still filling the screen`() {
        assertEquals(ArtboardFit(2f, 0f, 0f), artboardFitOf(3840, 2160, 1920, 1080))
    }

    @Test
    fun `a screen wider than 16 by 9 fits the height and leaves even bars at the sides`() {
        // A phone held sideways: 2424 by 1080 pixels at 2.625 pixels per dp, so the artboard is 2520 by 1418.
        val fit = artboardFitOf(2424, 1080, 2520, 1418)
        assertEquals(1080f / 1418, fit.scale, DELTA)
        assertEquals((2424 - 2520 * fit.scale) / 2, fit.left, DELTA)
        assertEquals(0f, fit.top, DELTA)
        assertEquals("the right bar matches the left one", fit.left, 2424 - (fit.left + 2520 * fit.scale), DELTA)
    }

    @Test
    fun `a screen taller than 16 by 9 fits the width and leaves even bars above and below`() {
        // The same phone held upright.
        val fit = artboardFitOf(1080, 2424, 2520, 1418)
        assertEquals(1080f / 2520, fit.scale, DELTA)
        assertEquals(0f, fit.left, DELTA)
        assertEquals((2424 - 1418 * fit.scale) / 2, fit.top, DELTA)
        assertEquals("the bottom bar matches the top one", fit.top, 2424 - (fit.top + 1418 * fit.scale), DELTA)
    }

    @Test
    fun `a 4 by 3 screen fits the width with bars above and below`() {
        val fit = artboardFitOf(1024, 768, 960, 540)
        assertEquals(1024f / 960, fit.scale, DELTA)
        assertEquals(0f, fit.left, DELTA)
        assertEquals((768 - 540 * 1024f / 960) / 2, fit.top, DELTA)
    }

    @Test
    fun `the artboard keeps its shape whatever the container`() {
        for ((width, height) in listOf(1920 to 1080, 2424 to 1080, 1080 to 2424, 1024 to 768, 1 to 1000, 1000 to 1)) {
            val fit = artboardFitOf(width, height, 1920, 1080)
            assertTrue("fits within $width x $height", 1920 * fit.scale <= width + DELTA && 1080 * fit.scale <= height + DELTA)
            assertTrue("touches two edges of $width x $height", fit.left < DELTA || fit.top < DELTA)
        }
    }

    @Test
    fun `nothing fits in an empty container or from an empty artboard`() {
        val nothing = ArtboardFit(0f, 0f, 0f)
        assertEquals(nothing, artboardFitOf(0, 1080, 1920, 1080))
        assertEquals(nothing, artboardFitOf(1920, 0, 1920, 1080))
        assertEquals(nothing, artboardFitOf(1920, 1080, 0, 1080))
        assertEquals(nothing, artboardFitOf(1920, 1080, 1920, 0))
    }

    private companion object {
        const val DELTA = 0.001f
    }
}
