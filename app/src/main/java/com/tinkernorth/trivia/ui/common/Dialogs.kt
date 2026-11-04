// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Gives [button] (DialogInterface.BUTTON_POSITIVE, _NEGATIVE or _NEUTRAL) the focus as the dialog
 * shows. On a TV a dialog does not reliably focus its first button, and a confirmation must start on its
 * safe choice, so the request is made once the buttons exist.
 */
fun AlertDialog.withFocusOn(button: Int): AlertDialog =
    apply {
        setOnShowListener { getButton(button)?.requestFocus() }
    }

/**
 * Closes the dialog when [owner] goes, for a dialog no screen keeps track of: its window would otherwise
 * outlive the screen it belongs to.
 */
fun AlertDialog.dismissWhenDestroyed(owner: LifecycleOwner) {
    val closeWithOwner = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) dismiss() }
    owner.lifecycle.addObserver(closeWithOwner)
    setOnDismissListener { owner.lifecycle.removeObserver(closeWithOwner) }
}
