// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideInkTest {
    private val colors = TINKERNORTH_SLIDE_THEME.colors

    @Test
    fun `round labels keep the preferred ink when it meets the normal text threshold`() {
        for (fill in colors.rounds.values + listOf(BLACK, WHITE)) {
            val preferred = inkOn(fill, colors)
            val chosen = readableInk(fill, preferred)
            assertTrue(contrastRatio(fill, chosen) >= 4.5)
            if (contrastRatio(fill, preferred) >= 4.5) assertEquals(preferred, chosen)
        }
    }

    @Test
    fun `the dark timer track has a visible boundary for its full interval`() {
        val outline = requireNotNull(countdownOutline(colors))
        assertTrue(contrastRatio(outline, colors.backgroundGradientEnd) >= 3.0)
        assertEquals(null, countdownOutline(colors.copy(timerTrack = WHITE)))
    }

    @Test
    fun `luminance runs from black to white`() {
        assertEquals(0.0, relativeLuminance(BLACK), DELTA)
        assertEquals(1.0, relativeLuminance(WHITE), DELTA)
        assertEquals(21.0, contrastRatio(BLACK, WHITE), DELTA)
        assertEquals(1.0, contrastRatio(NORD0, NORD0), DELTA)
    }

    @Test
    fun `contrast matches the brand's measured pairs`() {
        assertEquals(10.84, contrastRatio(NORD6, NORD0), 0.01)
        assertEquals(4.39, contrastRatio(0xFFD08770.toInt(), NORD0), 0.01)
        assertEquals(3.50, contrastRatio(0xFF5E81AC.toInt(), NORD6), 0.01)
    }

    @Test
    fun `the answer badges take the ink the brand lists for them`() {
        val expected = listOf(NORD0, NORD6, NORD0, NORD0)
        assertEquals(expected, colors.options.map { inkOn(it, colors) })
    }

    @Test
    fun `the round chips take the ink the brand lists for them`() {
        val light = setOf(RoundKey.MixedUpTitle, RoundKey.MysteryStar)
        for ((round, fill) in colors.rounds) {
            assertEquals(round.name, if (round in light) NORD6 else NORD0, inkOn(fill, colors))
        }
    }

    @Test
    fun `the rule reads any theme's own neutrals, whichever way round they are`() {
        val light = colors.copy(background = NORD6, backgroundGradientEnd = NORD6, surface = WHITE, onBackground = NORD0, onSurface = NORD0)
        assertEquals(NORD0, inkOn(0xFFEBCB8B.toInt(), light))
        assertEquals(WHITE, inkOn(0xFF5E81AC.toInt(), light))
    }

    @Test
    fun `a colour stands out on a card from 2 to 1, a different hue included`() {
        assertTrue("dark theme's deep blue tile ring, 2.5:1", standsOutOn(NORD10, NORD1))
        assertTrue("dark theme's paper quote marks", standsOutOn(NORD4, NORD1))
        assertFalse("light theme's paper on its white cards, 1.35:1", standsOutOn(NORD4, WHITE))
        assertFalse("light theme's yellow on its white cards, 1.56:1", standsOutOn(NORD13, WHITE))
    }

    @Test
    fun `a colour that would vanish gives way to the fallback`() {
        assertEquals(NORD13, visibleOn(NORD13, NORD1, NORD3))
        assertEquals(NORD3, visibleOn(NORD13, WHITE, NORD3))
    }

    private companion object {
        const val DELTA = 0.0001
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val NORD0 = 0xFF2E3440.toInt()
        const val NORD1 = 0xFF3B4252.toInt()
        const val NORD3 = 0xFF4C566A.toInt()
        const val NORD4 = 0xFFD8DEE9.toInt()
        const val NORD6 = 0xFFECEFF4.toInt()
        const val NORD10 = 0xFF5E81AC.toInt()
        const val NORD13 = 0xFFEBCB8B.toInt()
    }
}
