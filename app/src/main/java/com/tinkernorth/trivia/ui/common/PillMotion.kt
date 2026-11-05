// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.View
import com.tinkernorth.trivia.R

// The rows that come and go on a screen (the support reminder) share one entrance and one exit, so they
// move alike when more than one is on screen. With animations removed both happen in one step.
internal fun slidePillIn(pill: View) {
    if (pill.context.animationsDisabled()) {
        pill.alpha = 1f
        pill.translationY = 0f
        return
    }
    pill.alpha = 0f
    pill.translationY = pill.resources.getDimensionPixelSize(R.dimen.spacing_6xl).toFloat()
    pill
        .animate()
        .alpha(1f)
        .translationY(0f)
        .setDuration(pill.resources.getInteger(R.integer.motion_duration_medium).toLong())
        .start()
}

internal fun slidePillOut(
    pill: View,
    onHidden: () -> Unit,
) {
    if (pill.context.animationsDisabled()) {
        onHidden()
        return
    }
    pill
        .animate()
        .alpha(0f)
        .translationY(pill.height.toFloat())
        .setDuration(pill.resources.getInteger(R.integer.motion_duration_medium).toLong())
        .withEndAction { onHidden() }
        .start()
}
