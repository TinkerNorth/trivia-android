// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerScreensTest {
    private val screens = PlayerScreens()

    @Test
    fun `one screen makes the player when it starts and releases it when it stops`() {
        assertTrue(screens.started())
        assertTrue(screens.stopped())
        assertTrue("a screen started again makes a player again", screens.started())
    }

    @Test
    fun `a new screen starting before the old one stops keeps the player`() {
        assertTrue(screens.started())
        assertFalse("the new screen finds the player there", screens.started())
        assertFalse("the old screen stopping leaves it to the new one", screens.stopped())
        assertTrue("the new screen stopping releases it", screens.stopped())
    }

    @Test
    fun `a stop with no screen started releases nothing and leaves the count alone`() {
        assertFalse(screens.stopped())
        assertTrue(screens.started())
    }
}
