// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixedUpTitlesTest {
    @Test
    fun `words are runs of characters without a space`() {
        assertEquals(listOf("TOY", "STORY"), titleWords("  TOY   STORY "))
        assertEquals(listOf("WALL-E"), titleWords("WALL-E"))
        assertEquals(emptyList<String>(), titleWords("   "))
    }

    @Test
    fun `tiles are every character but the spaces, emoji counted once`() {
        assertEquals(8, tileCount(" TOY STORY "))
        assertEquals(2, tileCount("A🎬"))
    }

    @Test
    fun `a fair mix moves letters within their word and changes at least one word`() {
        assertTrue(isValidScramble("TOY STORY", "YOT YTROS"))
        assertTrue(isValidScramble("TOY STORY", "TOY YTROS"))
        assertTrue(isValidScramble("WALL-E", "LAWL-E"))
        assertTrue(isValidScramble("MOANA", "  NAMOA "))
    }

    @Test
    fun `a mix that changes nothing is not fair`() {
        assertFalse(isValidScramble("MOANA", "MOANA"))
        assertFalse(isValidScramble("UP", "UP"))
    }

    @Test
    fun `a mix with other letters, words or case is not fair`() {
        assertFalse(isValidScramble("MOANA", "NAMOX"))
        assertFalse(isValidScramble("TOY STORY", "TOYSTORY"))
        assertFalse(isValidScramble("Frozen", "ZORFEN"))
        assertFalse(isValidScramble("MOANA", "NAMOAA"))
    }

    @Test
    fun `a mix that moves a non-letter is not fair`() {
        assertFalse(isValidScramble("WALL-E", "WAL-LE"))
        assertFalse(isValidScramble("UP 2", "P2 U"))
        assertTrue(isValidScramble("UP 2", "PU 2"))
    }
}
