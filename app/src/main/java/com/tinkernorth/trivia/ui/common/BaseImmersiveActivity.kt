// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.LayoutInflater
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.viewbinding.ViewBinding
import kotlin.math.max

// Full-screen screens (the slideshow) own the whole window: no scaffold, and the system bars stay
// hidden, coming back only for a moment when a touch user swipes in from an edge.
abstract class BaseImmersiveActivity : AppCompatActivity() {
    protected fun <B : ViewBinding> setImmersiveContent(inflate: (LayoutInflater) -> B): B {
        val content = inflate(layoutInflater)
        setContentView(content.root)
        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(content.root, ::padClearOfCutout)
        hideSystemBars()
        applyTriviaActivityTransitions()
        return content
    }

    // A dialog or another window taking focus can bring the bars back, so they are hidden again
    // whenever this window regains focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

// The left and right insets are mirrored so a cutout on one edge does not shift the content
// off-centre.
private fun padClearOfCutout(
    view: View,
    windowInsets: WindowInsetsCompat,
): WindowInsetsCompat {
    val insets =
        windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
    val mirror = max(insets.left, insets.right)
    view.updatePadding(left = mirror, top = insets.top, right = mirror, bottom = insets.bottom)
    return windowInsets
}
