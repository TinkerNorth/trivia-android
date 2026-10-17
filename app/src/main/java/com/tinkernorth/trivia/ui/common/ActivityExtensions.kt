// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.ImageButton
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tinkernorth.trivia.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// SystemBarStyle.auto flips icon colour with the resolved uiMode; chosen over the theme-level
// windowLightStatusBar / windowLightNavigationBar attrs (API 23 / 27 gated) so the bars track
// AppCompatDelegate.setDefaultNightMode across the full minSdk range.
fun AppCompatActivity.applyTriviaSystemBars(root: View) {
    val barStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets -> padRootForSystemBars(v, insets) }
}

private fun padRootForSystemBars(
    v: View,
    insets: WindowInsetsCompat,
): WindowInsetsCompat {
    val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
    v.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
    return insets
}

// Pre-34 has no CLOSE override; the OPEN-only fallback is fine since the platform close cut is
// fast.
fun AppCompatActivity.applyTriviaActivityTransitions() {
    if (animationsDisabled()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        overrideActivityTransition(
            Activity.OVERRIDE_TRANSITION_OPEN,
            R.anim.fade_through_enter,
            R.anim.fade_through_exit,
        )
        overrideActivityTransition(
            Activity.OVERRIDE_TRANSITION_CLOSE,
            R.anim.fade_through_enter,
            R.anim.fade_through_exit,
        )
    } else {
        overridePendingTransitionLegacy(R.anim.fade_through_enter, R.anim.fade_through_exit)
    }
}

// Marker: Activity.overridePendingTransition is deprecated from 34, where overrideActivityTransition
// (the branch above) replaces it. Below 34 it is the only per-activity transition override, and
// the theme-level alternative (windowAnimationStyle) would also change the close animation
// and the accessibility gate this path honours. The right fix is a minSdk of 34; until then the
// deprecated call lives here and nowhere else.
@Suppress("DEPRECATION")
private fun Activity.overridePendingTransitionLegacy(
    enterAnim: Int,
    exitAnim: Int,
) {
    overridePendingTransition(enterAnim, exitAnim)
}

/**
 * Wires a screen's toolbar: the navigation arrow goes back through the back dispatcher, so a
 * screen's own back callback sees the arrow exactly as it sees the remote's Back key.
 *
 * On a television the arrow stays visible but leaves the focus order. The remote's Back key already
 * does the arrow's job, and a focus stop in the top corner is one more press between the viewer and
 * the screen's first row. It has to happen in code: ImageButton makes itself focusable in its own
 * constructor, after any style has been applied.
 */
fun AppCompatActivity.setupTriviaToolbar(toolbar: Toolbar) {
    toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
    if (isTelevision()) toolbar.navigationButton()?.isFocusable = false
}

// Toolbar keeps its navigation button private: it is the child showing the navigation icon.
private fun Toolbar.navigationButton(): View? {
    val icon = navigationIcon ?: return null
    return children.firstOrNull { it is ImageButton && it.drawable === icon }
}

/** True on a television: a D-pad instead of touch, and a viewer across the room. */
internal fun Context.isTelevision(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

/**
 * True when the system-wide animator duration scale is 0: the "remove
 * animations" toggle in Settings → Accessibility (and Developer Options).
 * Material widgets check this internally; the activity transitions and the
 * focus scale run animations of their own, so they gate themselves on it.
 *
 * Defaults to "animations enabled" on any error or unexpected float
 * format (Settings.Global.getFloat throws SettingNotFoundException on a
 * missing key; older OS images sometimes do).
 */
internal fun Context.animationsDisabled(): Boolean =
    try {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE) == 0f
    } catch (_: Settings.SettingNotFoundException) {
        false
    }

/**
 * Collects [flow] while the owner is at least STARTED and stops when it is not.
 *
 * This is the shape every screen observer wants: a screen in the background must not keep
 * rendering into views nobody is looking at, and must pick the state back up on return.
 */
internal fun <T> LifecycleOwner.observeWhileStarted(
    flow: Flow<T>,
    onEach: suspend (T) -> Unit,
) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) { flow.collect { onEach(it) } }
    }
}
