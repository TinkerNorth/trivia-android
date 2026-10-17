// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R

/**
 * "Leave trivia?": Pause for later (which has the focus), Stay, or Stop, on the far side. Back or a
 * tap outside the dialog means Stay. On a TV a dialog does not reliably give the focus to its first
 * button, so it is asked for once the dialog shows.
 */
internal fun PlayerActivity.showLeaveDialog(
    onPauseForLater: () -> Unit,
    onStay: () -> Unit,
    onStop: () -> Unit,
): AlertDialog =
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.player_leave_title)
        .setMessage(R.string.player_leave_message)
        .setPositiveButton(R.string.action_pause_for_later) { _, _ -> onPauseForLater() }
        .setNegativeButton(R.string.action_stay) { _, _ -> onStay() }
        .setNeutralButton(R.string.action_stop) { _, _ -> onStop() }
        .setOnCancelListener { onStay() }
        .create()
        .withFocusOn(DialogInterface.BUTTON_POSITIVE)
        .also(AlertDialog::show)

/** "Start over?", with Cancel, the safe choice, focused. */
internal fun PlayerActivity.showStartOverDialog(onStartOver: () -> Unit): AlertDialog =
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.player_start_over_title)
        .setMessage(R.string.player_start_over_message)
        .setPositiveButton(R.string.action_start_over) { _, _ -> onStartOver() }
        .setNegativeButton(R.string.action_cancel, null)
        .create()
        .withFocusOn(DialogInterface.BUTTON_NEGATIVE)
        .also(AlertDialog::show)

private fun AlertDialog.withFocusOn(button: Int): AlertDialog =
    apply {
        setOnShowListener { getButton(button)?.requestFocus() }
    }
