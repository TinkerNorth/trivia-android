// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.graphics.Canvas
import android.graphics.Paint
import android.text.style.ReplacementSpan
import kotlin.math.roundToInt

/**
 * Draws a finish the line question's blank over the four underscores it covers: a gap a few letters
 * wide with a rounded rule along its foot in [color]. It is sized from the text, so it shrinks with a
 * line sized down to fit its card, and it is as wide whatever the answer, so it gives nothing away.
 */
class BlankSpan(
    private val color: Int,
) : ReplacementSpan() {
    private val rule = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        metrics: Paint.FontMetricsInt?,
    ): Int {
        // The blank takes the line height of the text around it.
        metrics?.let(paint::getFontMetricsInt)
        return (paint.textSize * WIDTH_EMS).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val size = paint.textSize
        val thickness = size * RULE_EMS
        val ruleTop = y + size * DROP_EMS
        rule.color = color
        canvas.drawRoundRect(
            x + size * INSET_EMS,
            ruleTop,
            x + size * (WIDTH_EMS - INSET_EMS),
            ruleTop + thickness,
            thickness / 2,
            thickness / 2,
            rule,
        )
    }

    private companion object {
        // In ems of the text: the gap's width, the space kept clear at each end of the rule, the rule's
        // thickness, and how far under the baseline it runs.
        const val WIDTH_EMS = 3.2f
        const val INSET_EMS = 0.12f
        const val RULE_EMS = 0.08f
        const val DROP_EMS = 0.12f
    }
}
