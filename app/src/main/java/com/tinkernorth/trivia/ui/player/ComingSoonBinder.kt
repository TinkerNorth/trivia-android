// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.tinkernorth.trivia.databinding.ViewSlideComingSoonBinding

/** A kind of question this version does not draw yet: "This round is coming soon" on a surface card. */
class ComingSoonBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideComingSoonBinding.inflate(inflater, parent, false)
    private val notice = SlideText(binding.comingSoon, display = false)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        binding.comingSoon.paintCard(style.colors.surface, style.colors.surfaceStroke)
        notice.paint(style.colors.onSurface, style)
    }
}
