// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class OptionGridTest {
    @Test
    fun `four cards fill two rows of two, A and B first`() {
        assertEquals(
            listOf(GridCell(0, 0, 392, 72), GridCell(408, 0, 392, 72), GridCell(0, 88, 392, 72), GridCell(408, 88, 392, 72)),
            optionCellsOf(count = 4, width = 800, rowHeight = 72, gap = 16),
        )
    }

    @Test
    fun `a third card alone on its row is centred and as large as the others`() {
        val cells = optionCellsOf(count = 3, width = 800, rowHeight = 72, gap = 16)
        assertEquals(listOf(GridCell(0, 0, 392, 72), GridCell(408, 0, 392, 72), GridCell(204, 88, 392, 72)), cells)
    }

    @Test
    fun `two cards share one row`() {
        assertEquals(
            listOf(GridCell(0, 0, 392, 72), GridCell(408, 0, 392, 72)),
            optionCellsOf(count = 2, width = 800, rowHeight = 72, gap = 16),
        )
    }

    @Test
    fun `a grid with no room gives empty cells rather than negative ones`() {
        assertEquals(0, optionCellsOf(count = 2, width = 10, rowHeight = 72, gap = 16).first().width)
    }
}
