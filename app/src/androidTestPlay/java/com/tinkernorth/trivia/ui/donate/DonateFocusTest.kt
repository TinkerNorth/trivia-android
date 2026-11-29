// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.content.res.Configuration
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Google Play build's Support screen with the remote, on a TV, when there is no tip to pick: Google
 * Play's billing is not on the device, or has no prices for this build. The card of why support matters
 * then has the focus from the start, holds it against the keys that lead nowhere and scrolls with the
 * D-pad, so the focus never drops or hides in the column of tips.
 */
@RunWith(AndroidJUnit4::class)
class DonateFocusTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @Test
    fun without_a_tip_to_pick_the_story_has_the_first_focus_and_scrolls_with_the_d_pad() {
        assumeTrue(isTelevision())

        ActivityScenario.launch(DonateActivity::class.java).use { scenario ->
            scenario.awaitScreen("Google Play's answer") { !it.asksGooglePlay() }
            var hasBillingControls = false
            scenario.onActivity {
                hasBillingControls =
                    it.findViewById<ViewGroup>(R.id.tipTiers).childCount > 0 ||
                    it.findViewById<ViewGroup>(R.id.planTiers).childCount > 0 ||
                    it.findViewById<View>(R.id.manageSubscription).isShown
            }
            assumeTrue("This device has a purchase or subscription to manage", !hasBillingControls)
            scenario.onActivity {
                assertFalse(it.findViewById<View>(R.id.tipOptions).isShown)
                assertFalse(it.findViewById<View>(R.id.monthlyOptions).isShown)
            }

            val walk = scenario.focusWalk(listOf(LEFT, DOWN, DOWN), View::getId)
            scenario.awaitScreen("the story scrolled") { it.findViewById<NestedScrollView>(R.id.donateStory).scrollY > 0 }
            val back = scenario.focusWalk(listOf(UP, RIGHT), View::getId)

            assertEquals(List(walk.size + back.size) { R.id.donateStoryPanel }, walk + back)

            scenario.onActivity { activity ->
                val story = activity.findViewById<NestedScrollView>(R.id.donateStory)
                val sections = story.getChildAt(0) as ViewGroup
                story.scrollTo(0, 0)
                // Keep the actual closing line. The full hero alone can still overflow a TV viewport.
                val thanks = sections.children.filterIsInstance<TextView>().single { it.text == activity.getString(R.string.donate_thanks) }
                sections.children.filter { it !== thanks }.forEach { it.visibility = View.GONE }
            }
            scenario.awaitScreen("the whole story fits") { activity ->
                val story = activity.findViewById<NestedScrollView>(R.id.donateStory)
                !story.canScrollVertically(1) && !story.canScrollVertically(-1)
            }
            val fitted = scenario.focusWalk(listOf(DOWN, LEFT, RIGHT), View::getId)
            assertEquals(List(fitted.size) { R.id.donateStoryPanel }, fitted)
        }
    }

    private fun DonateActivity.asksGooglePlay(): Boolean {
        val status = findViewById<TextView>(R.id.donateStatus)
        return status.isShown && status.text.toString() == getString(R.string.donate_loading)
    }

    private fun isTelevision(): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

    private companion object {
        const val LEFT = KeyEvent.KEYCODE_DPAD_LEFT
        const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT
        const val UP = KeyEvent.KEYCODE_DPAD_UP
        const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
    }
}
