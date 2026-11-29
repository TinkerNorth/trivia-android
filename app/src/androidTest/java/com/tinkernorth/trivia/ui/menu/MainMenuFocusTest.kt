// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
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
import com.tinkernorth.trivia.ui.withAnimationsRemoved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main menu with the remote: where the focus starts with and without a trivia kept for later, that
 * pressing down walks its cards in order without the focus ever dropping or leaving the screen, and that
 * the support reminder never takes the first focus, is reached with the remote, and goes with Not now.
 * The walks over the cards alone put the reminder off first, as a host who said Not now would see them;
 * the reminder's own walks run with animations removed, since its heart would beat through them.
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
        putOffTheSupportReminder()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(DOWNS) { KeyEvent.KEYCODE_DPAD_DOWN }, View::getId)

            assertEquals(listOf(R.id.cardStartNew, R.id.cardSettings, R.id.cardSupport) + List(DOWNS - 2) { R.id.cardSupport }, walk)
        }
    }

    @Test
    fun main_menu_with_a_kept_trivia_starts_on_resume_and_walks_its_cards() {
        putOffTheSupportReminder()
        app.sessionStore.get().write(KEPT)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(DOWNS) { KeyEvent.KEYCODE_DPAD_DOWN }, View::getId)

            val cards = listOf(R.id.cardResume, R.id.cardStartNew, R.id.cardStop, R.id.cardSettings, R.id.cardSupport)
            assertEquals(cards + List(DOWNS + 1 - cards.size) { R.id.cardSupport }, walk)
        }
    }

    @Test
    fun a_long_pack_title_leaves_the_answer_position_and_status_readable() {
        putOffTheSupportReminder()
        val title = "The longest title for movie night with friends and family".padEnd(60, '!')
        app.sessionStore.get().write(KEPT.copy(packTitle = title))
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            screen.awaitScreen("the kept answer") {
                val label = it.findViewById<TextView>(R.id.tvResumePosition)
                label.isShown && label.layout != null && label.text.isNotEmpty()
            }
            screen.onActivity {
                val pack = it.findViewById<TextView>(R.id.tvResumePack)
                val status = it.findViewById<TextView>(R.id.tvResumeStatus)
                val position = it.findViewById<TextView>(R.id.tvResumePosition)
                assertEquals(title, pack.text.toString())
                if (pack.paint.measureText(title) > pack.width) assertTrue(pack.layout.getEllipsisCount(0) > 0)
                assertEquals(it.getString(R.string.menu_resume_paused), status.text.toString())
                assertTrue(position.text.contains(it.getString(R.string.menu_resume_position, 3, 12)))
                assertTrue(position.text.contains(it.getString(R.string.menu_resume_answer)))
                for (text in listOf(status, position)) {
                    val layout = text.layout
                    assertTrue(text.isShown && layout.lineCount > 0)
                    assertTrue((0 until layout.lineCount).all { line -> layout.getEllipsisCount(line) == 0 })
                    assertTrue(layout.getLineEnd(layout.lineCount - 1) == text.text.length)
                }
            }
        }
    }

    @Test
    fun start_over_sits_beside_resume_and_down_from_it_reaches_start_new_trivia() {
        putOffTheSupportReminder()
        app.sessionStore.get().write(KEPT)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN), View::getId)

            assertEquals(listOf(R.id.cardResume, R.id.cardStartOver, R.id.cardStartNew), walk)
        }
    }

    @Test
    fun the_support_reminder_never_takes_the_first_focus_and_left_from_the_cards_reaches_it() =
        withAnimationsRemoved {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.awaitScreen("the reminder") { it.findViewById<View>(R.id.donatePill).isShown && it.currentFocus != null }

                val walk =
                    scenario.focusWalk(
                        listOf(
                            KeyEvent.KEYCODE_DPAD_LEFT,
                            KeyEvent.KEYCODE_DPAD_LEFT,
                            KeyEvent.KEYCODE_DPAD_RIGHT,
                            KeyEvent.KEYCODE_DPAD_RIGHT,
                        ),
                        View::getId,
                    )

                assertEquals(
                    listOf(R.id.cardStartNew, R.id.btnDonatePillSupport, R.id.btnDonatePillDismiss, R.id.btnDonatePillSupport),
                    walk.take(4),
                )
                assertTrue("right from the reminder returns to the cards", walk.last() in MENU_CARDS)
            }
        }

    @Test
    fun not_now_puts_the_reminder_away_for_a_day_and_hands_the_focus_back_to_the_cards() =
        withAnimationsRemoved {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.awaitScreen("the reminder") { it.findViewById<View>(R.id.donatePill).isShown && it.currentFocus != null }

                val keys = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER)
                val walk = scenario.focusWalk(keys, View::getId)
                scenario.awaitScreen("the reminder to go") { !it.findViewById<View>(R.id.donatePill).isShown }

                assertEquals(listOf(R.id.cardStartNew, R.id.btnDonatePillSupport, R.id.btnDonatePillDismiss, R.id.cardStartNew), walk)
                val putOffAt = preferences().getLong(DISMISSED_AT, 0L)
                assertTrue("Not now is remembered", System.currentTimeMillis() - putOffAt in 0 until DAY_MS)
            }
        }

    private fun preferences() = app.getSharedPreferences(USER_PREFERENCES, Context.MODE_PRIVATE)

    // As a host who said Not now a moment ago: the reminder stays away for the rest of the day.
    private fun putOffTheSupportReminder() {
        preferences().edit().putLong(DISMISSED_AT, System.currentTimeMillis()).commit()
    }

    private companion object {
        const val USER_PREFERENCES = "user_preferences"
        const val DISMISSED_AT = "donate_pill_dismissed_at"
        const val DAY_MS = 24L * 60 * 60 * 1000

        val MENU_CARDS = setOf(R.id.cardResume, R.id.cardStartOver, R.id.cardStartNew, R.id.cardStop, R.id.cardSettings, R.id.cardSupport)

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
