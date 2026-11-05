// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.DialogInterface
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.DialogQrBinding

/**
 * Opens [url], the page called [title], the way this device can. A TV shows the page's QR code, for a phone
 * held up to the screen, and never hands the page to a browser: most TVs have none, many answer with a
 * stand-in that only says so, and Android TV's app quality guidelines forbid launching one. A phone opens
 * its browser, and shows the QR code only when it has none. [hint], when given, takes the place of the
 * line under the code, for a page with another way in (Google Play's own subscriptions page, from its app).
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
 * to do, with Close, which has the focus, as its only button. [browserFailed]: a phone's browser could not
 * open the page, and the line says there is none. A [hint] stands in for the line.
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
    val dialog =
        builder
            .setTitle(title)
            .setView(content.root)
            .setNegativeButton(R.string.action_close, null)
            .create()
    dialog.setOnShowListener { dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.requestFocus() }
    dialog.dismissWhenDestroyed(this)
    dialog.show()
    return dialog
}
