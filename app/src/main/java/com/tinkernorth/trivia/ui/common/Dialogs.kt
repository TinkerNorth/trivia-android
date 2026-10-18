// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import androidx.appcompat.app.AlertDialog

/**
 * Gives [button] (DialogInterface.BUTTON_POSITIVE, _NEGATIVE or _NEUTRAL) the focus as the dialog
 * shows. On a TV a dialog does not reliably focus its first button, and a confirmation must start on its
 * safe choice, so the request is made once the buttons exist.
 */
fun AlertDialog.withFocusOn(button: Int): AlertDialog =
    apply {
        setOnShowListener { getButton(button)?.requestFocus() }
    }
