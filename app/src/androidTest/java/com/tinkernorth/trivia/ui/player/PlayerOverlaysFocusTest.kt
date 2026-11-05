// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityPlayerBinding
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.leaveTouchMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The player's overlays and the focus: only the overlay on screen can hold it. When the app was closed in
 * the background and its player screen is made again, Android puts the focus back on the view that had
 * it, which can be a button of an overlay the show has since left, such as Cancel of a preparation that
 * ended with the app; that request must fail, or the focus would sit unseen under the pause overlay.
 */
@RunWith(AndroidJUnit4::class)
class PlayerOverlaysFocusTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = ContextThemeWrapper(instrumentation.targetContext, R.style.Theme_Trivia_Overlay)

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @Test
    fun the_buttons_of_hidden_overlays_never_take_the_focus_from_the_one_on_screen() {
        instrumentation.runOnMainSync {
            val binding = ActivityPlayerBinding.inflate(LayoutInflater.from(context))
            val overlays = PlayerOverlays(binding, ContextStringLookup(context))

            overlays.render(PlayerOverlay.Paused(packTitle = PACK, status = UiText.Verbatim(STATUS)))

            assertTrue("Resume has the focus", binding.overlayPause.btnResume.isFocused)
            assertFalse("Cancel of a preparation", binding.overlayPrepare.btnCancelPreparation.requestFocus())
            assertFalse("Start of the ready card", binding.overlayReady.btnStart.requestFocus())
            assertFalse("Retry of a failure", binding.overlayFailure.btnRetry.requestFocus())
            assertTrue("Resume keeps the focus", binding.overlayPause.btnResume.isFocused)
        }
    }

    @Test
    fun an_overlay_that_comes_up_again_takes_the_focus_on_its_first_button() {
        instrumentation.runOnMainSync {
            val binding = ActivityPlayerBinding.inflate(LayoutInflater.from(context))
            val overlays = PlayerOverlays(binding, ContextStringLookup(context))

            overlays.render(PlayerOverlay.Paused(packTitle = PACK, status = UiText.Verbatim(STATUS)))
            overlays.render(PlayerOverlay.None)
            overlays.render(PlayerOverlay.Paused(packTitle = PACK, status = UiText.Verbatim(STATUS)))

            assertTrue("Resume has the focus", binding.overlayPause.btnResume.isFocused)
        }
    }

    private companion object {
        const val PACK = "Movie night"
        const val STATUS = "Question 3 of 11"
    }
}
