// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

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

/** True for a text the licences screen bundles: a .txt file under the assets' licenses folder. */
fun isLicenseAsset(path: String): Boolean {
    val parts = path.split('/')
    return parts.size > 1 &&
        parts.first() == LICENSES_FOLDER &&
        parts.none { it.isEmpty() || it == "." || it == ".." } &&
        path.endsWith(TEXT_SUFFIX)
}

private const val LINES_PER_BLOCK = 40
private const val LICENSES_FOLDER = "licenses"
private const val TEXT_SUFFIX = ".txt"
