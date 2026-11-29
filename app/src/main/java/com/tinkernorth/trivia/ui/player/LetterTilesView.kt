// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.tinkernorth.trivia.R

/**
 * How tiles are painted: a letter's tile in [fill], ringed in [stroke] when it has one, with the letter
 * in [ink]; a fixed character, which has no tile, in [fixedInk].
 */
data class TileLook(
    val fill: Int,
    val stroke: Int?,
    val ink: Int,
    val fixedInk: Int,
)

/**
 * A mixed-up title as letter tiles: every letter on a rounded square of its own, digits and punctuation
 * fixed in place without one, in a monospaced face so every tile is alike. The tiles are as large as the
 * view lets them be, on one row when they stay big enough and on two otherwise (tileLayoutOf).
 */
class LetterTilesView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val maxSize = resources.getDimension(R.dimen.slide_tile_max_size)
        private val minOneRow = resources.getDimension(R.dimen.slide_tile_min_one_row)
        private val ringWidth = resources.getDimension(R.dimen.slide_card_stroke)
        private val appTypeface: Typeface? = if (isInEditMode) null else ResourcesCompat.getFont(context, R.font.roboto_mono_bold)
        private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val box = RectF()
        private var words: List<List<Tile>> = emptyList()
        private var look = TileLook(fill = 0, stroke = null, ink = 0, fixedInk = 0)
        private var laidOut: TileLayout? = null

        /** Shows [words] painted in [look], in [typeface] (a theme's display face) or else the app's Roboto Mono Bold. */
        fun setTiles(
            words: List<List<Tile>>,
            look: TileLook,
            typeface: Typeface?,
        ) {
            if (words != this.words) {
                laidOut = null
                contentDescription = words.joinToString(" ") { word -> word.joinToString("") { it.text } }
            }
            this.words = words
            this.look = look
            letterPaint.typeface = typeface ?: appTypeface
            invalidate()
        }

        override fun onSizeChanged(
            width: Int,
            height: Int,
            oldWidth: Int,
            oldHeight: Int,
        ) {
            laidOut = null
        }

        override fun onDraw(canvas: Canvas) {
            val layout = laidOut ?: layoutForSize().also { laidOut = it }
            val size = layout.size
            if (size <= 0f) return
            val radius = size * CORNER
            letterPaint.textSize = size * LETTER
            val metrics = letterPaint.fontMetrics
            val baselineDrop = -(metrics.ascent + metrics.descent) / 2
            for (placement in layout.placements) {
                val left = paddingLeft + placement.left
                val top = paddingTop + placement.top
                if (placement.tile.letter) drawTile(canvas, left, top, size, radius)
                letterPaint.color = if (placement.tile.letter) look.ink else look.fixedInk
                canvas.drawText(placement.tile.text, left + size / 2, top + size / 2 + baselineDrop, letterPaint)
            }
        }

        private fun layoutForSize(): TileLayout =
            tileLayoutOf(
                words,
                width = (width - paddingLeft - paddingRight).toFloat(),
                height = (height - paddingTop - paddingBottom).toFloat(),
                maxSize = maxSize,
                minOneRow = minOneRow,
            )

        private fun drawTile(
            canvas: Canvas,
            left: Float,
            top: Float,
            size: Float,
            radius: Float,
        ) {
            box.set(left, top, left + size, top + size)
            tilePaint.color = look.fill
            canvas.drawRoundRect(box, radius, radius, tilePaint)
            val ring = look.stroke ?: return
            // The ring is drawn inside the tile's edge, so ringed and plain tiles are the same size.
            box.inset(ringWidth / 2, ringWidth / 2)
            ringPaint.color = ring
            ringPaint.strokeWidth = ringWidth
            canvas.drawRoundRect(box, radius, radius, ringPaint)
        }

        private companion object {
            // As parts of a tile's side: its corner radius and the letter's size.
            const val CORNER = 0.18f
            const val LETTER = 0.6f
        }
    }
