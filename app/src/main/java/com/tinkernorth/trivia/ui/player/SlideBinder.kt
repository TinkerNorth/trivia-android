// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.SlideColors

/**
 * What a slide is painted with: its theme's colours, the theme's own fonts once they are loaded (null
 * keeps the app's), and where its pictures come from.
 */
class SlideStyle(
    val colors: SlideColors,
    val displayFont: Typeface?,
    val bodyFont: Typeface?,
    val media: SlideMedia,
)

/**
 * One kind of slide content on the artboard. SlideRenderer inflates each kind's layout once and binds
 * every slide of that kind to the same views, so stepping through the show never inflates again.
 */
interface SlideBinder {
    // The content's views, which the renderer puts on the artboard while a slide of this kind shows.
    val root: View

    fun bind(
        slide: SlideModel,
        style: SlideStyle,
    )
}

/**
 * A text view on a slide, painted from the theme: its colour, and the theme's display font (chips,
 * badges, labels) or body font (everything read) in place of the app's. The app's own font is
 * remembered from the layout, so a slide of a theme without fonts after one with them gets it back.
 */
class SlideText(
    val view: TextView,
    private val display: Boolean,
) {
    private val appTypeface: Typeface? = view.typeface
    private val bold = appTypeface?.isBold == true

    fun paint(
        color: Int,
        style: SlideStyle,
    ) {
        view.setTextColor(color)
        val themeFont = if (display) style.displayFont else style.bodyFont
        view.typeface =
            when {
                themeFont == null -> appTypeface
                bold -> Typeface.create(themeFont, Typeface.BOLD)
                else -> themeFont
            }
    }
}

/**
 * The bold of a theme's display face, for what a slide draws in it rather than writes in a text view
 * (letter tiles, a medallion's question mark and initials); null keeps the app's own.
 */
fun boldOf(typeface: Typeface?): Typeface? = typeface?.let { Typeface.create(it, Typeface.BOLD) }

/** A slide card: [fill] with rounded corners and, when the theme gives one, a hairline in [stroke]. */
fun View.paintCard(
    fill: Int,
    stroke: Int? = null,
) {
    background =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = resources.getDimension(R.dimen.slide_card_corner)
            stroke?.let { setStroke(resources.getDimensionPixelSize(R.dimen.slide_card_stroke), it) }
        }
}

/** A pill in [fill]: chips and badges, rounded to half their height. */
fun View.paintPill(fill: Int) {
    background =
        GradientDrawable().apply {
            setColor(fill)
            // GradientDrawable clamps a radius to half the shorter side, which is a pill of any size.
            cornerRadius = Float.MAX_VALUE
        }
}

/** A disc in [fill] with a ring in [ring]: the medallion behind a pictogram. */
fun View.paintDisc(
    fill: Int,
    ring: Int,
) {
    background =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            setStroke(resources.getDimensionPixelSize(R.dimen.slide_medallion_ring), ring)
        }
}

/** A round badge in [fill], with a hairline in [stroke] when it has one: a card's letter, a check. */
fun View.paintBadge(
    fill: Int,
    stroke: Int? = null,
) {
    background =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            stroke?.let { setStroke(resources.getDimensionPixelSize(R.dimen.slide_card_stroke), it) }
        }
}

/** Tints a single-tone icon with [ink]. */
fun ImageView.paintIcon(ink: Int) {
    imageTintList = ColorStateList.valueOf(ink)
}
