// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tinkernorth.trivia.databinding.ActivityMainBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : BaseScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate so core-splashscreen can swap Theme.App.Starting
        // (declared in the manifest) for Theme.Trivia (postSplashScreenTheme) before any view
        // inflates against the wrong attrs.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        bindMenuCards(setScaffoldContent(ActivityMainBinding::inflate))
    }

    // Start new trivia is still a placeholder, clickable for the ripple and the focus ring.
    private fun bindMenuCards(content: ActivityMainBinding) {
        listOf(content.cardStartNew, content.cardSettings, content.cardSupport).forEach { it.scaleOnFocus() }
        val nav = TriviaNavigator(this)
        content.cardSettings.setOnClickListener { nav.toSettings() }
        content.cardSupport.setOnClickListener { nav.toDonate() }
        // focusedByDefault places the initial focus from API 26; API 24 and 25 need the request.
        content.cardStartNew.requestFocus()
    }
}
