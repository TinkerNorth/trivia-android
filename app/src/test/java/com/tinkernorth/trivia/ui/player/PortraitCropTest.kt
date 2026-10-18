// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.Focus
import org.junit.Assert.assertEquals
import org.junit.Test

class PortraitCropTest {
    @Test
    fun `a square picture is shown whole, whatever its focus`() {
        for (focus in listOf(DEFAULT_FOCUS, Focus(0f, 0f), Focus(1f, 1f))) {
            assertEquals(focus.toString(), PortraitCrop(0f, 0f, 500f), portraitCropOf(500, 500, focus))
        }
    }

    @Test
    fun `a tall cutout with its face high up shows its top square, so the head is never cut`() {
        // The sample's cutouts: 480 by 600, the face where a face usually is.
        assertEquals(PortraitCrop(0f, 0f, 480f), portraitCropOf(480, 600, DEFAULT_FOCUS))
        assertEquals(PortraitCrop(0f, 0f, 480f), portraitCropOf(480, 600, Focus(0.5f, 0.1f)))
    }

    @Test
    fun `a face lower down moves the square down, no further than the picture's bottom`() {
        assertEquals(PortraitCrop(0f, 60f, 480f), portraitCropOf(480, 600, Focus(0.5f, 0.5f)))
        assertEquals(PortraitCrop(0f, 120f, 480f), portraitCropOf(480, 600, Focus(0.5f, 0.9f)))
    }

    @Test
    fun `a wide photo shows the square around the face, within its edges`() {
        assertEquals(PortraitCrop(300f, 0f, 1000f), portraitCropOf(1600, 1000, Focus(0.5f, 0.4f)))
        assertEquals(PortraitCrop(0f, 0f, 1000f), portraitCropOf(1600, 1000, Focus(0.3f, 0.4f)))
        assertEquals(PortraitCrop(600f, 0f, 1000f), portraitCropOf(1600, 1000, Focus(0.7f, 0.4f)))
    }

    @Test
    fun `the photo of the sample's on-device star shows from its top down`() {
        // sally-ride-original.jpg, 768 by 960, its face at 0.51 and 0.35.
        assertEquals(PortraitCrop(0f, 0f, 768f), portraitCropOf(768, 960, Focus(0.51f, 0.35f)))
    }

    @Test
    fun `a picture with no pixels gives a square of one rather than nothing`() {
        assertEquals(PortraitCrop(0f, 0f, 1f), portraitCropOf(0, 0, DEFAULT_FOCUS))
    }
}
