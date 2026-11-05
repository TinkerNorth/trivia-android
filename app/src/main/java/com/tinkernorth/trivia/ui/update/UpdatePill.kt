// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.update

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ViewUpdatePillBinding
import com.tinkernorth.trivia.ui.common.isTelevision
import com.tinkernorth.trivia.ui.common.openLink
import com.tinkernorth.trivia.ui.common.slidePillIn
import com.tinkernorth.trivia.ui.common.slidePillOut

/**
 * The update notice row (view_update_pill.xml) on the main menu, Dish's update pill made for a remote: it
 * shows while a newer release is on offer ([render] with updatePillCopy's answer) and goes when the status
 * says otherwise, so a skip or an update hides it without a second source of truth. Download calls
 * [onDownload] with the release's page; Skip this version calls [onSkip], and a required update does not
 * offer it. The screen moves the focus off the row before it goes.
 */
class UpdatePill(
    private val binding: ViewUpdatePillBinding,
    onDownload: (String) -> Unit,
    onSkip: () -> Unit,
) {
    private var shown = false
    private var downloadUrl = ""

    init {
        binding.btnUpdatePillDownload.setOnClickListener { onDownload(downloadUrl) }
        binding.btnUpdatePillDismiss.setOnClickListener { onSkip() }
    }

    fun render(copy: UpdatePillCopy?) {
        if (copy == null) {
            hide()
            return
        }
        val context = binding.root.context
        binding.updatePillHeadline.text = lineText(context, copy.headline)
        binding.updatePillAsk.text = lineText(context, copy.ask)
        binding.btnUpdatePillDismiss.isVisible = copy.dismissible
        downloadUrl = copy.downloadUrl
        show()
    }

    private fun show() {
        if (shown) return
        shown = true
        binding.root.isVisible = true
        slidePillIn(binding.root)
    }

    private fun hide() {
        if (!shown) return
        shown = false
        slidePillOut(binding.root) { if (!shown) binding.root.isVisible = false }
    }
}

private fun lineText(
    context: Context,
    line: PillLine,
): String =
    when (line) {
        is PillLine.Bare -> context.getString(line.res)
        is PillLine.WithVersion -> context.getString(line.res, line.version)
    }

/**
 * Opens the release on offer: on a TV, the QR code of the newest release's page, an address that is short and
 * never changes; on a phone, the release's own page ([downloadUrl]) in the browser.
 */
fun ComponentActivity.openUpdate(downloadUrl: String) {
    val url = if (isTelevision()) getString(R.string.url_latest_release) else downloadUrl
    openLink(url, getString(R.string.settings_update_download_title))
}
