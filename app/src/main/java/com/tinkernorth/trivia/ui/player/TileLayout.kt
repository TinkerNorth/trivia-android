// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import kotlin.math.max
import kotlin.math.min

/** Where a tile goes: the top start corner of its square, in pixels. */
data class TilePlacement(
    val left: Float,
    val top: Float,
    val tile: Tile,
)

/** Every tile of a title in place, all of them squares of [size] pixels. */
data class TileLayout(
    val size: Float,
    val placements: List<TilePlacement>,
)

/**
 * Lays [words] out as tiles in a box [width] by [height]: on one row, centred, when the tiles can be at
 * least [minOneRow] there; otherwise on whichever split into two rows lets them be largest, words kept
 * whole (a lone word too long for one row is split in two). Tiles are never larger than [maxSize]. Tiles
 * of a word sit a little apart, words further apart, and the rows are centred in the box.
 */
fun tileLayoutOf(
    words: List<List<Tile>>,
    width: Float,
    height: Float,
    maxSize: Float,
    minOneRow: Float,
): TileLayout {
    val words = words.filter { it.isNotEmpty() }
    if (words.isEmpty() || width <= 0f || height <= 0f) return TileLayout(0f, emptyList())
    val oneRow = listOf(words)
    val oneRowSize = sizeFor(oneRow, width, height, maxSize)
    val twoRows = twoRowSplitsOf(words).maxByOrNull { sizeFor(it, width, height, maxSize) }
    val rows =
        if (oneRowSize >= minOneRow || twoRows == null || sizeFor(twoRows, width, height, maxSize) <= oneRowSize) oneRow else twoRows
    return placed(rows, sizeFor(rows, width, height, maxSize), width, height)
}

// Every way to share the words between two rows, in order; a single word is split near its middle.
private fun twoRowSplitsOf(words: List<List<Tile>>): List<List<List<List<Tile>>>> {
    if (words.size == 1) {
        val word = words.single()
        if (word.size < 2) return emptyList()
        val half = (word.size + 1) / 2
        return listOf(listOf(listOf(word.take(half)), listOf(word.drop(half))))
    }
    return (1 until words.size).map { split -> listOf(words.take(split), words.drop(split)) }
}

// The largest tile that lets every row fit [width] and all the rows fit [height], at most [maxSize].
private fun sizeFor(
    rows: List<List<List<Tile>>>,
    width: Float,
    height: Float,
    maxSize: Float,
): Float {
    val widest = rows.maxOf(::unitsAcross)
    val tall = rows.size + (rows.size - 1) * ROW_GAP
    return min(maxSize, min(width / widest, height / tall))
}

// How wide a row is in tiles, the gaps counted as parts of a tile.
private fun unitsAcross(row: List<List<Tile>>): Float =
    row.sumOf { it.size + (it.size - 1) * TILE_GAP.toDouble() }.toFloat() + (row.size - 1) * WORD_GAP

private fun placed(
    rows: List<List<List<Tile>>>,
    size: Float,
    width: Float,
    height: Float,
): TileLayout {
    val rowStep = size * (1 + ROW_GAP)
    val blockHeight = rows.size * size + (rows.size - 1) * size * ROW_GAP
    var top = max(0f, (height - blockHeight) / 2)
    val placements = mutableListOf<TilePlacement>()
    for (row in rows) {
        var left = max(0f, (width - unitsAcross(row) * size) / 2)
        row.forEachIndexed { index, word ->
            if (index > 0) left += size * WORD_GAP
            word.forEachIndexed { position, tile ->
                if (position > 0) left += size * TILE_GAP
                placements += TilePlacement(left, top, tile)
                left += size
            }
        }
        top += rowStep
    }
    return TileLayout(size, placements)
}

// The gaps, as parts of a tile: between the tiles of a word, between words, and between rows.
private const val TILE_GAP = 0.12f
private const val WORD_GAP = 0.5f
private const val ROW_GAP = 0.24f
