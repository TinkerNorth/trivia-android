// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tinkernorth.trivia.databinding.ActivityMainBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : BaseScreenActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate so core-splashscreen can swap Theme.App.Starting
        // (declared in the manifest) for Theme.Trivia (postSplashScreenTheme) before any view
        // inflates against the wrong attrs.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setScaffoldContent(ActivityMainBinding::inflate)
    }
}
