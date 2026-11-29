// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.media

import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSizingTest {
    // ── Pixel limits ────────────────────────────────────────────────────────

    @Test
    fun `a wide image fitted inside an emoji square samples by its long axis`() {
        assertEquals(16, sampleSizeFor(4096, 32, 192, 192, fitInside = true))
        assertEquals(16, sampleSizeFor(32, 4096, 192, 192, fitInside = true))
        assertEquals(1, sampleSizeFor(4096, 32, 192, 192))
    }

    @Test
    fun `a picture up to 4096 pixels a side and 16 million pixels may be decoded`() {
        assertTrue(isWithinPixelLimits(1, 1))
        assertTrue(isWithinPixelLimits(4096, 3906))
        assertTrue(isWithinPixelLimits(4000, 4000))
        assertTrue(isWithinPixelLimits(4096, 1))
    }

    @Test
    fun `a side over 4096 pixels is refused, however few pixels there are`() {
        assertFalse(isWithinPixelLimits(4097, 1))
        assertFalse(isWithinPixelLimits(1, 4097))
    }

    @Test
    fun `more than 16 million pixels is refused even with both sides in range`() {
        // 4096 x 3907 = 16,003,072 pixels.
        assertFalse(isWithinPixelLimits(4096, 3907))
        assertFalse(isWithinPixelLimits(4096, 4096))
    }

    @Test
    fun `a picture without a size is refused`() {
        assertFalse(isWithinPixelLimits(0, 100))
        assertFalse(isWithinPixelLimits(100, 0))
        assertFalse(isWithinPixelLimits(-1, -1))
    }

    @Test
    fun `a declared size whose product overflows an int is still refused`() {
        assertFalse(isWithinPixelLimits(Int.MAX_VALUE, Int.MAX_VALUE))
        assertFalse(isWithinPixelLimits(50_000, 50_000))
    }

    // ── Sample size ─────────────────────────────────────────────────────────

    @Test
    fun `a picture no bigger than asked is decoded whole`() {
        assertEquals(1, sampleSizeFor(1920, 1080, 1920, 1080))
        assertEquals(1, sampleSizeFor(512, 512, 1920, 1080))
        assertEquals(1, sampleSizeFor(3839, 2159, 1920, 1080))
    }

    @Test
    fun `a bigger picture is halved while both sides stay at least the size asked`() {
        assertEquals(2, sampleSizeFor(3840, 2160, 1920, 1080))
        assertEquals(2, sampleSizeFor(4096, 3072, 1920, 1080))
        assertEquals(4, sampleSizeFor(4096, 4096, 960, 540))
        assertEquals(16, sampleSizeFor(4096, 4096, 256, 256))
    }

    @Test
    fun `the side closer to its request decides`() {
        // Halving again would leave the height under 1080 although the width has room to spare.
        assertEquals(2, sampleSizeFor(4096, 2400, 960, 1080))
    }

    @Test
    fun `a request without a size decodes as small as the picture allows`() {
        assertEquals(4096, sampleSizeFor(4096, 4096, 0, 0))
        assertEquals(1, sampleSizeFor(1, 1, -5, -5))
    }

    // ── Cache size ──────────────────────────────────────────────────────────

    @Test
    fun `the cache holds an eighth of the app's heap`() {
        assertEquals(24 * BYTES_PER_MB, bitmapCacheBytes(192))
        assertEquals(12 * BYTES_PER_MB, bitmapCacheBytes(96))
    }

    @Test
    fun `the cache never holds more than 64 MB`() {
        assertEquals(64 * BYTES_PER_MB, bitmapCacheBytes(512))
        assertEquals(64 * BYTES_PER_MB, bitmapCacheBytes(8192))
    }

    @Test
    fun `no heap means no cache`() {
        assertEquals(0, bitmapCacheBytes(0))
        assertEquals(0, bitmapCacheBytes(-1))
    }
}
