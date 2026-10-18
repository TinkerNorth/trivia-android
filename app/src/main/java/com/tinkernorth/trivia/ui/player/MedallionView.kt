// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.Focus
import kotlin.math.max
import kotlin.math.min

/**
 * How a medallion is painted: its [ring]; the [disc] behind the picture (the theme's silhouette
 * backdrop); the [silhouette] colour a mask is filled with and the question mark and initials are
 * written in; and the [typeface] they are written in, a theme's display face or null for the app's
 * Roboto Mono Bold.
 */
data class MedallionLook(
    val ring: Int,
    val disc: Int,
    val silhouette: Int,
    val typeface: Typeface?,
)

/**
 * A mystery star's medallion: a disc in the theme's backdrop colour inside a ring, showing the star as
 * its [StarPicture] says. A silhouette is its mask filled with the silhouette colour, under a large
 * question mark in the disc's colour outlined in the silhouette's, which reads over the shape and over
 * the disc alike; with no shape the question mark stands alone in the silhouette colour. A cutout
 * stands on the disc, a photo fills it, and initials are written on it. A picture shows the square
 * portraitCropOf picks, cut to the circle, so a silhouette and the cutout it was made from line up
 * exactly. The decoded picture arrives through [setPicture].
 */
class MedallionView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val ringWidth = resources.getDimension(R.dimen.slide_star_ring)
        private val appTypeface: Typeface? = if (isInEditMode) null else ResourcesCompat.getFont(context, R.font.roboto_mono_bold)
        private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val outlinePaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
            }
        private val pictureMatrix = Matrix()
        private val glyphBounds = Rect()
        private var picture: StarPicture = StarPicture.Unknown
        private var look = MedallionLook(ring = 0, disc = 0, silhouette = 0, typeface = null)
        private var tint: ColorFilter? = null
        private var bitmap: Bitmap? = null

        /** Shows [picture] painted in [look]; the picture it names comes through [setPicture]. */
        fun show(
            picture: StarPicture,
            look: MedallionLook,
        ) {
            if (picture == this.picture && look == this.look) return
            if (look.silhouette != this.look.silhouette || tint == null) {
                tint = PorterDuffColorFilter(look.silhouette, PorterDuff.Mode.SRC_IN)
            }
            this.picture = picture
            this.look = look
            val typeface = look.typeface ?: appTypeface
            glyphPaint.typeface = typeface
            outlinePaint.typeface = typeface
            updateShader()
            invalidate()
        }

        /** The decoded mask, cutout or photo the picture names, or null while there is none to draw. */
        fun setPicture(bitmap: Bitmap?) {
            if (bitmap === this.bitmap) return
            this.bitmap = bitmap
            updateShader()
            invalidate()
        }

        override fun onSizeChanged(
            width: Int,
            height: Int,
            oldWidth: Int,
            oldHeight: Int,
        ) {
            updateShader()
        }

        override fun onDraw(canvas: Canvas) {
            val outer = outerRadius()
            if (outer <= 0f) return
            val ring = ringOf(outer)
            val inner = outer - ring
            discPaint.color = look.disc
            canvas.drawCircle(centreX(), centreY(), outer - ring / 2, discPaint)
            if (picturePaint.shader != null) {
                picturePaint.colorFilter = if (picture is StarPicture.Silhouette) tint else null
                // Half under the ring, so no sliver of the disc shows between the picture and the ring.
                canvas.drawCircle(centreX(), centreY(), inner + ring / 2, picturePaint)
            }
            drawWriting(canvas, inner)
            ringPaint.color = look.ring
            ringPaint.strokeWidth = ring
            canvas.drawCircle(centreX(), centreY(), outer - ring / 2, ringPaint)
        }

        // The question mark or the initials, centred on their ink rather than on their line.
        private fun drawWriting(
            canvas: Canvas,
            inner: Float,
        ) {
            val writing = picture
            val text =
                when (writing) {
                    is StarPicture.Silhouette, StarPicture.Unknown -> QUESTION_MARK
                    is StarPicture.Initials -> writing.text
                    is StarPicture.Cutout, is StarPicture.Photo -> return
                }
            if (text.isEmpty()) return
            glyphPaint.textSize = inner * (if (writing is StarPicture.Initials) INITIALS_SIZE else QUESTION_SIZE)
            val widest = inner * WRITING_WIDTH
            val measured = glyphPaint.measureText(text)
            if (measured > widest) glyphPaint.textSize *= widest / measured
            glyphPaint.getTextBounds(text, 0, text.length, glyphBounds)
            val x = centreX() - glyphBounds.exactCenterX()
            val y = centreY() - glyphBounds.exactCenterY()
            if (writing is StarPicture.Silhouette) {
                outlinePaint.textSize = glyphPaint.textSize
                outlinePaint.strokeWidth = glyphPaint.textSize * OUTLINE
                outlinePaint.color = look.silhouette
                canvas.drawText(text, x, y, outlinePaint)
                glyphPaint.color = look.disc
            } else {
                glyphPaint.color = look.silhouette
            }
            canvas.drawText(text, x, y, glyphPaint)
        }

        // The picture as a shader that maps its crop onto the circle inside the ring.
        private fun updateShader() {
            val bitmap = bitmap
            val focus = focusOf(picture)
            val outer = outerRadius()
            if (bitmap == null || focus == null || outer <= 0f) {
                picturePaint.shader = null
                return
            }
            val inner = outer - ringOf(outer)
            val crop = portraitCropOf(bitmap.width, bitmap.height, focus)
            val scale = 2 * inner / crop.size
            pictureMatrix.setScale(scale, scale)
            pictureMatrix.postTranslate(centreX() - inner - crop.left * scale, centreY() - inner - crop.top * scale)
            picturePaint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(pictureMatrix) }
        }

        private fun outerRadius(): Float = max(0, min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)) / 2f

        private fun ringOf(outer: Float): Float = min(ringWidth, outer / 2)

        private fun centreX(): Float = paddingLeft + (width - paddingLeft - paddingRight) / 2f

        private fun centreY(): Float = paddingTop + (height - paddingTop - paddingBottom) / 2f

        private companion object {
            const val QUESTION_MARK = "?"

            // As parts of the radius inside the ring: the question mark's size, the initials' largest
            // size, the widest either may be, and the question mark's outline (of its size).
            const val QUESTION_SIZE = 1.0f
            const val INITIALS_SIZE = 0.8f
            const val WRITING_WIDTH = 1.3f
            const val OUTLINE = 0.08f
        }
    }

/** The square of a picture a medallion shows: its top start corner and its side, in the picture's pixels. */
data class PortraitCrop(
    val left: Float,
    val top: Float,
    val size: Float,
)

/**
 * The square of a [widthPx] by [heightPx] picture a medallion shows: as large as the picture allows,
 * and centred on the face at [focus] as far as the picture's edges let it be, so a portrait is never
 * padded or squashed. A square picture is shown whole, whatever its focus.
 */
fun portraitCropOf(
    widthPx: Int,
    heightPx: Int,
    focus: Focus,
): PortraitCrop {
    val width = widthPx.coerceAtLeast(1).toFloat()
    val height = heightPx.coerceAtLeast(1).toFloat()
    val size = min(width, height)
    val left = (focus.x * width - size / 2).coerceIn(0f, width - size)
    val top = (focus.y * height - size / 2).coerceIn(0f, height - size)
    return PortraitCrop(left, top, size)
}

// Where a picture's face is, for the kinds that draw a picture.
private fun focusOf(picture: StarPicture): Focus? =
    when (picture) {
        is StarPicture.Silhouette -> picture.focus
        is StarPicture.Cutout -> picture.focus
        is StarPicture.Photo -> picture.focus
        StarPicture.Unknown, is StarPicture.Initials -> null
    }
