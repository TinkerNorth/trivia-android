// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.content.DialogInterface
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.common.withFocusOn

/**
 * "Replace the trivia in progress?", naming the trivia kept for later, with Keep it, the safe choice,
 * focused, and Replace. Back or a tap outside the dialog means Keep it.
 */
internal fun PackListActivity.showReplaceDialog(
    keptTitle: String,
    onReplace: () -> Unit,
    onKeep: () -> Unit,
): AlertDialog =
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.packs_replace_title)
        .setMessage(getString(R.string.packs_replace_message, keptTitle))
        .setPositiveButton(R.string.action_replace) { _, _ -> onReplace() }
        .setNegativeButton(R.string.action_keep_it) { _, _ -> onKeep() }
        .setOnCancelListener { onKeep() }
        .create()
        .withFocusOn(DialogInterface.BUTTON_NEGATIVE)
        .also(AlertDialog::show)
