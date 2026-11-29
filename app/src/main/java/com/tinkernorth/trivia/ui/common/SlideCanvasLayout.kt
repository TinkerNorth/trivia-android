// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.tinkernorth.trivia.R
import kotlin.math.roundToInt

/**
 * Holds the slide artboard: its one child is laid out at exactly 960 by 540 dp, whatever the screen, and
 * drawn scaled to fit (scaleX and scaleY about its top-left corner), centred. On a 1080p TV that is the
 * whole screen at scale 1; anywhere else the slide keeps its layout and only its size changes, and the
 * bars around it show this view's background, which the player sets to the slide theme's background.
 *
 * The child is never given a hardware layer: a layer would draw the slide once at 960 by 540 and stretch
 * that picture, where a plain scaled view draws its text and shapes at the size they appear.
 */
class SlideCanvasLayout
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : ViewGroup(context, attrs) {
        private val artboardWidthPx: Int get() = resources.getDimensionPixelSize(R.dimen.slide_board_width)
        private val artboardHeightPx: Int get() = resources.getDimensionPixelSize(R.dimen.slide_board_height)

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            val width = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
            val height = getDefaultSize(suggestedMinimumHeight, heightMeasureSpec)
            artboard()?.measure(
                MeasureSpec.makeMeasureSpec(artboardWidthPx, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(artboardHeightPx, MeasureSpec.EXACTLY),
            )
            setMeasuredDimension(width, height)
        }

        override fun onLayout(
            changed: Boolean,
            left: Int,
            top: Int,
            right: Int,
            bottom: Int,
        ) {
            val child = artboard() ?: return
            val fit = artboardFitOf(right - left, bottom - top, child.measuredWidth, child.measuredHeight)
            child.pivotX = 0f
            child.pivotY = 0f
            child.scaleX = fit.scale
            child.scaleY = fit.scale
            val childLeft = fit.left.roundToInt()
            val childTop = fit.top.roundToInt()
            child.layout(childLeft, childTop, childLeft + child.measuredWidth, childTop + child.measuredHeight)
        }

        // A canvas is a frame, not a list: nothing inside it scrolls, so a press shows at once.
        override fun shouldDelayChildPressedState(): Boolean = false

        private fun artboard(): View? {
            check(childCount <= 1) { "SlideCanvasLayout holds one artboard, not $childCount views" }
            return getChildAt(0)
        }
    }
