// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileLayoutTest {
    @Test
    fun `a short title sits on one row, centred, its tiles as large as allowed`() {
        val layout = tileLayoutOf(listOf(word("WRECK"), word("IT")), width = 864f, height = 200f, maxSize = 72f, minOneRow = 48f)
        assertEquals(72f, layout.size)
        assertEquals(7, layout.placements.size)
        // Five tiles and four gaps of 0.12, a word gap of 0.5, then two tiles and a gap: 8.1 tiles across.
        assertEquals((864f - 8.1f * 72f) / 2, layout.placements.first().left, DELTA)
        assertEquals((200f - 72f) / 2, layout.placements.first().top, DELTA)
        val secondWord = layout.placements[5].left - layout.placements[4].left
        assertEquals(72f * 1.5f, secondWord, DELTA)
    }

    @Test
    fun `a long title takes two rows, split where its tiles can be largest`() {
        // 32 tiles in five words: one row would make them 23 pixels.
        val words = listOf("SUPERCALI", "FRAGILIS", "TICEXP", "IALI", "DOCIO").map(::word)
        val layout = tileLayoutOf(words, width = 864f, height = 300f, maxSize = 72f, minOneRow = 48f)
        // The first row holds the first two words: 17 tiles, 15 gaps and a word gap, 19.3 tiles across.
        assertEquals(864f / 19.3f, layout.size, DELTA)
        val tops = layout.placements.map { it.top }.distinct()
        assertEquals(2, tops.size)
        assertEquals(17, layout.placements.count { it.top == tops.first() })
    }

    @Test
    fun `a lone word too long for one row is split in two`() {
        val layout =
            tileLayoutOf(listOf(word("ABCDEFGHIJKLMNOPQRSTUVWXYZABCDEF")), width = 864f, height = 300f, maxSize = 72f, minOneRow = 48f)
        assertEquals(864f / 17.8f, layout.size, DELTA)
        assertEquals(
            2,
            layout.placements
                .map { it.top }
                .distinct()
                .size,
        )
    }

    @Test
    fun `the box's height caps the tiles, and one short row stays one row`() {
        val layout = tileLayoutOf(listOf(word("UP")), width = 864f, height = 40f, maxSize = 72f, minOneRow = 48f)
        assertEquals(40f, layout.size)
        assertEquals(
            1,
            layout.placements
                .map { it.top }
                .distinct()
                .size,
        )
    }

    @Test
    fun `fixed characters keep their place in the row`() {
        val placements = tileLayoutOf(listOf(word("WALL-E")), width = 864f, height = 200f, maxSize = 72f, minOneRow = 48f).placements
        assertEquals(listOf(true, true, true, true, false, true), placements.map { it.tile.letter })
        assertTrue(placements.zipWithNext().all { (first, next) -> next.left > first.left })
    }

    @Test
    fun `nothing to lay out, or no room, gives no tiles`() {
        assertEquals(TileLayout(0f, emptyList()), tileLayoutOf(emptyList(), width = 864f, height = 200f, maxSize = 72f, minOneRow = 48f))
        assertEquals(
            TileLayout(0f, emptyList()),
            tileLayoutOf(listOf(word("UP")), width = 0f, height = 200f, maxSize = 72f, minOneRow = 48f),
        )
    }

    private fun word(text: String): List<Tile> = text.map { Tile(it.toString(), it.isLetter()) }

    private companion object {
        const val DELTA = 0.01f
    }
}
