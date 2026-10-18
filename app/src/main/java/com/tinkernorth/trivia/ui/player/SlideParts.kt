// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ViewSlideFunFactBinding
import com.tinkernorth.trivia.databinding.ViewSlideMedallionBinding
import java.io.File

/** A question's pictogram in its medallion (view_slide_medallion), ringed in [ring]; gone without a picture. */
class MedallionPart(
    private val binding: ViewSlideMedallionBinding,
) {
    fun bind(
        pictogram: File?,
        ring: Int,
        style: SlideStyle,
    ) {
        binding.root.paintDisc(style.colors.surface, ring)
        binding.root.isVisible = pictogram != null
        style.media.picture(binding.pictogram, pictogram, binding.pictogram::setImageBitmap)
    }
}

/** The fun fact card under an answer (view_slide_fun_fact); gone when the question has none. */
class FunFactPart(
    private val binding: ViewSlideFunFactBinding,
) {
    private val label = SlideText(binding.funFactLabel, display = true)
    private val text = SlideText(binding.funFact, display = false)

    fun bind(
        funFact: String?,
        style: SlideStyle,
    ) {
        val colors = style.colors
        binding.root.isVisible = funFact != null
        binding.root.paintCard(colors.surface, colors.surfaceStroke)
        label.paint(colors.muted, style)
        text.paint(colors.onSurface, style)
        text.view.text = funFact
    }
}
