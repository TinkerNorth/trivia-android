// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.os.Bundle
import com.tinkernorth.trivia.databinding.ActivityDonateBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.scrollsTextWithDpad
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint

/**
 * The Support screen, reached from the main menu and from Settings. Each distribution brings its own, since
 * how a tip is left depends on where the app came from; for now it tells why support matters, in a card the
 * remote scrolls while its text runs past the screen.
 */
@AndroidEntryPoint
class DonateActivity : BaseScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = setScaffoldContent(ActivityDonateBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        binding.donateStoryPanel.scrollsTextWithDpad(binding.donateStory)
    }
}
