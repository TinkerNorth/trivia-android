// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow

class MaskMathTest {
    // ── Decoding no larger than the mask needs ──────────────────────────────

    @Test
    fun `a picture that fits is decoded whole`() {
        assertEquals(1, maskSampleSizeFor(480, 600))
        assertEquals(1, maskSampleSizeFor(1024, 1024))
        assertEquals(1, maskSampleSizeFor(1024, 3))
    }

    @Test
    fun `a bigger picture is decoded at the smallest power of two that brings its long side to 1024`() {
        assertEquals(2, maskSampleSizeFor(1025, 600))
        assertEquals(2, maskSampleSizeFor(600, 2048))
        assertEquals(4, maskSampleSizeFor(2049, 2049))
        assertEquals(4, maskSampleSizeFor(4096, 4096))
        assertEquals(8, maskSampleSizeFor(8000, 10))
    }

    @Test
    fun `a side that would round up past the limit takes the next step`() {
        // 2047 / 2 is 1023.5: a decoder that rounds up makes 1024, which fits; 2049 / 2 would make 1025.
        assertEquals(2, maskSampleSizeFor(2047, 100))
        assertEquals(4, maskSampleSizeFor(2049, 100))
        assertEquals(2, maskSampleSizeFor(20, 101, maxSidePx = 64))
    }

    @Test
    fun `sizes that make no sense are decoded whole rather than looping`() {
        assertEquals(1, maskSampleSizeFor(0, 0))
        assertEquals(1, maskSampleSizeFor(-5, 10))
    }

    // ── Reading the shape ───────────────────────────────────────────────────

    @Test
    fun `a pixel counts as solid from half opaque up, whatever its colour`() {
        val pixels =
            intArrayOf(argb(0x00, 0xFFFFFF), argb(0x7F, 0x000000), argb(0x80, 0x123456), argb(0xFF, 0xFFFFFF), argb(0xC0, 0x000000))

        assertEquals(3, solidPixelsIn(pixels))
        assertEquals(0, solidPixelsIn(IntArray(0)))
    }

    @Test
    fun `a mask pixel keeps its alpha and turns black`() {
        val pixels = intArrayOf(argb(0xFF, 0xAABBCC), argb(0x80, 0x112233), argb(0x00, 0xFFFFFF), argb(0x01, 0x000001))

        keepOnlyAlpha(pixels)

        assertArrayEquals(intArrayOf(argb(0xFF, 0), argb(0x80, 0), 0, argb(0x01, 0)), pixels)
    }

    // ── A shape, or not ─────────────────────────────────────────────────────

    @Test
    fun `a mask outlines a shape when 5 to 95 percent of it is solid`() {
        assertTrue(outlinesAShape(solidPixels = 44, allPixels = 100))
        assertTrue(outlinesAShape(solidPixels = 5, allPixels = 100))
        assertTrue(outlinesAShape(solidPixels = 95, allPixels = 100))
    }

    @Test
    fun `an empty, an opaque or an almost empty or opaque mask outlines nothing`() {
        assertFalse("empty", outlinesAShape(solidPixels = 0, allPixels = 100))
        assertFalse("opaque", outlinesAShape(solidPixels = 100, allPixels = 100))
        assertFalse("a speck", outlinesAShape(solidPixels = 4, allPixels = 100))
        assertFalse("a frame", outlinesAShape(solidPixels = 96, allPixels = 100))
    }

    @Test
    fun `counts that cannot be a mask outline nothing`() {
        assertFalse(outlinesAShape(solidPixels = 0, allPixels = 0))
        assertFalse(outlinesAShape(solidPixels = 101, allPixels = 100))
        assertFalse(outlinesAShape(solidPixels = -1, allPixels = 100))
    }

    @Test
    fun `the counts of a 4096 pixel square do not overflow`() {
        val all = 4096L * 4096L
        assertTrue(outlinesAShape(solidPixels = all / 2, allPixels = all))
    }

    // ── Cut-outs made on the device ─────────────────────────────────────────

    @Test
    fun `smoothstep is clear up to its low edge, solid from its high edge and half way in the middle`() {
        assertEquals(0f, smoothstep(0.35f, 0.65f, 0.2f), 0f)
        assertEquals(0f, smoothstep(0.35f, 0.65f, 0.35f), 0f)
        assertEquals(0.5f, smoothstep(0.35f, 0.65f, 0.5f), TOLERANCE)
        assertEquals(1f, smoothstep(0.35f, 0.65f, 0.65f), 0f)
        assertEquals(1f, smoothstep(0.35f, 0.65f, 0.9f), 0f)
        val sweep = (0..100).map { smoothstep(0.35f, 0.65f, it / 100f) }
        assertEquals(sweep.sorted(), sweep)
    }

    @Test
    fun `a cut-out keeps the largest piece, fills the holes in it and drops the rest`() {
        // A 12 by 12 block with a 2 by 2 hole in it, and a 2 by 2 speck in the far corner.
        val confidence =
            grid(20) { x, y ->
                val block = x in 3..14 && y in 3..14 && !(x in 8..9 && y in 8..9)
                val speck = x in 17..18 && y in 17..18
                if (block || speck) 1f else 0f
            }

        val cutOut = cutOutAlphaOf(confidence, 20, SquareArea(0, 0, 20, 20))

        assertEquals(140.0 / 144.0, cutOut.largestPieceShare, 1e-9)
        assertEquals("the hole", 1f, cutOut.alpha[8 * 20 + 8], 0f)
        assertEquals("inside", 1f, cutOut.alpha[5 * 20 + 5], 0f)
        assertEquals("the speck", 0f, cutOut.alpha[17 * 20 + 17], 0f)
        assertEquals("far away", 0f, cutOut.alpha[0], 0f)
        assertEquals("the outline, feathered", 2f / 3f, cutOut.alpha[8 * 20 + 3], TOLERANCE)
        assertEquals("just outside, feathered", 1f / 3f, cutOut.alpha[8 * 20 + 2], TOLERANCE)
    }

    @Test
    fun `the model's soft edge stays a pixel either side of the outline while the inside is solid`() {
        // The same confidence down every row, rising across the columns.
        val ramp = floatArrayOf(0f, 0f, 0f, 0.4f, 0.5f, 0.6f, 0.9f, 1f, 1f, 1f, 1f, 1f)
        val confidence = grid(12) { x, _ -> ramp[x] }

        val middleRow = cutOutAlphaOf(confidence, 12, SquareArea(0, 0, 12, 12)).alpha.copyOfRange(6 * 12, 7 * 12)

        // Before the feather: 0, 0, 0, the rim's own value, the outline's own 0.5, then solid.
        val rim = smoothstep(0.35f, 0.65f, 0.4f)
        val expected = floatArrayOf(0f, 0f, rim / 3f, (rim + 0.5f) / 3f, (rim + 1.5f) / 3f, 2.5f / 3f, 1f, 1f, 1f, 1f, 1f, 1f)
        assertArrayEquals(expected, middleRow, TOLERANCE)
    }

    @Test
    fun `pieces that touch at a corner are one piece`() {
        // Two 3 by 3 blocks meeting corner to corner.
        val confidence = grid(8) { x, y -> if ((x in 1..3 && y in 1..3) || (x in 4..6 && y in 4..6)) 1f else 0f }

        assertEquals(1.0, cutOutAlphaOf(confidence, 8, SquareArea(0, 0, 8, 8)).largestPieceShare, 0.0)
    }

    @Test
    fun `a gap at a corner of an outline does not let the outside into its hole`() {
        // The outline of a 5 by 5 square with its bottom right corner missing.
        val confidence =
            grid(8) { x, y ->
                val outline = x in 1..5 && y in 1..5 && (x == 1 || x == 5 || y == 1 || y == 5)
                if (outline && !(x == 5 && y == 5)) 1f else 0f
            }

        assertEquals(1f, cutOutAlphaOf(confidence, 8, SquareArea(0, 0, 8, 8)).alpha[3 * 8 + 3], 0f)
    }

    @Test
    fun `nothing off the picture is ever solid, whatever the model says there`() {
        val confidence = grid(10) { _, _ -> 1f }

        // The left half of the square is padding.
        val alpha = cutOutAlphaOf(confidence, 10, SquareArea(left = 5, top = 0, right = 10, bottom = 10)).alpha

        for (y in 0 until 10) {
            for (x in 0 until 5) assertEquals("($x, $y)", 0f, alpha[y * 10 + x], 0f)
        }
        assertEquals(1f, alpha[5 * 10 + 7], TOLERANCE)
    }

    @Test
    fun `a model that finds no one leaves a clear cut-out with no largest piece`() {
        val cutOut = cutOutAlphaOf(FloatArray(64), 8, SquareArea(0, 0, 8, 8))

        assertEquals(0.0, cutOut.largestPieceShare, 0.0)
        assertTrue(cutOut.alpha.all { it == 0f })
    }

    @Test
    fun `a round shape in the model's grid becomes a cut-out that passes the quality gate`() {
        // A disc in the middle of a 16 by 16 grid, grown to a 64 pixel square.
        val model = grid(16) { x, y -> if ((x - 7.5f).pow(2) + (y - 7.5f).pow(2) <= 25f) 1f else 0f }
        val cutOut = cutOutAlphaOf(resizedMask(model, 16, 64), 64, SquareArea(0, 0, 64, 64))
        val pixels = IntArray(64 * 64) { argb(0xFF, 0x336699) }

        applyAlpha(pixels, cutOut.alpha)

        assertEquals(1.0, cutOut.largestPieceShare, 0.0)
        assertTrue(passesQualityGate(pixels, cutOut.largestPieceShare))
        // A disc of radius 5 in 16 by 16 covers about 31% of it.
        assertEquals(PI * 25 / 256, solidPixelsIn(pixels) / 4096.0, 0.03)
        assertEquals(argb(0xFF, 0x336699), pixels[32 * 64 + 32])
        assertEquals(argb(0x00, 0x336699), pixels[0])
    }

    @Test
    fun `a cut-out that outlines a shape and is mostly one piece passes the quality gate`() {
        val half = pixelsWithSolid(50, of = 100)

        assertTrue(passesQualityGate(half, largestPieceShare = 1.0))
        assertTrue(passesQualityGate(half, largestPieceShare = 0.30))
        assertTrue(passesQualityGate(pixelsWithSolid(5, of = 100), largestPieceShare = 1.0))
        assertTrue(passesQualityGate(pixelsWithSolid(95, of = 100), largestPieceShare = 1.0))
    }

    @Test
    fun `a speck, a frame, a scatter of pieces or nothing fails the quality gate`() {
        assertFalse("a speck", passesQualityGate(pixelsWithSolid(4, of = 100), largestPieceShare = 1.0))
        assertFalse("a frame", passesQualityGate(pixelsWithSolid(96, of = 100), largestPieceShare = 1.0))
        assertFalse("pieces", passesQualityGate(pixelsWithSolid(50, of = 100), largestPieceShare = 0.29))
        assertFalse("nothing", passesQualityGate(IntArray(100), largestPieceShare = 0.0))
    }

    @Test
    fun `a cut-out pixel keeps its colour and takes its transparency, rounded`() {
        val pixels =
            intArrayOf(
                argb(0xFF, 0x112233),
                argb(0x00, 0x445566),
                argb(0x12, 0x778899),
                argb(0xFF, 0xAABBCC),
                argb(0xFF, 0x000001),
                argb(0x00, 0xFFFFFF),
            )

        applyAlpha(pixels, floatArrayOf(0f, 1f, 0.5f, 0.25f, Float.NaN, 2f))

        val expected =
            intArrayOf(
                argb(0x00, 0x112233),
                argb(0xFF, 0x445566),
                argb(0x80, 0x778899),
                argb(0x40, 0xAABBCC),
                argb(0x00, 0x000001),
                argb(0xFF, 0xFFFFFF),
            )
        assertArrayEquals(expected, pixels)
    }

    private fun grid(
        side: Int,
        valueAt: (Int, Int) -> Float,
    ): FloatArray = FloatArray(side * side) { index -> valueAt(index % side, index / side) }

    // [solid] opaque pixels and the rest faint.
    private fun pixelsWithSolid(
        solid: Int,
        of: Int,
    ): IntArray = IntArray(of) { index -> if (index < solid) argb(0xFF, 0x123456) else argb(0x10, 0x123456) }

    private fun argb(
        alpha: Int,
        rgb: Int,
    ): Int = (alpha shl 24) or rgb

    private companion object {
        const val TOLERANCE = 1e-5f
    }
}
