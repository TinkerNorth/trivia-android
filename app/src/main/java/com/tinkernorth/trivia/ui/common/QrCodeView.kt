// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.tinkernorth.trivia.R
import kotlin.math.min

/**
 * A QR code, black modules on white with the quiet zone inside the view, drawn square at the smaller of
 * the two sides the layout gives it. Black on white, whatever the theme, because that is what every
 * scanner reads best.
 */
class QrCodeView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val light = context.getColor(R.color.colorQrLight)

        // Hard module edges: anti-aliasing would grey them, and a scanner wants black and white.
        private val dark =
            Paint().apply {
                color = context.getColor(R.color.colorQrDark)
                style = Paint.Style.FILL
                isAntiAlias = false
            }
        private var modules: QrModules? = null

        /** Shows [text] as a QR code. */
        fun setContent(text: String) {
            modules = qrModulesOf(text)
            invalidate()
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val side = min(measuredWidth, measuredHeight)
            setMeasuredDimension(side, side)
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(light)
            val code = modules ?: return
            val placement = qrPlacementOf(min(width, height), code.size)
            val step = placement.modulePx.toFloat()
            for (y in 0 until code.size) {
                val top = placement.offsetPx + y * step
                for (x in 0 until code.size) {
                    if (!code.isDark(x, y)) continue
                    val left = placement.offsetPx + x * step
                    canvas.drawRect(left, top, left + step, top + step, dark)
                }
            }
        }
    }
