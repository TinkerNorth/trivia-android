// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.content.res.Resources
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.session.PictureSlot
import com.tinkernorth.trivia.core.slideshow.SlideKind
import java.io.File
import kotlin.math.ceil
import kotlin.math.min

data class BitmapRequest(
    val file: File,
    val widthPx: Int,
    val heightPx: Int,
    val fitInside: Boolean = false,
)

/** The artboard is uniformly scaled in the landscape player, including on a portrait phone. */
internal class SlidePictureSize(
    private val resources: Resources,
) {
    fun request(
        file: File,
        slot: PictureSlot,
    ): BitmapRequest {
        val metrics = resources.displayMetrics
        val boardWidth = dimension(R.dimen.slide_board_width)
        val boardHeight = dimension(R.dimen.slide_board_height)
        val scale =
            min(
                maxOf(metrics.widthPixels, metrics.heightPixels) / boardWidth,
                minOf(metrics.widthPixels, metrics.heightPixels) / boardHeight,
            )

        fun pixels(unscaled: Float): Int = ceil(unscaled * scale).toInt().coerceAtLeast(1)
        val side =
            when (slot) {
                PictureSlot.Background -> return BitmapRequest(file, pixels(boardWidth), pixels(boardHeight))
                PictureSlot.Decoration -> dimension(R.dimen.slide_decoration_size)
                PictureSlot.Pictogram -> dimension(R.dimen.slide_medallion_size) - 2 * dimension(R.dimen.slide_medallion_inset)
                PictureSlot.Portrait -> dimension(R.dimen.slide_star_medallion_size)
                is PictureSlot.Emoji -> emojiSide(boardWidth, slot)
            }
        return BitmapRequest(file, pixels(side), pixels(side), fitInside = slot != PictureSlot.Portrait)
    }

    private fun emojiSide(
        boardWidth: Float,
        slot: PictureSlot.Emoji,
    ): Float {
        val question = slot.kind == SlideKind.Question
        val padding = if (question) dimension(R.dimen.slide_card_padding) else 0f
        val height = dimension(if (question) R.dimen.slide_emoji_box_height else R.dimen.slide_emoji_row_small_height) - 2 * padding
        val width = boardWidth - 2 * (dimension(R.dimen.slide_margin_horizontal) + padding)
        val count = slot.count.coerceAtLeast(1)
        return min(height, (width - (count - 1) * dimension(R.dimen.slide_emoji_gap)) / count)
    }

    private fun dimension(id: Int): Float = resources.getDimension(id)
}
