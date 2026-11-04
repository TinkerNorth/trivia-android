// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.google.android.material.chip.ChipGroup

/**
 * A row of choice chips, one of them chosen, that the D-pad enters on the chosen chip. A focus search from
 * outside the row sees only that chip, so moving down a screen of rows lands on each row's current choice,
 * the way a viewer reads the screen, rather than on whichever chip happens to sit under the focus. Once
 * the focus is inside, every chip takes part, so left and right walk the choices.
 *
 * Only the D-pad's focus search is narrowed: a screen reader walks every chip, and touch picks any chip.
 */
class ChoiceChipGroup
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
    ) : ChipGroup(context, attrs) {
        override fun addFocusables(
            views: ArrayList<View>,
            direction: Int,
            focusableMode: Int,
        ) {
            val chosen: View? = findViewById(checkedChipId)
            if (hasFocus() || chosen == null || !chosen.isShown) {
                super.addFocusables(views, direction, focusableMode)
            } else {
                chosen.addFocusables(views, direction, focusableMode)
            }
        }
    }
