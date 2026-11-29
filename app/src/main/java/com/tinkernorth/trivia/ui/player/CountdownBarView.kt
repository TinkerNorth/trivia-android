// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import com.tinkernorth.trivia.ui.common.animationsDisabled

/**
 * The bar along the bottom of a slide that drains as the slide's time runs out: a rounded track in
 * the theme's timer track colour and, over it from the start edge, what is left of the slide in the
 * question or answer timer colour. It reads the show's clock each time it is drawn, so it is right
 * whenever it draws; while the show plays it asks for the next frame (or, with animations turned off,
 * for its next whole-second step), and while it does not, it draws once and holds still.
 */
class CountdownBarView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : View(context, attrs) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val borderPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = resources.getDimension(R.dimen.slide_card_stroke)
            }
        private var border: Int? = null
        private val bar = RectF()
        private var countdown: SlideshowState? = null
        private var clock: () -> Long = { 0L }
        private var wholeSeconds = false

        /** The colours of the track and of the time left. */
        fun setColors(
            track: Int,
            fill: Int,
            outline: Int?,
        ) {
            if (trackPaint.color == track && fillPaint.color == fill && border == outline) return
            border = outline
            if (outline != null) borderPaint.color = outline
            trackPaint.color = track
            fillPaint.color = fill
            invalidate()
        }

        /** The show the bar counts down, on the monotonic [clock] it is timed by. */
        fun setCountdown(
            state: SlideshowState?,
            clock: () -> Long,
        ) {
            countdown = state
            this.clock = clock
            // Read here rather than per frame: the setting changes rarely, and reading it is a lookup.
            wholeSeconds = context.animationsDisabled()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val state = countdown ?: return
            val now = clock()
            val radius = height / 2f
            bar.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(bar, radius, radius, trackPaint)
            val left = countdownLeft(state, now, wholeSeconds) * width
            if (left > 0f) {
                if (layoutDirection == LAYOUT_DIRECTION_RTL) bar.left = width - left else bar.right = left
                canvas.drawRoundRect(bar, radius, radius, fillPaint)
            }
            if (border != null) {
                val inset = borderPaint.strokeWidth / 2f
                bar.set(inset, inset, width - inset, height - inset)
                canvas.drawRoundRect(bar, radius - inset, radius - inset, borderPaint)
            }
            when (val delay = countdownRedrawDelayMs(state, now, wholeSeconds)) {
                null -> Unit
                0L -> postInvalidateOnAnimation()
                else -> postInvalidateDelayed(delay)
            }
        }
    }
