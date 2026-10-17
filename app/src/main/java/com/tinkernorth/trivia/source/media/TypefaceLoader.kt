// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.graphics.Typeface
import android.util.Log
import android.util.LruCache
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The fonts a slide theme brings, read from a session's folder once and kept: a theme has at most two,
 * and a slide is drawn with them dozens of times. Preparation checked each file's header, but a font
 * can still fail to load, and then the slides keep the app's own fonts.
 */
@Singleton
class TypefaceLoader
    @Inject
    constructor() {
        private val cache = LruCache<String, Typeface>(MAX_FONTS)

        /** The font in [file], or null when it does not load. BLOCKS: call it on the IO dispatcher. */
        fun load(file: File): Typeface? {
            peek(file)?.let { return it }
            val typeface = runCatching { Typeface.createFromFile(file) }.getOrNull()
            if (typeface == null) Log.w(TAG, "font ${file.name} did not load") else cache.put(file.path, typeface)
            return typeface
        }

        /** The font in [file] if it is loaded already, without touching the disk: safe on the main thread. */
        fun peek(file: File): Typeface? = cache.get(file.path)
    }

// Two themes' worth: the session's own and the one it replaces while a new pack is prepared.
private const val MAX_FONTS = 4

private const val TAG = "TypefaceLoader"
