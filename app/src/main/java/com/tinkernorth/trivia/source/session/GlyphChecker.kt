// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.graphics.Paint
import androidx.core.graphics.PaintCompat
import com.tinkernorth.trivia.core.content.graphemesOf
import javax.inject.Inject
import javax.inject.Singleton

/** Whether this device's fonts can draw a piece of text: older TVs lack recent emoji. */
fun interface GlyphChecker {
    fun canDraw(text: String): Boolean
}

/** Asks the platform's text paint about each grapheme, so an emoji with its modifiers and joiners counts as one. */
@Singleton
class PaintGlyphChecker
    @Inject
    constructor() : GlyphChecker {
        // A Paint is not safe to share between threads, and preparations may overlap for a moment.
        private val paint = Paint()

        override fun canDraw(text: String): Boolean = synchronized(paint) { graphemesOf(text).all { PaintCompat.hasGlyph(paint, it) } }
    }
