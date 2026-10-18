// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.tinkernorth.trivia.R
import kotlin.math.max

/**
 * The answer cards of a multiple choice slide in two columns, in reading order (A and B first). Every
 * card is the same size, so none stands out as the answer; a third card alone on its row is centred
 * under the first two. A card keeps the height its layout gives it, and the grid is as tall as its rows.
 */
class OptionGridLayout
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : ViewGroup(context, attrs) {
        private val gap = resources.getDimensionPixelSize(R.dimen.slide_option_gap)
        private var rowHeight = 0

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val cards = shownCards()
            val cellWidth = cellWidthOf(width - paddingLeft - paddingRight, gap)
            rowHeight = 0
            for (card in cards) {
                card.measure(
                    MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY),
                    getChildMeasureSpec(heightMeasureSpec, paddingTop + paddingBottom, card.layoutParams.height),
                )
                rowHeight = max(rowHeight, card.measuredHeight)
            }
            val rows = rowCountOf(cards.size)
            val height = paddingTop + paddingBottom + rows * rowHeight + max(rows - 1, 0) * gap
            setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
        }

        override fun onLayout(
            changed: Boolean,
            left: Int,
            top: Int,
            right: Int,
            bottom: Int,
        ) {
            val cards = shownCards()
            val innerWidth = right - left - paddingLeft - paddingRight
            val cells = optionCellsOf(cards.size, innerWidth, rowHeight, gap)
            val mirrored = layoutDirection == LAYOUT_DIRECTION_RTL
            cards.zip(cells).forEach { (card, cell) ->
                // In a right-to-left language A starts at the right, as reading does.
                val cellLeft = if (mirrored) innerWidth - cell.left - cell.width else cell.left
                val x = paddingLeft + cellLeft
                val y = paddingTop + cell.top
                card.layout(x, y, x + cell.width, y + card.measuredHeight)
            }
        }

        // A grid is a frame, not a list: nothing inside it scrolls, so a press shows at once.
        override fun shouldDelayChildPressedState(): Boolean = false

        private fun shownCards(): List<View> = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }
    }

/** Where a card goes in an option grid: its top start corner and size, in pixels. */
data class GridCell(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * The cells of [count] cards in a grid [width] wide: two columns [gap] apart, rows [rowHeight] tall and
 * [gap] apart, filled in reading order; a card alone on the last row is centred.
 */
fun optionCellsOf(
    count: Int,
    width: Int,
    rowHeight: Int,
    gap: Int,
): List<GridCell> {
    val cellWidth = cellWidthOf(width, gap)
    return List(count) { index ->
        val row = index / COLUMNS
        val alone = index == count - 1 && count % COLUMNS == 1
        val left = if (alone) (width - cellWidth) / 2 else (index % COLUMNS) * (cellWidth + gap)
        GridCell(left, row * (rowHeight + gap), cellWidth, rowHeight)
    }
}

private fun cellWidthOf(
    width: Int,
    gap: Int,
): Int = max((width - gap) / COLUMNS, 0)

private fun rowCountOf(count: Int): Int = (count + COLUMNS - 1) / COLUMNS

private const val COLUMNS = 2
