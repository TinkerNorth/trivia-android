// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.view.KeyEvent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.TriviaApplication
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main menu with the remote: where the focus starts with and without a trivia kept for later, and
 * that pressing down walks its cards in order without the focus ever dropping or leaving the screen.
 */
@RunWith(AndroidJUnit4::class)
class MainMenuFocusTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TriviaApplication

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @Test
    fun main_menu_without_a_trivia_starts_on_start_new_trivia_and_walks_its_cards() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(DOWNS) { KeyEvent.KEYCODE_DPAD_DOWN }, View::getId)

            assertEquals(listOf(R.id.cardStartNew, R.id.cardSettings, R.id.cardSupport) + List(DOWNS - 2) { R.id.cardSupport }, walk)
        }
    }

    @Test
    fun main_menu_with_a_kept_trivia_starts_on_resume_and_walks_its_cards() {
        app.sessionStore.get().write(KEPT)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(DOWNS) { KeyEvent.KEYCODE_DPAD_DOWN }, View::getId)

            val cards = listOf(R.id.cardResume, R.id.cardStartNew, R.id.cardStop, R.id.cardSettings, R.id.cardSupport)
            assertEquals(cards + List(DOWNS + 1 - cards.size) { R.id.cardSupport }, walk)
        }
    }

    @Test
    fun start_over_sits_beside_resume_and_down_from_it_reaches_start_new_trivia() {
        app.sessionStore.get().write(KEPT)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN), View::getId)

            assertEquals(listOf(R.id.cardResume, R.id.cardStartOver, R.id.cardStartNew), walk)
        }
    }

    private companion object {
        // More presses than the menu has cards, so the last card is held against the bottom too.
        const val DOWNS = 6

        // A trivia paused on the answer to question 3; its folder is not needed to show the menu.
        val KEPT =
            SessionSnapshot(
                sessionId = "kept-session",
                packId = "night",
                packTitle = "Movie night",
                packVersionHash = "0".repeat(64),
                questionCount = 12,
                slideIndex = 5,
                slideElapsedMs = 0,
                status = SessionStatus.Paused,
                questionSeconds = 30,
                answerSeconds = 30,
                createdAtMs = 0,
                themeChoice = "pack",
            )
    }
}
