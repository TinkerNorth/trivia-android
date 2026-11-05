// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// How the remote scrolls a text: a licence on its own screen, or a column of text beside the buttons.
class DpadScrollTest {
    @Test
    fun `the D-pad scrolls a third of the screen and the page keys most of one`() {
        assertEquals(300, scrollDeltaFor(KeyEvent.KEYCODE_DPAD_DOWN, viewportPx = 900))
        assertEquals(-300, scrollDeltaFor(KeyEvent.KEYCODE_DPAD_UP, viewportPx = 900))
        listOf(KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD).forEach {
            assertEquals(810, scrollDeltaFor(it, viewportPx = 900))
        }
        listOf(KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_REWIND).forEach {
            assertEquals(-810, scrollDeltaFor(it, viewportPx = 900))
        }
    }

    @Test
    fun `other keys are left alone, so Back and the rest work as everywhere else`() {
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_VOLUME_UP).forEach {
            assertNull(scrollDeltaFor(it, viewportPx = 900))
        }
    }
}
