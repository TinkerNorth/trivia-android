// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.app.Activity
import android.content.Intent
import androidx.core.net.toUri

// The one place a browser intent is built. A device without a browser (a TV box, a locked-down
// profile) throws on startActivity, and ExternalLinkGuardTest pins every ACTION_VIEW to this
// helper, so that failure always reaches the caller's onFailure instead of crashing the screen.
fun Activity.openExternalLink(
    url: String,
    onFailure: () -> Unit,
) {
    val intent =
        Intent(Intent.ACTION_VIEW, url.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .onFailure { onFailure() }
}

/**
 * [url] the short way people read a web address out and type it: without its scheme and without a
 * closing slash ("trivia.tinkernorth.com/privacy").
 */
fun shortUrlOf(url: String): String {
    val scheme = SCHEME.find(url)?.value.orEmpty()
    return url.removePrefix(scheme).removeSuffix("/")
}

private val SCHEME = Regex("^[Hh][Tt][Tt][Pp][Ss]?://")
