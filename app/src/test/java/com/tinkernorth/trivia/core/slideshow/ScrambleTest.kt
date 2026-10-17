// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.content.isValidScramble
import com.tinkernorth.trivia.core.content.titleWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrambleTest {
    // ── The seed and the generator ──────────────────────────────────────────

    @Test
    fun `the seed hash gives the published FNV-1a test vectors`() {
        assertEquals(0xcbf29ce484222325UL, fnv1a64(""))
        assertEquals(0xaf63dc4c8601ec8cUL, fnv1a64("a"))
        assertEquals(0x85944171f73967e8UL, fnv1a64("foobar"))
    }

    @Test
    fun `the generator gives SplitMix64's reference numbers`() {
        val fromZero = SplitMix64(0UL)
        assertEquals(listOf(0xe220a8397b1dcdafUL, 0x6e789e6aa1b965f4UL, 0x06c45d188009454fUL), List(3) { fromZero.next() })
        val fromOther = SplitMix64(1_234_567UL)
        assertEquals(listOf(0x599ed017fb08fc85UL, 0x2c73f08458540fa5UL, 0x883ebce5a3f27c77UL), List(3) { fromOther.next() })
    }

    // ── Mixing ──────────────────────────────────────────────────────────────

    @Test
    fun `titles mix into the same tiles on every run and every device`() {
        // Worked out apart from this code, so a change to any step of the shuffle shows here.
        val expected =
            listOf(
                Triple("toy-story", "TOY STORY", listOf("YOT", "YOSTR")),
                Triple("q07", "THE LION KING", listOf("EHT", "INOL", "GINK")),
                Triple("walle", "WALL-E", listOf("WALE-L")),
                Triple("r2", "R2-D2 RETURNS", listOf("D2-R2", "UNRSRET")),
                Triple("dalmatians", "101 DALMATIANS", listOf("101", "ATDLAASMNI")),
                Triple("up", "UP", listOf("PU")),
                Triple("bugs", "A BUG'S LIFE", listOf("A", "BUS'G", "FIEL")),
                Triple("frozen-2", "FROZEN II", listOf("NOFERZ", "II")),
                Triple("q_42", "Inside Out", listOf("enIids", "tuO")),
            )
        for ((id, title, tiles) in expected) {
            assertEquals(title, tiles, mixedUpWords(id, title, null))
            assertEquals(title, tiles, mixedUpWords(id, title, null))
        }
    }

    @Test
    fun `every word that can change comes out changed and fair, whatever the question id`() {
        for (number in 0 until IDS) {
            TITLES.forEach { title -> assertChangedAndFair("q$number", title) }
        }
    }

    @Test
    fun `digits and punctuation keep their places`() {
        val title = "R2-D2 WALL-E 101 BUG'S"
        for (number in 0 until IDS) {
            for ((plain, mixed) in titleWords(title).zip(mixedUpWords("q$number", title, null))) {
                val fixed = plain.indices.filterNot { plain[it].isLetter() }
                assertEquals("q$number $plain", fixed.map(plain::get), fixed.map(mixed::get))
            }
        }
    }

    @Test
    fun `words with fewer than two different letters stay as they are`() {
        assertEquals(listOf("A", "OO", "2001", "!?"), mixedUpWords("q", "A OO 2001 !?", null))
    }

    @Test
    fun `a word whose shuffles keep giving it back is turned one place`() {
        // For this id all sixteen shuffles of AB come back as AB.
        assertEquals(listOf("BA"), mixedUpWords("q88819", "AB", null))
    }

    @Test
    fun `letters beyond the basic plane move whole`() {
        val first = String(Character.toChars(DOUBLE_STRUCK_A))
        val second = String(Character.toChars(DOUBLE_STRUCK_B))
        assertEquals(listOf(second + first), mixedUpWords("q", first + second, null))
    }

    // ── The pack's own tiles ────────────────────────────────────────────────

    @Test
    fun `the pack's own tiles are used when they are a fair mix`() {
        assertEquals(listOf("YOT", "TROYS"), mixedUpWords("toy-story", "TOY STORY", "YOT TROYS"))
        assertEquals(listOf("NAMOA"), mixedUpWords("moana", "MOANA", "  NAMOA "))
    }

    @Test
    fun `the pack's own tiles are ignored when they are not a fair mix`() {
        val mixedHere = mixedUpWords("toy-story", "TOY STORY", null)
        for (unfair in listOf("TOY STORY", "TOYSTORY", "YOT XTROS", "yot troys", "YO-T STORY", "")) {
            assertEquals(unfair, mixedHere, mixedUpWords("toy-story", "TOY STORY", unfair))
        }
    }

    private fun assertChangedAndFair(
        id: String,
        title: String,
    ) {
        val tiles = mixedUpWords(id, title, null)
        assertTrue("$id $title -> $tiles", isValidScramble(title, tiles.joinToString(" ")))
        val changeable = titleWords(title).zip(tiles).filter { (plain, _) -> plain.filter(Char::isLetter).toSet().size >= 2 }
        for ((plain, mixed) in changeable) {
            assertNotEquals("$id $title", plain, mixed)
        }
    }

    private companion object {
        const val IDS = 500
        const val DOUBLE_STRUCK_A = 0x1D538
        const val DOUBLE_STRUCK_B = 0x1D539
        val TITLES = listOf("TOY STORY", "UP", "COCO", "WALL-E", "R2-D2 RETURNS", "THE LION KING", "ZOOTOPIA", "A BUG'S LIFE")
    }
}
