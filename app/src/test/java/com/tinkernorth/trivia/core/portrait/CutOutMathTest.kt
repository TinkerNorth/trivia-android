// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import com.tinkernorth.trivia.core.model.Focus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CutOutMathTest {
    // ── The square around the face ──────────────────────────────────────────

    @Test
    fun `the square is as wide as the shorter side and centred on the face`() {
        // The sample's Sally Ride: 768 by 960, the face at 0.51 by 0.35.
        assertEquals(SquareCrop(left = 8, top = -48, side = 768), squareCropAround(768, 960, Focus(0.51f, 0.35f)))
        assertEquals(SquareCrop(left = 200, top = 0, side = 600), squareCropAround(1000, 600, Focus(0.5f, 0.5f)))
        assertEquals(SquareCrop(left = 0, top = 0, side = 500), squareCropAround(500, 500, Focus(0.5f, 0.5f)))
    }

    @Test
    fun `a face near an edge takes the square past it rather than shifting the face off centre`() {
        val crop = squareCropAround(800, 1000, Focus(0f, 0f))

        assertEquals(SquareCrop(left = -400, top = -400, side = 800), crop)
        assertEquals(SquareArea(left = 400, top = 400, right = 800, bottom = 800), crop.pictureAreaIn(800, 1000))
    }

    @Test
    fun `a focus off the picture or not a number centres the square where a face usually is`() {
        val expected = SquareCrop(left = 0, top = -100, side = 1000)

        assertEquals(expected, squareCropAround(1000, 1000, Focus(2f, -1f)))
        assertEquals(expected, squareCropAround(1000, 1000, Focus(Float.NaN, 0.5f)))
    }

    @Test
    fun `the picture's part of the square leaves out the padding on every side`() {
        val area = SquareCrop(left = 8, top = -48, side = 768).pictureAreaIn(768, 960)

        assertEquals(SquareArea(left = 0, top = 48, right = 760, bottom = 768), area)
        assertTrue(area.contains(0, 48))
        assertTrue(area.contains(759, 767))
        assertFalse(area.contains(760, 100))
        assertFalse(area.contains(10, 47))
    }

    @Test
    fun `the square's pixels come from the picture and the padding repeats its nearest edge`() {
        // A 3 by 2 picture: a b c over d e f.
        val picture = intArrayOf(A, B, C, D, E, F)

        assertArrayEquals(intArrayOf(A, A, B, A, A, B, D, D, E), squarePixelsOf(picture, 3, 2, SquareCrop(-1, -1, 3)))
        assertArrayEquals(intArrayOf(B, C, E, F), squarePixelsOf(picture, 3, 2, SquareCrop(1, 0, 2)))
    }

    // ── The model's grid ────────────────────────────────────────────────────

    @Test
    fun `the model reads red, green and blue from 0 to 1 and never the transparency`() {
        val square = intArrayOf(0xFF336699.toInt(), 0x00336699, 0x80336699.toInt(), 0xFF336699.toInt())

        val input = modelInputOf(square, side = 2, inputSide = 4)

        assertEquals(4 * 4 * MODEL_CHANNELS, input.size)
        for (pixel in 0 until 16) {
            assertEquals(0x33 / 255f, input[pixel * 3], TOLERANCE)
            assertEquals(0x66 / 255f, input[pixel * 3 + 1], TOLERANCE)
            assertEquals(0x99 / 255f, input[pixel * 3 + 2], TOLERANCE)
        }
    }

    @Test
    fun `shrinking for the model blends the pixels each value covers`() {
        // Four columns of red, 0, 100, 200 and 255, shrunk to two: each takes the middle of its pair.
        val row = intArrayOf(0, 100, 200, 255).map { red -> red shl 16 }
        val square = IntArray(16) { index -> row[index % 4] }

        val input = modelInputOf(square, side = 4, inputSide = 2)

        assertEquals(50f / 255f, input[0], TOLERANCE)
        assertEquals(227.5f / 255f, input[3], TOLERANCE)
        assertEquals(0f, input[1], TOLERANCE)
        assertEquals(0f, input[2], TOLERANCE)
    }

    @Test
    fun `growing the mask lines pixel centres up and repeats the edges`() {
        // Two columns, 0 and 1, grown to four: the outer values repeat, the inner ones are a quarter in.
        val mask = floatArrayOf(0f, 1f, 0f, 1f)

        val grown = resizedMask(mask, maskSide = 2, side = 4)

        for (y in 0 until 4) {
            assertArrayEquals(floatArrayOf(0f, 0.25f, 0.75f, 1f), grown.copyOfRange(y * 4, y * 4 + 4), TOLERANCE)
        }
    }

    @Test
    fun `shrinking the mask for a small photo takes the middle of each pair`() {
        val row = floatArrayOf(0f, 0.2f, 0.6f, 1f)
        val mask = FloatArray(16) { index -> row[index % 4] }

        val shrunk = resizedMask(mask, maskSide = 4, side = 2)

        assertArrayEquals(floatArrayOf(0.1f, 0.8f, 0.1f, 0.8f), shrunk, TOLERANCE)
    }

    @Test
    fun `a mask at its own size comes back unchanged`() {
        val mask = floatArrayOf(0f, 0.3f, 0.9f, 0.1f, 0.5f, 1f, 0.7f, 0.2f, 0.4f)

        assertArrayEquals(mask, resizedMask(mask, maskSide = 3, side = 3), 0f)
    }

    // ── The model's shape ───────────────────────────────────────────────────

    @Test
    fun `the selfie model's square picture in and confidence out are understood`() {
        assertEquals(ModelSides(inputSide = 256, outputSide = 256), modelSidesOf(intArrayOf(1, 256, 256, 3), intArrayOf(1, 256, 256, 1)))
    }

    @Test
    fun `any other shape of model is refused`() {
        val confidence = intArrayOf(1, 256, 256, 1)

        // The landscape variant of the model, a picture with transparency, no batch, several classes, nothing.
        assertNull(modelSidesOf(intArrayOf(1, 144, 256, 3), intArrayOf(1, 144, 256, 1)))
        assertNull(modelSidesOf(intArrayOf(1, 256, 256, 4), confidence))
        assertNull(modelSidesOf(intArrayOf(256, 256, 3), confidence))
        assertNull(modelSidesOf(intArrayOf(1, 256, 256, 3), intArrayOf(1, 256, 256, 6)))
        assertNull(modelSidesOf(IntArray(0), IntArray(0)))
        assertNull(modelSidesOf(intArrayOf(1, 0, 0, 3), intArrayOf(1, 0, 0, 1)))
    }

    private companion object {
        const val TOLERANCE = 1e-5f

        const val A = 0xFF000001.toInt()
        const val B = 0xFF000002.toInt()
        const val C = 0xFF000003.toInt()
        const val D = 0xFF000004.toInt()
        const val E = 0xFF000005.toInt()
        const val F = 0xFF000006.toInt()
    }
}
