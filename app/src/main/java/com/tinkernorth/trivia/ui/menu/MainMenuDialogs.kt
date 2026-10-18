// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.common.withFocusOn

/** "Start over?", naming the kept trivia's pack, with Cancel, the safe choice, focused. */
internal fun MainActivity.showStartOverDialog(
    packTitle: String,
    onStartOver: () -> Unit,
): AlertDialog =
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.menu_start_over_title)
        .setMessage(getString(R.string.menu_start_over_message, packTitle))
        .setPositiveButton(R.string.action_start_over) { _, _ -> onStartOver() }
        .setNegativeButton(R.string.action_cancel, null)
        .create()
        .withFocusOn(DialogInterface.BUTTON_NEGATIVE)
        .also(AlertDialog::show)

/** "Stop the trivia? You'll lose your place.", with Cancel, the safe choice, focused. */
internal fun MainActivity.showStopDialog(onStop: () -> Unit): AlertDialog =
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.menu_stop_title)
        .setMessage(R.string.menu_stop_message)
        .setPositiveButton(R.string.action_stop) { _, _ -> onStop() }
        .setNegativeButton(R.string.action_cancel, null)
        .create()
        .withFocusOn(DialogInterface.BUTTON_NEGATIVE)
        .also(AlertDialog::show)
