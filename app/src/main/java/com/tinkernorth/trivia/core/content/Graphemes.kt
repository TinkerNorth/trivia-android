// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import java.text.BreakIterator
import java.util.Locale

/**
 * [text] split into what a reader sees as single characters: an emoji with its skin tone, variation
 * selector or joined partners is one, and so is a flag.
 */
fun graphemesOf(text: String): List<String> {
    val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT)
    boundaries.setText(text)
    val graphemes = mutableListOf<String>()
    var start = boundaries.first()
    var end = boundaries.next()
    while (end != BreakIterator.DONE) {
        graphemes += text.substring(start, end)
        start = end
        end = boundaries.next()
    }
    return graphemes
}
