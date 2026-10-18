// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import android.os.Bundle
import com.tinkernorth.trivia.databinding.ActivitySettingsBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint

/** Settings, reached from the main menu. For now it holds its title and says its sections are on the way. */
@AndroidEntryPoint
class SettingsActivity : BaseScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = setScaffoldContent(ActivitySettingsBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
    }
}
