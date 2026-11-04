// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseTextTest {
    @Test
    fun `a long text is cut into blocks of whole lines that join back into the text`() {
        val text = (1..100).joinToString("\n") { "line $it" }

        val blocks = textBlocksOf(text, linesPerBlock = 40)

        assertEquals(listOf(40, 40, 20), blocks.map { it.lines().size })
        assertEquals(text, blocks.joinToString("\n"))
    }

    @Test
    fun `line endings become new lines, and the closing one goes`() {
        assertEquals(listOf("one\ntwo\nthree"), textBlocksOf("one\r\ntwo\rthree\n"))
    }

    @Test
    fun `blank lines are kept, and an empty text has no blocks`() {
        assertEquals(listOf("one\n\ntwo"), textBlocksOf("one\n\ntwo"))
        assertEquals(emptyList<String>(), textBlocksOf(""))
    }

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

    @Test
    fun `only text files in the licenses folder count as licence texts`() {
        assertTrue(isLicenseAsset("licenses/fonts/Inter-OFL.txt"))
        assertTrue(isLicenseAsset("licenses/litert/THIRD_PARTY_NOTICE.txt"))
        listOf(
            "licenses/licenses.json",
            "fonts/Inter-OFL.txt",
            "licenses/../secret.txt",
            "/licenses/a.txt",
            "licenses//a.txt",
            "licenses",
        ).forEach {
            assertFalse(it, isLicenseAsset(it))
        }
    }
}
