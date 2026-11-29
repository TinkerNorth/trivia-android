// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.media

import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import com.tinkernorth.trivia.core.net.MAX_IMAGE_PIXELS
import com.tinkernorth.trivia.core.net.MAX_IMAGE_SIDE_PX

// The arithmetic behind decoding pictures on a TV with little memory (docs/api.md, Sizes): a small
// file can still declare a huge picture, so its size is judged before a pixel is decoded.

/**
 * Whether a picture of [widthPx] by [heightPx] may be decoded at all: both sides positive and at most
 * 4096 pixels, and at most 16 million pixels in all.
 */
fun isWithinPixelLimits(
    widthPx: Int,
    heightPx: Int,
): Boolean {
    val sidesFit = widthPx in 1..MAX_IMAGE_SIDE_PX && heightPx in 1..MAX_IMAGE_SIDE_PX
    // Only multiplied once both sides fit, so the product stays well inside an Int.
    return sidesFit && widthPx * heightPx <= MAX_IMAGE_PIXELS
}

/**
 * The step to decode a [widthPx] by [heightPx] picture at, as the platform's inSampleSize: the largest
 * power of two that still leaves both sides at least [requestedWidthPx] by [requestedHeightPx], so the
 * picture is never drawn larger than it was decoded. A fitted picture only needs one axis to fill
 * its box. The returned step is 1 when the picture is not bigger than asked.
 */
fun sampleSizeFor(
    widthPx: Int,
    heightPx: Int,
    requestedWidthPx: Int,
    requestedHeightPx: Int,
    fitInside: Boolean = false,
): Int {
    val wantedWidth = requestedWidthPx.coerceAtLeast(1)
    val wantedHeight = requestedHeightPx.coerceAtLeast(1)
    var sample = 1
    while (true) {
        val wide = widthPx / (sample * 2) >= wantedWidth
        val tall = heightPx / (sample * 2) >= wantedHeight
        // A fitted picture fills only one axis of its box. A cropped picture must cover both.
        if (!(if (fitInside) wide || tall else wide && tall)) break
        sample *= 2
    }
    return sample
}

/**
 * How many bytes of decoded pictures to keep for a device whose apps get [memoryClassMb] megabytes of
 * heap: an eighth of it, and never more than 64 MB.
 */
fun bitmapCacheBytes(memoryClassMb: Int): Int {
    val eighthOfHeap = memoryClassMb.coerceAtLeast(0).toLong() * BYTES_PER_MB / 8
    return eighthOfHeap.coerceAtMost(MAX_CACHE_BYTES).toInt()
}

private const val MAX_CACHE_BYTES = 64L * BYTES_PER_MB
