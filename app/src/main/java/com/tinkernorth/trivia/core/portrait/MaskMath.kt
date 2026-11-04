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

// ── Cut-outs made on the device ─────────────────────────────────────────────────────────────────────────
// The segmentation model says, for each pixel of the square around a face (CutOutMath.kt), how sure it is
// that the pixel shows the person; these turn that into the cut-out's transparency and judge the result.

/** The model's confidence at and below which a pixel of a cut-out is clear, and at and above which it is solid. */
const val CUT_OUT_CLEAR_AT = 0.35f
const val CUT_OUT_SOLID_AT = 0.65f

/** The least share of what the model found that a cut-out's largest piece must hold (see [passesQualityGate]). */
const val MIN_LARGEST_PIECE_SHARE = 0.30

/** 0 up to [edge0], 1 from [edge1], and a smooth S between the two (Hermite smoothstep). */
fun smoothstep(
    edge0: Float,
    edge1: Float,
    x: Float,
): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * A cut-out's transparency, from 0 clear to 1 solid for each pixel of its square, row by row; and the
 * share of the pixels the model found at least half solid that lay in the largest piece, before every
 * other piece was dropped (0 when it found none).
 */
class CutOutAlpha(
    val alpha: FloatArray,
    val largestPieceShare: Double,
)

/**
 * A cut-out's transparency from the segmentation model's [confidence] that each pixel of a [side] by
 * [side] square shows the person, row by row: the confidence ramped from clear at 0.35 to solid at 0.65
 * ([smoothstep]); only the largest piece (8-connected) of the pixels that are at least half solid kept;
 * the holes in it filled, the pixels its outside cannot reach without crossing it; solid inside, with the
 * model's own soft edge kept a pixel either side of its outline; feathered by a pixel; and clear wherever
 * the square is not on the picture ([picture]).
 */
fun cutOutAlphaOf(
    confidence: FloatArray,
    side: Int,
    picture: SquareArea,
): CutOutAlpha {
    val alpha = FloatArray(side * side)
    for (y in picture.top until picture.bottom) {
        for (x in picture.left until picture.right) {
            val index = y * side + x
            alpha[index] = smoothstep(CUT_OUT_CLEAR_AT, CUT_OUT_SOLID_AT, confidence[index])
        }
    }
    val shape = CutOutShape(side)
    val largestPieceShare = shape.keepLargestPiece(alpha)
    shape.fillHoles()
    shape.settle(alpha)
    feather(alpha, side)
    // The feather reaches a pixel past the picture's edge, where there is nothing to show.
    for (y in 0 until side) {
        for (x in 0 until side) if (!picture.contains(x, y)) alpha[y * side + x] = 0f
    }
    return CutOutAlpha(alpha, largestPieceShare)
}

/**
 * The quality gate a cut-out must pass to be drawn: its [pixels] outline a shape ([outlinesAShape]: 5%
 * to 95% of them at least half opaque), and its largest piece held at least 30% of what the model found
 * ([largestPieceShare]), so a scatter of fragments never passes for a person. A portrait whose cut-out
 * fails is drawn as the placeholder instead.
 */
fun passesQualityGate(
    pixels: IntArray,
    largestPieceShare: Double,
): Boolean =
    largestPieceShare >= MIN_LARGEST_PIECE_SHARE &&
        outlinesAShape(solidPixelsIn(pixels).toLong(), pixels.size.toLong())

/** Gives each of [pixels] the matching [alpha] (0 clear to 1 solid) as its transparency, keeping its colour, in place. */
fun applyAlpha(
    pixels: IntArray,
    alpha: FloatArray,
) {
    for (index in pixels.indices) {
        val opacity = (alpha[index] * OPAQUE + ROUNDING).toInt().coerceIn(0, OPAQUE)
        pixels[index] = (opacity shl ALPHA_SHIFT) or (pixels[index] and COLOUR_MASK)
    }
}

// Softens [alpha]'s edges by a pixel, in place: each value becomes the mean of the 3 by 3 values around
// it, the edges repeating, taken across and then down.
private fun feather(
    alpha: FloatArray,
    side: Int,
) {
    val line = FloatArray(side)
    val last = side - 1
    for (y in 0 until side) {
        val row = y * side
        for (x in 0 until side) line[x] = alpha[row + x]
        for (x in 0 until side) alpha[row + x] = (line[maxOf(x - 1, 0)] + line[x] + line[minOf(x + 1, last)]) / FEATHER_WIDTH
    }
    for (x in 0 until side) {
        for (y in 0 until side) line[y] = alpha[y * side + x]
        for (y in 0 until side) alpha[y * side + x] = (line[maxOf(y - 1, 0)] + line[y] + line[minOf(y + 1, last)]) / FEATHER_WIDTH
    }
}

// A cut-out's shape while it is worked out: the pixels of its square that are the person's (region).
// Pieces are found by flooding out from a pixel through its neighbours with a queue as long as the
// square, never by recursion, which a large piece would overflow.
private class CutOutShape(
    private val side: Int,
) {
    private val region = BooleanArray(side * side)
    private val reached = BooleanArray(side * side)
    private val queue = IntArray(side * side)

    // Makes the largest 8-connected piece of the pixels [alpha] makes at least half solid the region, and
    // returns the share of all those pixels it holds.
    fun keepLargestPiece(alpha: FloatArray): Double {
        val solid = BooleanArray(alpha.size) { alpha[it] >= HALF_SOLID }
        var all = 0
        var largest = 0
        var largestStart = -1
        for (start in solid.indices) {
            if (!solid[start] || reached[start]) continue
            val size = flood(start, solid, open = true, into = reached, steps = EIGHT_WAYS)
            all += size
            if (size > largest) {
                largest = size
                largestStart = start
            }
        }
        if (largestStart >= 0) flood(largestStart, solid, open = true, into = region, steps = EIGHT_WAYS)
        return if (all == 0) 0.0 else largest.toDouble() / all
    }

    // Adds the holes to the region: every pixel outside it that cannot reach the square's edge through
    // other pixels outside it, stepping only to those that share a side (the counterpart of 8-connected
    // pieces, so a diagonal gap in an outline does not let the outside in).
    fun fillHoles() {
        reached.fill(false)
        for (index in 0 until side) {
            for (edge in intArrayOf(index, (side - 1) * side + index, index * side, index * side + side - 1)) {
                if (!region[edge] && !reached[edge]) flood(edge, region, open = false, into = reached, steps = FOUR_WAYS)
            }
        }
        for (index in region.indices) if (!reached[index]) region[index] = true
    }

    // The final transparency, in place: solid inside the region and in its filled holes; the model's own
    // value on the region's outline and on the pixels just outside it, so the edge keeps the model's
    // softness; clear everywhere else.
    fun settle(alpha: FloatArray) {
        for (y in 0 until side) {
            for (x in 0 until side) {
                val index = y * side + x
                val neighbours = regionNeighboursOf(x, y)
                val filledHole = region[index] && alpha[index] < HALF_SOLID
                alpha[index] =
                    when {
                        filledHole || (region[index] && neighbours == NEIGHBOURS) -> 1f
                        region[index] || neighbours > 0 -> alpha[index]
                        else -> 0f
                    }
            }
        }
    }

    private fun regionNeighboursOf(
        x: Int,
        y: Int,
    ): Int {
        var count = 0
        for (step in EIGHT_WAYS.indices step 2) {
            val nx = x + EIGHT_WAYS[step]
            val ny = y + EIGHT_WAYS[step + 1]
            if (nx in 0 until side && ny in 0 until side && region[ny * side + nx]) count++
        }
        return count
    }

    // Marks in [into] every pixel reachable from [start] through pixels whose value in [pixels] is [open],
    // moving by [steps], and returns how many it marked; [start] itself must be open and not yet marked.
    private fun flood(
        start: Int,
        pixels: BooleanArray,
        open: Boolean,
        into: BooleanArray,
        steps: IntArray,
    ): Int {
        var head = 0
        var tail = 0
        into[start] = true
        queue[tail++] = start
        while (head < tail) {
            val pixel = queue[head++]
            val x = pixel % side
            val y = pixel / side
            for (step in steps.indices step 2) {
                val nx = x + steps[step]
                val ny = y + steps[step + 1]
                val next = ny * side + nx
                if (nx in 0 until side && ny in 0 until side && pixels[next] == open && !into[next]) {
                    into[next] = true
                    queue[tail++] = next
                }
            }
        }
        return tail
    }
}

// Neighbours as (x, y) steps: every pixel around one, and the four that share a side with it.
private val EIGHT_WAYS = intArrayOf(-1, -1, 0, -1, 1, -1, -1, 0, 1, 0, -1, 1, 0, 1, 1, 1)
private val FOUR_WAYS = intArrayOf(0, -1, -1, 0, 1, 0, 0, 1)

private const val ALPHA_SHIFT = 24
private const val ALPHA_MASK = -0x1000000
private const val COLOUR_MASK = 0x00FFFFFF
private const val HALF_OPAQUE = 0x80
private const val OPAQUE = 255
private const val ROUNDING = 0.5f
private const val HALF_SOLID = 0.5f
private const val FEATHER_WIDTH = 3f
private const val NEIGHBOURS = 8
