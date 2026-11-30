// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.end

import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ActivityEndBinding
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scrollsTextWithDpad
import com.tinkernorth.trivia.ui.donate.DonatePill
import dagger.hilt.android.AndroidEntryPoint

/**
 * The end of a trivia, which the player hands over to when the machine shows the end: "That's the end of
 * <pack>", Play again (which has the focus) and Main menu, which ends the trivia; then everything the pack
 * credits and the music's credit, each in full, and the support reminder row. It is a screen of its own
 * rather than an overlay in the player, so the reminder never stands in the player.
 *
 * Back goes to the main menu and keeps the finished trivia there, to play again or stop, as Pause for later
 * keeps a paused one; only Main menu ends it. On a TV the credits stand on the right, in a card the remote
 * scrolls when they run long.
 */
@AndroidEntryPoint
class EndActivity : BaseScreenActivity() {
    private val viewModel: EndViewModel by viewModels()
    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivityEndBinding
    private lateinit var donatePill: DonatePill
    private var focused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityEndBinding::inflate)
        binding.btnPlayAgain.setOnClickListener { playAgain() }
        binding.btnMainMenu.setOnClickListener { mainMenu() }
        // Only a TV's layout sets the credits in a card of their own beside the buttons.
        val credits = binding.endCredits
        if (credits != null) binding.endCreditsPanel?.scrollsTextWithDpad(credits)
        donatePill = DonatePill(binding.donatePill, onSupport = nav::toDonate, onNotNow = ::putOffSupportReminder)
        onBackPressedDispatcher.addCallback(this) {
            if (viewModel.uiState.value.movieTime) mainMenu() else nav.toMainMenu()
        }
        observeWhileStarted(viewModel.uiState, ::render)
    }

    private fun render(state: EndUiState) {
        // Stopped elsewhere, or never there: nothing ended to show.
        if (state.phase == SessionPhase.None) {
            finish()
            return
        }
        val strings = ContextStringLookup(this)
        binding.endTitle.text = state.title?.resolve(strings)
        binding.btnPlayAgain.isVisible = !state.movieTime
        binding.endCreditsText.isVisible = state.credits.isNotEmpty()
        binding.endCreditsText.text = state.credits.joinToString(separator = "\n")
        binding.endMusic.isVisible = state.music != null
        binding.endMusic.text = state.music?.resolve(strings)
        binding.endAboutLabel.isVisible = state.credits.isNotEmpty() || state.music != null
        donatePill.render(state.supportReminder)
        // focusedByDefault places the first focus from API 26 only.
        if (!focused && state.title != null) {
            focused = true
            if (state.movieTime) binding.btnMainMenu.requestFocus() else binding.btnPlayAgain.requestFocus()
        }
    }

    private fun playAgain() {
        viewModel.playAgain()
        nav.toPlayer()
        finish()
    }

    private fun mainMenu() {
        viewModel.mainMenu()
        nav.toMainMenu()
    }

    // The focus leaves the reminder before it slides away, for the button the screen opens on.
    private fun putOffSupportReminder() {
        binding.btnPlayAgain.requestFocus()
        viewModel.putOffSupportReminder()
    }
}
