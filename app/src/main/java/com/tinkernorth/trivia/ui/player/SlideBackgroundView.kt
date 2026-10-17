// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.roundToInt

/** What a slide's background shows: its gradient, the glow and its strength, and the theme's picture, if any. */
data class BackgroundLook(
    val start: Int,
    val end: Int,
    val glow: Int,
    val glowAlpha: Float,
    val picture: Bitmap? = null,
)

/**
 * A slide's background, full-bleed: the theme's two background colours as a gradient from the top start
 * corner to the bottom end one, the theme's picture over it (cropped to fill, under a 55% scrim of the
 * background colour so text stays readable), and a soft elliptical glow in the round's colour, centred
 * 77% across and halfway down, where a question's pictogram sits. The gradient and the glow are
 * dithered: two neighbouring dark colours spread over a big screen otherwise show bands.
 */
class SlideBackgroundView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val gradientPaint = Paint().apply { isDither = true }
        private val glowPaint = Paint().apply { isDither = true }
        private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val scrimPaint = Paint()
        private val pictureMatrix = Matrix()
        private var look: BackgroundLook? = null

        fun setLook(look: BackgroundLook) {
            if (look == this.look) return
            this.look = look
            updateShaders()
            invalidate()
        }

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            updateShaders()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val look = look ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRect(0f, 0f, w, h, gradientPaint)
            look.picture?.let { picture ->
                canvas.drawBitmap(picture, pictureMatrix, picturePaint)
                canvas.drawRect(0f, 0f, w, h, scrimPaint)
            }
            canvas.drawRect(0f, 0f, w, h, glowPaint)
        }

        private fun updateShaders() {
            val look = look ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            gradientPaint.shader = LinearGradient(0f, 0f, w, h, look.start, look.end, Shader.TileMode.CLAMP)
            scrimPaint.color = ColorUtils.setAlphaComponent(look.start, (PICTURE_SCRIM * OPAQUE).roundToInt())
            glowPaint.shader = glowShader(look, w, h)
            look.picture?.let { cropToFill(it, w, h) }
        }

        // A radial gradient is round; scaling it vertically about its centre makes the ellipse.
        private fun glowShader(
            look: BackgroundLook,
            w: Float,
            h: Float,
        ): Shader {
            val centreX = w * GLOW_CENTRE_X
            val centreY = h * GLOW_CENTRE_Y
            val radiusX = w * GLOW_RADIUS_X
            val radiusY = h * GLOW_RADIUS_Y
            val alpha = (look.glowAlpha.coerceIn(0f, 1f) * OPAQUE).roundToInt()
            val inner = ColorUtils.setAlphaComponent(look.glow, alpha)
            val outer = ColorUtils.setAlphaComponent(look.glow, 0)
            return RadialGradient(centreX, centreY, radiusX, inner, outer, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(1f, radiusY / radiusX, centreX, centreY) })
            }
        }

        private fun cropToFill(
            picture: Bitmap,
            w: Float,
            h: Float,
        ) {
            val scale = max(w / picture.width, h / picture.height)
            pictureMatrix.setScale(scale, scale)
            pictureMatrix.postTranslate((w - picture.width * scale) / 2f, (h - picture.height * scale) / 2f)
        }
    }

private const val OPAQUE = 255
private const val PICTURE_SCRIM = 0.55f

// The glow's place and size as fractions of the slide: the composition of TinkerNorth's social card.
private const val GLOW_CENTRE_X = 0.77f
private const val GLOW_CENTRE_Y = 0.5f
private const val GLOW_RADIUS_X = 0.38f
private const val GLOW_RADIUS_Y = 0.6f
