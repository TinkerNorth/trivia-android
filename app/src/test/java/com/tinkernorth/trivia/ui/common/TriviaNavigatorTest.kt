// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.tinkernorth.trivia.ui.menu.MainActivity
import io.mockk.every
import io.mockk.mockkConstructor
import io.mockk.unmockkConstructor
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class TriviaNavigatorTest {
    private class RecordingActivity : Activity() {
        var starts = 0
        var finishes = 0

        override fun startActivity(intent: Intent?) {
            starts += 1
        }

        override fun finish() {
            finishes += 1
        }
    }

    private val activity = RecordingActivity()
    private val targets = mutableListOf<Class<*>>()
    private val nav = TriviaNavigator(activity, ::recordingIntent)

    private fun recordingIntent(
        context: Context,
        target: Class<*>,
    ): Intent {
        check(context === activity) { "the reset intent must be built from the navigating screen" }
        targets += target
        return Intent()
    }

    // The platform Intent is a stub here: addFlags has to hand back the intent itself, or the
    // navigator would start a null one.
    @Before
    fun stubIntent() {
        mockkConstructor(Intent::class)
        every { anyConstructed<Intent>().addFlags(any()) } answers { self as Intent }
    }

    @After
    fun unstubIntent() {
        unmockkConstructor(Intent::class)
    }

    @Test
    fun `the way back to the main menu clears every screen above it in the same task`() {
        assertEquals(MainActivity::class.java, StackReset.TO_MAIN_MENU.target)
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP, StackReset.TO_MAIN_MENU.flags)
    }

    @Test
    fun `going back to the main menu launches the reset and closes the screen it leaves`() {
        nav.toMainMenu()

        verify(exactly = 1) { anyConstructed<Intent>().addFlags(StackReset.TO_MAIN_MENU.flags) }
        assertEquals(listOf<Class<*>>(MainActivity::class.java), targets)
        assertEquals(1, activity.starts)
        assertEquals(1, activity.finishes)
    }
}
