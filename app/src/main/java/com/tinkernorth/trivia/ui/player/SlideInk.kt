// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.SlideColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The ink for text and icons on a [fill] the theme gives no ink of its own (a round chip, an answer
 * badge): of the theme's darkest and lightest neutrals, whichever has the higher contrast with the
 * fill. It works for any theme a server sends, with no extra fields: on TinkerNorth's orange chip it
 * picks the dark page colour, on its deep blue one the light text colour.
 */
fun inkOn(
    fill: Int,
    colors: SlideColors,
): Int {
    val neutrals = listOf(colors.background, colors.backgroundGradientEnd, colors.surface, colors.onBackground, colors.onSurface)
    val darkest = neutrals.minBy(::relativeLuminance)
    val lightest = neutrals.maxBy(::relativeLuminance)
    return if (contrastRatio(fill, darkest) >= contrastRatio(fill, lightest)) darkest else lightest
}

/** Keep the theme ink when small text is readable, otherwise use whichever extreme has more contrast. */
fun readableInk(
    fill: Int,
    preferred: Int,
): Int =
    when {
        contrastRatio(fill, preferred) >= BODY_TEXT_CONTRAST -> preferred
        contrastRatio(fill, OPAQUE_BLACK) >= contrastRatio(fill, OPAQUE_WHITE) -> OPAQUE_BLACK
        else -> OPAQUE_WHITE
    }

private const val BODY_TEXT_CONTRAST = 4.5
private const val OPAQUE_BLACK = -0x1000000
private const val OPAQUE_WHITE = -1

/**
 * Whether [color] can be made out on [background] at all: a contrast of at least 2:1. Below that a
 * colour all but disappears into what it is drawn on, as the TinkerNorth light theme's paper and
 * yellow round colours do on its white cards; a hue that differs, like its deep blue on the dark
 * theme's cards (2.5:1), still reads as an outline.
 */
fun standsOutOn(
    color: Int,
    background: Int,
): Boolean = contrastRatio(color, background) >= VISIBLE_CONTRAST

/** [color] where it stands out on [background], else [fallback]: a round's colour as an outline on a card. */
fun visibleOn(
    color: Int,
    background: Int,
    fallback: Int,
): Int = if (standsOutOn(color, background)) color else fallback

/** A track that blends into the slide receives a narrow boundary around its whole interval. */
fun countdownOutline(colors: SlideColors): Int? {
    val track = colors.timerTrack
    val visible = min(contrastRatio(track, colors.background), contrastRatio(track, colors.backgroundGradientEnd)) >= 3.0
    return if (visible) null else readableInk(track, colors.muted)
}

/** WCAG 2 contrast between two opaque colours: from 1 (the same) to 21 (black on white). */
fun contrastRatio(
    first: Int,
    second: Int,
): Double {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (max(a, b) + FLARE) / (min(a, b) + FLARE)
}

/** WCAG 2 relative luminance of an ARGB colour, its alpha ignored: 0 for black, 1 for white. */
fun relativeLuminance(color: Int): Double =
    RED_WEIGHT * linear(color shr RED_SHIFT) + GREEN_WEIGHT * linear(color shr GREEN_SHIFT) + BLUE_WEIGHT * linear(color)

// One sRGB channel (the low 8 bits of [channel]) as linear light.
private fun linear(channel: Int): Double {
    val value = (channel and CHANNEL_MASK) / CHANNEL_MAX
    return if (value <= LINEAR_KNEE) value / LINEAR_SLOPE else ((value + GAMMA_OFFSET) / (1 + GAMMA_OFFSET)).pow(GAMMA)
}

private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL_MASK = 0xFF
private const val CHANNEL_MAX = 255.0
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722
private const val LINEAR_KNEE = 0.04045
private const val LINEAR_SLOPE = 12.92
private const val GAMMA_OFFSET = 0.055
private const val GAMMA = 2.4

// The viewing flare WCAG adds to both luminances.
private const val FLARE = 0.05

private const val VISIBLE_CONTRAST = 2.0
