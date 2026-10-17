// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import kotlin.math.min

/** The slide artboard's width: a 1080p TV's whole screen, so a slide is drawn there at its own size. */
const val ARTBOARD_WIDTH_DP = 960

/** The slide artboard's height. */
const val ARTBOARD_HEIGHT_DP = 540

/**
 * Where the artboard is drawn in its container: [scale] times its own size, with its top-left corner at
 * ([left], [top]) in the container's pixels.
 */
data class ArtboardFit(
    val scale: Float,
    val left: Float,
    val top: Float,
)

/**
 * How an artboard of [artboardWidth] by [artboardHeight] fits a container of [width] by [height], all in
 * pixels: as large as it fits whole, never stretched out of shape, and centred, so what is left of the
 * container makes even bars above and below it or at its sides. Nothing fits in an empty container.
 */
fun artboardFitOf(
    width: Int,
    height: Int,
    artboardWidth: Int,
    artboardHeight: Int,
): ArtboardFit {
    if (width <= 0 || height <= 0 || artboardWidth <= 0 || artboardHeight <= 0) return ArtboardFit(0f, 0f, 0f)
    val scale = min(width.toFloat() / artboardWidth, height.toFloat() / artboardHeight)
    return ArtboardFit(
        scale = scale,
        left = (width - artboardWidth * scale) / 2f,
        top = (height - artboardHeight * scale) / 2f,
    )
}
