// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    private fun argb(
        alpha: Int,
        rgb: Int,
    ): Int = (alpha shl 24) or rgb
}
