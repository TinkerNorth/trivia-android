// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import androidx.annotation.ColorRes
import com.tinkernorth.trivia.R

/** How a status line reads: muted while something is under way, then in the colour of how it went. */
enum class StatusTone {
    Pending,
    Success,
    Failure,
}

/**
 * A line on a screen that reports how something went, in place of a banner a remote cannot reach: the
 * answer to Check connection in Settings, or Google Play's answer on the Support screen.
 */
data class StatusLine(
    val text: UiText,
    val tone: StatusTone,
)

/** The colour a status line is set in: muted while under way, the success green, or the red that reads as text. */
@ColorRes
fun statusColorOf(tone: StatusTone): Int =
    when (tone) {
        StatusTone.Pending -> R.color.colorMuted
        StatusTone.Success -> R.color.colorSuccess
        StatusTone.Failure -> R.color.colorErrorText
    }
