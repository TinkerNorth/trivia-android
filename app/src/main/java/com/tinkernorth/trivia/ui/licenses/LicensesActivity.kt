// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.os.Bundle
import com.tinkernorth.trivia.databinding.ActivityLicensesBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint

/** The open source licences, reached from Settings. For now it holds its title and says its list is on the way. */
@AndroidEntryPoint
class LicensesActivity : BaseScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = setScaffoldContent(ActivityLicensesBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
    }
}
