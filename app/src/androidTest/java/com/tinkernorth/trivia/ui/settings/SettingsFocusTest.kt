// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.view.KeyEvent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.hasFocus
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.chip.Chip
import com.tinkernorth.trivia.BuildConfig
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings with the remote: the focus starts on Change server, pressing down walks every row in order
 * (each row of chips entered on its chosen chip) without the focus ever dropping or leaving the screen,
 * the chips change with the remote, and the server and QR code dialogs open on the right view.
 */
@RunWith(AndroidJUnit4::class)
class SettingsFocusTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun preferences(): SharedPreferences = context.getSharedPreferences(USER_PREFERENCES, Context.MODE_PRIVATE)

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @Test
    fun settings_start_on_change_server_and_walk_every_row() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(ROWS.size) { KeyEvent.KEYCODE_DPAD_DOWN }, View::getId)

            assertEquals(ROWS + ROWS.last(), walk)
        }
    }

    @Test
    fun a_row_of_chips_is_entered_on_its_chosen_chip_wherever_it_stands() {
        preferences().edit().putInt(SECONDS_PER_SLIDE, 60).commit()

        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val keys = listOf(DOWN, DOWN, DOWN, KeyEvent.KEYCODE_DPAD_LEFT, DOWN)
            val walk = scenario.focusWalk(keys, View::getId)

            val expected =
                listOf(
                    R.id.cardChangeServer,
                    R.id.cardCheckConnection,
                    R.id.chipMusicMedium,
                    R.id.chipSeconds60,
                    R.id.chipSeconds45,
                    R.id.chipEndShow,
                )
            assertEquals(expected, walk)
        }
    }

    @Test
    fun the_remote_picks_a_chip_and_the_choice_is_kept() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            val walk = scenario.focusWalk(listOf(DOWN, DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER), View::getId)

            assertEquals(R.id.chipMusicHigh, walk.last())
            scenario.onActivity { assertTrue(it.findViewById<Chip>(R.id.chipMusicHigh).isChecked) }
            assertEquals("high", preferences().getString(MUSIC_LEVEL, null))
        }
    }

    @Test
    fun the_server_dialog_opens_on_its_address_field() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }

            scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_CENTER), View::getId)

            onView(withId(R.id.etServerAddress)).inRoot(isDialog()).check(matches(hasFocus()))
        }
    }

    @Test
    fun on_a_tv_a_link_opens_its_qr_code_with_close_focused_and_no_way_into_a_browser() {
        assumeTrue(isTelevision())

        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first focus") { it.currentFocus != null }
            scenario.onActivity { it.findViewById<View>(R.id.cardPrivacyPolicy).requestFocus() }

            scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_CENTER), View::getId)

            onView(withText(R.string.action_close)).inRoot(isDialog()).check(matches(hasFocus()))
            onView(withId(R.id.qrCode)).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText("trivia.tinkernorth.com/privacy")).inRoot(isDialog()).check(matches(isDisplayed()))
            onView(withText(R.string.qr_hint)).inRoot(isDialog()).check(matches(isDisplayed()))
            // Android TV's app quality guidelines forbid launching a browser: Close is the only button.
            onView(withId(android.R.id.button1)).inRoot(isDialog()).check(matches(withEffectiveVisibility(Visibility.GONE)))
            onView(withId(android.R.id.button3)).inRoot(isDialog()).check(matches(withEffectiveVisibility(Visibility.GONE)))
        }
    }

    private fun isTelevision(): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    private companion object {
        const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN

        // Backup schema, spelled out: the store tests pin the same names.
        const val USER_PREFERENCES = "user_preferences"
        const val SECONDS_PER_SLIDE = "slideshow_seconds_per_slide"
        const val MUSIC_LEVEL = "slideshow_music_level"

        // UPDATES shows only on the GitHub build, which checks for updates.
        val UPDATE_ROWS =
            if (BuildConfig.FLAVOR == "github") listOf(R.id.cardUpdateChecks, R.id.cardUpdateStatus) else emptyList()

        // Every row the remote stops on with the default server and the default choices, top to bottom.
        val ROWS =
            listOf(
                R.id.cardChangeServer,
                R.id.cardCheckConnection,
                R.id.chipMusicMedium,
                R.id.chipSecondsPack,
                R.id.chipEndShow,
                R.id.chipThemePack,
                R.id.cardCrashReports,
            ) + UPDATE_ROWS +
                listOf(
                    R.id.cardSupport,
                    R.id.cardPrivacyPolicy,
                    R.id.cardSourceCode,
                    R.id.cardLicenses,
                )
    }
}
