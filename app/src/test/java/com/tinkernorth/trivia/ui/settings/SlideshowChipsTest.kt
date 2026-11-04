// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.slideshow.EndBehaviour
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SECONDS_PER_SLIDE_CHOICES
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlideshowChipsTest {
    @Test
    fun `every music level has its own chip, and each chip picks its level`() {
        val chips = MusicLevel.entries.map(::chipForMusic)

        assertEquals(MusicLevel.entries.size, chips.distinct().size)
        assertEquals(MusicLevel.entries, chips.map(::musicForChip))
    }

    @Test
    fun `seconds per slide offers the pack's own seconds, then every choice in order`() {
        val offered = SECONDS_CHIPS.map { (_, choice) -> choice.seconds }

        assertEquals(listOf(null) + SECONDS_PER_SLIDE_CHOICES, offered)
        assertEquals(SECONDS_CHIPS.size, SECONDS_CHIPS.map { it.first }.distinct().size)
    }

    @Test
    fun `each seconds chip picks its seconds, and a number not offered shows as the pack's own`() {
        (listOf(null) + SECONDS_PER_SLIDE_CHOICES).forEach { seconds ->
            assertEquals(SecondsChoice(seconds), secondsForChip(chipForSeconds(seconds)))
        }
        assertEquals(R.id.chipSecondsPack, chipForSeconds(25))
    }

    @Test
    fun `every end of the trivia and every slide theme has its own chip, and each chip picks it`() {
        assertEquals(EndBehaviour.entries, EndBehaviour.entries.map(::chipForEnd).map(::endForChip))
        assertEquals(SlideThemeChoice.entries, SlideThemeChoice.entries.map(::chipForTheme).map(::themeForChip))
    }

    @Test
    fun `an id from another row, or none, picks nothing`() {
        assertNull(musicForChip(null))
        assertNull(musicForChip(R.id.chipThemeDark))
        assertNull(secondsForChip(R.id.chipMusicOff))
        assertNull(endForChip(R.id.chipSecondsPack))
        assertNull(themeForChip(R.id.chipEndShow))
    }
}
