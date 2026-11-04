// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.view.KeyEvent

/**
 * [text] cut into blocks of at most [linesPerBlock] lines, for a list that lays out only the blocks on
 * screen: the longest notice runs to two megabytes, which one TextView would take seconds to lay out.
 * Line endings become "\n"; nothing else changes, and the blocks joined with "\n" are the text again.
 */
fun textBlocksOf(
    text: String,
    linesPerBlock: Int = LINES_PER_BLOCK,
): List<String> {
    if (text.isEmpty()) return emptyList()
    val lines =
        text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .removeSuffix("\n")
            .split('\n')
    return lines.chunked(linesPerBlock) { it.joinToString("\n") }
}

/**
 * How far a key scrolls a text [viewportPx] tall, or null for a key that does not scroll it: up and down
 * on the D-pad a third of the screen, so the eye keeps its place, and the page and channel keys (and
 * rewind and fast forward, which many remotes have instead) most of a screen.
 */
fun scrollDeltaFor(
    keyCode: Int,
    viewportPx: Int,
): Int? {
    val step = viewportPx / D_PAD_STEPS_PER_SCREEN
    val page = (viewportPx * PAGE_FRACTION).toInt()
    return when (keyCode) {
        KeyEvent.KEYCODE_DPAD_DOWN -> step
        KeyEvent.KEYCODE_DPAD_UP -> -step
        KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> page
        KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_REWIND -> -page
        else -> null
    }
}

/** True for a text the licences screen bundles: a .txt file under the assets' licenses folder. */
fun isLicenseAsset(path: String): Boolean {
    val parts = path.split('/')
    return parts.size > 1 &&
        parts.first() == LICENSES_FOLDER &&
        parts.none { it.isEmpty() || it == "." || it == ".." } &&
        path.endsWith(TEXT_SUFFIX)
}

private const val LINES_PER_BLOCK = 40
private const val D_PAD_STEPS_PER_SCREEN = 3
private const val PAGE_FRACTION = 0.9f
private const val LICENSES_FOLDER = "licenses"
private const val TEXT_SUFFIX = ".txt"
