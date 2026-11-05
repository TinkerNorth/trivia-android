// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.DialogQrBinding

/**
 * Opens [url], the page called [title], the way this device can. A TV shows the page's QR code first: most
 * TVs have no browser, and a phone held up to the screen is the quicker way in anyway. A phone opens its
 * browser, and shows the QR code only when it has none. [hint], when given, takes the place of the line
 * under the code, for a page with another way in (Google Play's own subscriptions page, from its app).
 */
fun ComponentActivity.openLink(
    url: String,
    title: String,
    @StringRes hint: Int? = null,
) {
    if (isTelevision()) {
        showQrDialog(url, title, browserFailed = false, hint)
    } else {
        openExternalLink(url) { showQrDialog(url, title, browserFailed = true, hint) }
    }
}

/**
 * The QR code dialog: the page's code, black on white, its short address under it and a line saying what
 * to do. Close has the focus. Open in browser hands the page to the browser and leaves the dialog up: a
 * browser opens over it, while many TVs answer with a stand-in that only says there is no browser, and
 * the code then has to stay on screen. When nothing at all can open the page, the dialog says so in place
 * of its line and drops the button. [browserFailed] opens it that way from the start. A [hint] stands in for
 * both lines.
 */
internal fun ComponentActivity.showQrDialog(
    url: String,
    title: String,
    browserFailed: Boolean,
    @StringRes hint: Int? = null,
): AlertDialog {
    val builder = MaterialAlertDialogBuilder(this)
    val content = DialogQrBinding.inflate(LayoutInflater.from(builder.context))
    content.qrCode.setContent(url)
    content.tvQrUrl.text = shortUrlOf(url)
    content.tvQrHint.setText(hint ?: if (browserFailed) R.string.qr_no_browser else R.string.qr_hint)
    builder
        .setTitle(title)
        .setView(content.root)
        .setNegativeButton(R.string.action_close, null)
    // Wired once the dialog shows: a builder's button always closes the dialog.
    if (!browserFailed) builder.setPositiveButton(R.string.action_open_in_browser, null)
    val dialog = builder.create()
    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.requestFocus()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener { button ->
            openExternalLink(url) { showNoBrowser(dialog, content, button, hint) }
        }
    }
    dialog.dismissWhenDestroyed(this)
    dialog.show()
    return dialog
}

// Close takes the focus before the button that had it goes.
private fun showNoBrowser(
    dialog: AlertDialog,
    content: DialogQrBinding,
    openButton: View,
    @StringRes hint: Int?,
) {
    content.tvQrHint.setText(hint ?: R.string.qr_no_browser)
    dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.requestFocus()
    openButton.isVisible = false
}
