// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.annotation.StyleRes

/**
 * [context] themed with [theme] and with the text size setting left at its default, for the views of
 * the slide artboard. A slide is a fixed composition scaled to the screen as a whole, like a video:
 * its type is sized for its boxes, so a larger system text size would only push the longest texts out
 * of them. The app's own screens and the overlays over the slide follow the setting as usual.
 */
fun artboardContextOf(
    context: Context,
    @StyleRes theme: Int,
): Context =
    ContextThemeWrapper(context, theme).apply {
        // Applied before the wrapper makes its resources: their scaled density, and with it every sp
        // size the slide layouts read, then ignores the setting.
        applyOverrideConfiguration(Configuration().apply { fontScale = DEFAULT_FONT_SCALE })
    }

private const val DEFAULT_FONT_SCALE = 1f
