// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.DialogInterface
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.DialogQrBinding

/**
 * Opens [url], the page called [title], the way this device can. A TV shows the page's QR code first: most
 * TVs have no browser, and a phone held up to the screen is the quicker way in anyway. A phone opens its
 * browser, and shows the QR code only when it has none.
 */
fun ComponentActivity.openLink(
    url: String,
    title: String,
) {
    if (isTelevision()) {
        showQrDialog(url, title, browserFailed = false)
    } else {
        openExternalLink(url) { showQrDialog(url, title, browserFailed = true) }
    }
}

/**
 * The QR code dialog: the page's code, black on white, its short address under it and a line saying what
 * to do. Close has the focus. Open in browser hands the page to the browser; once a browser has failed to
 * open, the dialog comes back without it and says why the code is there.
 */
internal fun ComponentActivity.showQrDialog(
    url: String,
    title: String,
    browserFailed: Boolean,
): AlertDialog {
    val builder = MaterialAlertDialogBuilder(this)
    val content = DialogQrBinding.inflate(LayoutInflater.from(builder.context))
    content.qrCode.setContent(url)
    content.tvQrUrl.text = shortUrlOf(url)
    content.tvQrHint.setText(if (browserFailed) R.string.qr_no_browser else R.string.qr_hint)
    builder
        .setTitle(title)
        .setView(content.root)
        .setNegativeButton(R.string.action_close, null)
    if (!browserFailed) {
        builder.setPositiveButton(R.string.action_open_in_browser) { _, _ ->
            openExternalLink(url) { showQrDialog(url, title, browserFailed = true) }
        }
    }
    val dialog = builder.create().withFocusOn(DialogInterface.BUTTON_NEGATIVE)
    dialog.dismissWhenDestroyed(this)
    dialog.show()
    return dialog
}
