// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.View
import android.widget.CompoundButton
import android.widget.Switch
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE

/**
 * Makes this card the control for [switch], which only shows the choice: the card takes the focus and the
 * click, so the remote lands on a large target with the brand focus treatment, and a screen reader hears
 * the card's words as one switch, on or off. The layout keeps the switch out of the focus order and out
 * of the accessibility tree, and the screen moves it whenever the choice changes.
 */
fun View.actAsSwitchFor(switch: CompoundButton) {
    ViewCompat.setAccessibilityDelegate(
        this,
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Switch::class.java.name
                info.isCheckable = true
                info.checked = if (switch.isChecked) CHECKED_STATE_TRUE else CHECKED_STATE_FALSE
            }
        },
    )
}
