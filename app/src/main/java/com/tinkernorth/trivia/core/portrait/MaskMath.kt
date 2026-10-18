// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

// The arithmetic of a portrait's mask, the picture whose transparency is a mystery star's silhouette.
// Pixels are ARGB ints, as the platform hands them out a row at a time; nothing here touches the
// platform, so the rules are tested on the JVM.

/** The longest side a mask is kept at: plenty for a medallion on a 4K screen, and at most 4 MB to make. */
const val MASK_MAX_SIDE_PX = 1024

/** The least and the most of a mask that may be solid for it to outline a shape (see [outlinesAShape]). */
const val MIN_MASK_COVERAGE = 0.05
const val MAX_MASK_COVERAGE = 0.95

/**
 * The step to decode a [widthPx] by [heightPx] picture at for its mask, as the platform's
 * inSampleSize: the smallest power of two that brings the longer side down to [maxSidePx] or less.
 */
fun maskSampleSizeFor(
    widthPx: Int,
    heightPx: Int,
    maxSidePx: Int = MASK_MAX_SIDE_PX,
): Int {
    val longSide = maxOf(widthPx, heightPx, 1).toLong()
    val allowed = maxSidePx.coerceAtLeast(1).toLong()
    var sample = 1
    // Rounded up, so a decoder that rounds either way stays within the side.
    while ((longSide + sample - 1) / sample > allowed) sample *= 2
    return sample
}

/** How many of [pixels] are at least half opaque: the part of a picture its shape covers. */
fun solidPixelsIn(pixels: IntArray): Int = pixels.count { pixel -> pixel ushr ALPHA_SHIFT >= HALF_OPAQUE }

/** Turns [pixels] into mask pixels in place: each keeps its alpha and loses its colour, which is drawn later. */
fun keepOnlyAlpha(pixels: IntArray) {
    for (index in pixels.indices) pixels[index] = pixels[index] and ALPHA_MASK
}

/**
 * Whether a mask of [allPixels] with [solidPixels] at least half opaque outlines a shape: some of it
 * clear and some of it solid, from 5% to 95% solid. An opaque picture would fill the medallion with one
 * flat colour and an empty one would show nothing, and neither tells a viewer anything.
 */
fun outlinesAShape(
    solidPixels: Long,
    allPixels: Long,
): Boolean {
    if (allPixels <= 0 || solidPixels !in 0..allPixels) return false
    val coverage = solidPixels.toDouble() / allPixels
    return coverage in MIN_MASK_COVERAGE..MAX_MASK_COVERAGE
}

private const val ALPHA_SHIFT = 24
private const val ALPHA_MASK = -0x1000000
private const val HALF_OPAQUE = 0x80
