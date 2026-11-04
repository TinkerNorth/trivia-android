// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The licences with the remote: the focus starts on the first credit and pressing down walks the credits
 * one by one, stepping over the section headings, never dropping or leaving the screen; a licence text
 * holds the focus and scrolls with the D-pad.
 */
@RunWith(AndroidJUnit4::class)
class LicensesFocusTest {
    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @Test
    fun licences_start_on_the_first_credit_and_walk_the_credits_past_the_headings() {
        ActivityScenario.launch(LicensesActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first credit") { it.currentFocus != null }

            val walk = scenario.focusWalk(List(DOWNS) { KeyEvent.KEYCODE_DPAD_DOWN }, ::positionInList)

            var credits = emptyList<Int>()
            scenario.onActivity { activity ->
                val rows = (activity.findViewById<RecyclerView>(R.id.licenseList).adapter as LicensesAdapter).currentList
                credits = rows.indices.filter { rows[it] is LicenseRow.Credit }
            }
            assertEquals(credits.take(DOWNS + 1), walk)
        }
    }

    @Test
    fun a_licence_text_holds_the_focus_and_scrolls_with_the_d_pad() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent =
            Intent(context, LicenseTextActivity::class.java)
                .putExtra(LicenseTextActivity.EXTRA_ASSET_PATH, LicenseAssets.INTER_LICENSE)
                .putExtra(LicenseTextActivity.EXTRA_TITLE, "Inter")

        ActivityScenario.launch<LicenseTextActivity>(intent).use { scenario ->
            scenario.awaitScreen("the text, holding the focus") {
                val text = it.findViewById<RecyclerView>(R.id.licenseText)
                it.currentFocus === text && (text.adapter?.itemCount ?: 0) > 0
            }
            val top = scenario.scrollOffset()

            scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_DOWN), View::getId)
            scenario.awaitScreen("the text scrolled down") { it.scrollOffset() > top }
            val down = scenario.scrollOffset()
            scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_UP), View::getId)
            scenario.awaitScreen("the text scrolled back up") { it.scrollOffset() < down }

            scenario.onActivity { assertTrue(it.currentFocus?.id == R.id.licenseText) }
        }
    }

    private fun positionInList(view: View): Int = (view.parent as RecyclerView).getChildAdapterPosition(view)

    private fun ActivityScenario<LicenseTextActivity>.scrollOffset(): Int {
        var offset = 0
        onActivity { offset = it.scrollOffset() }
        return offset
    }

    private fun LicenseTextActivity.scrollOffset(): Int = findViewById<RecyclerView>(R.id.licenseText).computeVerticalScrollOffset()

    private companion object {
        // Past the last bundled credit and the LIBRARIES heading, into the libraries.
        const val DOWNS = 8
    }
}
