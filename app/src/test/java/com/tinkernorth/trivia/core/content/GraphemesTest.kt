// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import org.junit.Assert.assertEquals
import org.junit.Test

class GraphemesTest {
    @Test
    fun `letters are one each`() {
        assertEquals(listOf("U", "p", "!"), graphemesOf("Up!"))
    }

    @Test
    fun `an emoji with its variation selector is one`() {
        assertEquals(listOf("🏎️", "⚡"), graphemesOf("🏎️⚡"))
    }

    @Test
    fun `a skin tone, a flag and a joined pair are one each`() {
        assertEquals(listOf("👍🏽", "🇨🇦", "👩‍🚀"), graphemesOf("👍🏽🇨🇦👩‍🚀"))
    }

    @Test
    fun `no text is no graphemes`() {
        assertEquals(emptyList<String>(), graphemesOf(""))
    }
}
