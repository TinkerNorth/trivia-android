// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.viewbinding.ViewBinding
import com.tinkernorth.trivia.databinding.ScreenScaffoldBinding

// Standard screens inflate their content into @layout/screen_scaffold, so the shared chrome, the
// system-bar insets, the TV safe margins and the screen transitions are set up here once and no
// screen repeats them.
abstract class BaseScreenActivity : AppCompatActivity() {
    protected fun <B : ViewBinding> setScaffoldContent(inflate: (LayoutInflater, ViewGroup, Boolean) -> B): B {
        val scaffold = ScreenScaffoldBinding.inflate(layoutInflater)
        setContentView(scaffold.root)
        val content = inflate(layoutInflater, scaffold.screenContent, true)
        applyTriviaSystemBars(scaffold.root)
        applyTriviaActivityTransitions()
        return content
    }
}
