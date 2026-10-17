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
