// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColourParsingTest {
    @Test
    fun `a hex colour becomes an opaque argb int`() {
        assertEquals(0xFF2E3440.toInt(), parseColour("#2E3440"))
        assertEquals(0xFF000000.toInt(), parseColour("#000000"))
        assertEquals(0xFFFFFFFF.toInt(), parseColour("#FFFFFF"))
    }

    @Test
    fun `hex digits may be in any case`() {
        assertEquals(parseColour("#BF616A"), parseColour("#bf616a"))
        assertEquals(parseColour("#BF616A"), parseColour("#Bf616A"))
    }

    @Test
    fun `every other form is refused`() {
        val refused =
            listOf("#FFF", "#FF2E3440", "#AAB4C4FF", "red", " #3B4252", "#3B4252 ", "#GGGGGG", "2E3440", "", "#", "rgb(236, 239, 244)")
        refused.forEach { assertNull(it, parseColour(it)) }
    }

    @Test
    fun `only ascii hex digits count`() {
        assertNull(parseColour("#" + Char(0x0662) + "E3440"))
        assertNull(parseColour(Char(0xFF03) + "2E3440"))
    }
}
