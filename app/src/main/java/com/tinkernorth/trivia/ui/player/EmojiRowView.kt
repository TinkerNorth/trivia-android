// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import kotlin.math.max
import kotlin.math.min

/**
 * An emoji question's row: the pack's pictures side by side, all one size and as large as the row
 * allows, or the emoji as text in the text view the layout puts inside it. That view is inflated as an
 * AppCompatTextView, so once EmojiCompat has loaded it draws the emoji the device's own fonts lack.
 */
class EmojiRowView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : FrameLayout(context, attrs) {
        private val gap = resources.getDimension(R.dimen.slide_emoji_gap)
        private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val target = RectF()
        private var pictures: Array<Bitmap?> = emptyArray()
        private var text: TextView? = null

        init {
            setWillNotDraw(false)
        }

        override fun onFinishInflate() {
            super.onFinishInflate()
            text = (0 until childCount).map(::getChildAt).filterIsInstance<TextView>().firstOrNull()
        }

        /** Shows [emoji] as text. */
        fun showText(emoji: String) {
            contentDescription = null
            pictures = emptyArray()
            text?.isVisible = true
            text?.text = emoji
            invalidate()
        }

        /** Makes room for [count] pictures, each drawn when it arrives through [showPicture]. */
        fun showPictures(
            count: Int,
            emoji: String,
        ) {
            contentDescription = emoji
            if (pictures.size != count) pictures = arrayOfNulls(count)
            text?.isVisible = false
            invalidate()
        }

        /** Draws [picture] in place [index] of the row, or clears that place for null. */
        fun showPicture(
            index: Int,
            picture: Bitmap?,
        ) {
            if (index !in pictures.indices) return
            pictures[index] = picture
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val slots =
                emojiSlotsOf(
                    pictures.size,
                    width = (width - paddingLeft - paddingRight).toFloat(),
                    height = (height - paddingTop - paddingBottom).toFloat(),
                    gap = gap,
                )
            pictures.zip(slots).forEach { (picture, slot) ->
                if (picture != null) drawFitted(canvas, picture, paddingLeft + slot.left, paddingTop + slot.top, slot.size)
            }
        }

        // The whole picture, centred in its square, as large as the square allows.
        private fun drawFitted(
            canvas: Canvas,
            picture: Bitmap,
            left: Float,
            top: Float,
            size: Float,
        ) {
            val scale = min(size / picture.width, size / picture.height)
            val drawnWidth = picture.width * scale
            val drawnHeight = picture.height * scale
            target.set(0f, 0f, drawnWidth, drawnHeight)
            target.offset(left + (size - drawnWidth) / 2, top + (size - drawnHeight) / 2)
            canvas.drawBitmap(picture, null, target, picturePaint)
        }
    }

/** A square place in an emoji row: its top start corner and side, in pixels. */
data class EmojiSlot(
    val left: Float,
    val top: Float,
    val size: Float,
)

/**
 * The places of [count] pictures in a row [width] by [height]: squares [gap] apart, as large as both
 * the width and the height allow, the row centred both ways.
 */
fun emojiSlotsOf(
    count: Int,
    width: Float,
    height: Float,
    gap: Float,
): List<EmojiSlot> {
    if (count <= 0) return emptyList()
    val size = max(0f, min(height, (width - gap * (count - 1)) / count))
    val rowWidth = size * count + gap * (count - 1)
    val left = (width - rowWidth) / 2
    val top = (height - size) / 2
    return List(count) { index -> EmojiSlot(left + index * (size + gap), top, size) }
}
