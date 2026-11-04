// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import com.tinkernorth.trivia.core.model.Focus
import kotlin.math.floor
import kotlin.math.roundToInt

// The arithmetic of cutting a mystery star out of an ordinary photo on the device: the square around the
// face that the segmentation model looks at, and moving values between that square and the model's own,
// smaller grid. Pixels are ARGB ints, row by row, as the platform hands them out; nothing here touches
// the platform, so the rules are tested on the JVM. What becomes of the model's answer is in MaskMath.kt.

/** How many values the segmentation model takes for each pixel: red, green and blue. */
const val MODEL_CHANNELS = 3

/**
 * The square of a picture a cut-out is made from, in the picture's pixels: [side] pixels a side from
 * [left], [top]. It may reach past the picture's edges, and that part is padding.
 */
data class SquareCrop(
    val left: Int,
    val top: Int,
    val side: Int,
) {
    /** The part of this square that lies on a [widthPx] by [heightPx] picture, in the square's own pixels. */
    fun pictureAreaIn(
        widthPx: Int,
        heightPx: Int,
    ): SquareArea =
        SquareArea(
            left = (-left).coerceIn(0, side),
            top = (-top).coerceIn(0, side),
            right = (widthPx - left).coerceIn(0, side),
            bottom = (heightPx - top).coerceIn(0, side),
        )
}

/** Columns [left] to [right] and rows [top] to [bottom] of a square's pixels, the right and bottom ends excluded. */
data class SquareArea(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    fun contains(
        x: Int,
        y: Int,
    ): Boolean = x in left until right && y in top until bottom
}

/** The segmentation model's input and output grids, each a square [inputSide] or [outputSide] pixels a side. */
data class ModelSides(
    val inputSide: Int,
    val outputSide: Int,
)

/**
 * The sides of a model whose input tensor has [inputShape] and output tensor [outputShape], when they are
 * what this code feeds and reads: one square picture of red, green and blue in, one square grid of
 * confidences out. Null for any other model.
 */
fun modelSidesOf(
    inputShape: IntArray,
    outputShape: IntArray,
): ModelSides? {
    val inputSide = inputShape.getOrNull(1) ?: return null
    val outputSide = outputShape.getOrNull(1) ?: return null
    val understood =
        inputSide > 0 &&
            outputSide > 0 &&
            inputShape.contentEquals(intArrayOf(1, inputSide, inputSide, MODEL_CHANNELS)) &&
            outputShape.contentEquals(intArrayOf(1, outputSide, outputSide, 1))
    return if (understood) ModelSides(inputSide, outputSide) else null
}

/**
 * The square a cut-out of a [widthPx] by [heightPx] picture is made from: as wide as the picture's
 * shorter side and centred on the face at [focus] even where that takes it past an edge, so the face
 * sits in the middle of the medallion. The picture is padded there, never squashed or stretched.
 */
fun squareCropAround(
    widthPx: Int,
    heightPx: Int,
    focus: Focus,
): SquareCrop {
    val face = focusOrDefault(focus)
    val side = minOf(widthPx, heightPx).coerceAtLeast(1)
    val left = (face.x * widthPx - side / 2f).roundToInt()
    val top = (face.y * heightPx - side / 2f).roundToInt()
    return SquareCrop(left, top, side)
}

/**
 * [crop]'s pixels from a picture's [pixels] ([widthPx] by [heightPx], row by row). Padding repeats the
 * nearest edge pixel, so the model sees the picture's own background run on rather than a border it
 * could take for part of a person; the cut-out clears the padding again.
 */
fun squarePixelsOf(
    pixels: IntArray,
    widthPx: Int,
    heightPx: Int,
    crop: SquareCrop,
): IntArray {
    val side = crop.side
    val square = IntArray(side * side)
    for (y in 0 until side) {
        val row = (crop.top + y).coerceIn(0, heightPx - 1) * widthPx
        for (x in 0 until side) square[y * side + x] = pixels[row + (crop.left + x).coerceIn(0, widthPx - 1)]
    }
    return square
}

/**
 * The [square] picture, [side] pixels a side, as the segmentation model's input of [inputSide] pixels a
 * side: red, green and blue for each pixel, row by row, each from 0 to 1 and interpolated between the
 * four nearest pixels of the square (bilinear).
 */
fun modelInputOf(
    square: IntArray,
    side: Int,
    inputSide: Int,
): FloatArray {
    val taps = BilinearTaps(side, inputSide)
    val input = FloatArray(inputSide * inputSide * MODEL_CHANNELS)
    var index = 0
    for (y in 0 until inputSide) {
        val upperRow = taps.lower[y] * side
        val lowerRow = taps.upper[y] * side
        for (x in 0 until inputSide) {
            val topLeft = square[upperRow + taps.lower[x]]
            val topRight = square[upperRow + taps.upper[x]]
            val bottomLeft = square[lowerRow + taps.lower[x]]
            val bottomRight = square[lowerRow + taps.upper[x]]
            for (shift in RGB_SHIFTS) {
                val top = lerp(channel(topLeft, shift), channel(topRight, shift), taps.weight[x])
                val bottom = lerp(channel(bottomLeft, shift), channel(bottomRight, shift), taps.weight[x])
                input[index++] = lerp(top, bottom, taps.weight[y]) / CHANNEL_MAX
            }
        }
    }
    return input
}

/**
 * The model's [mask] of confidences, [maskSide] values a side, resized to [side] a side the same way
 * (bilinear): grown to the square for a photo larger than the model's grid, shrunk for a smaller one.
 */
fun resizedMask(
    mask: FloatArray,
    maskSide: Int,
    side: Int,
): FloatArray {
    val taps = BilinearTaps(maskSide, side)
    val resized = FloatArray(side * side)
    for (y in 0 until side) {
        val upperRow = taps.lower[y] * maskSide
        val lowerRow = taps.upper[y] * maskSide
        for (x in 0 until side) {
            val top = lerp(mask[upperRow + taps.lower[x]], mask[upperRow + taps.upper[x]], taps.weight[x])
            val bottom = lerp(mask[lowerRow + taps.lower[x]], mask[lowerRow + taps.upper[x]], taps.weight[x])
            resized[y * side + x] = lerp(top, bottom, taps.weight[y])
        }
    }
    return resized
}

// For each pixel along one axis of a resized grid, the two pixels of the source it lies between and how
// far towards the second: pixel centres line up on both grids (each centre is at its index + 0.5), and
// past the outer centres the edge pixel repeats.
private class BilinearTaps(
    sourceSize: Int,
    targetSize: Int,
) {
    val lower = IntArray(targetSize)
    val upper = IntArray(targetSize)
    val weight = FloatArray(targetSize)

    init {
        val scale = sourceSize.toFloat() / targetSize
        val last = sourceSize - 1
        for (index in 0 until targetSize) {
            val position = ((index + HALF) * scale - HALF).coerceIn(0f, last.toFloat())
            val below = floor(position).toInt()
            lower[index] = below
            upper[index] = minOf(below + 1, last)
            weight[index] = position - below
        }
    }
}

private fun lerp(
    from: Float,
    to: Float,
    fraction: Float,
): Float = from + (to - from) * fraction

private fun channel(
    pixel: Int,
    shift: Int,
): Float = (pixel shr shift and CHANNEL_MASK).toFloat()

// Where red, green and blue sit in an ARGB int, in the order the model takes them.
private val RGB_SHIFTS = intArrayOf(16, 8, 0)
private const val CHANNEL_MASK = 0xFF
private const val CHANNEL_MAX = 255f
private const val HALF = 0.5f
