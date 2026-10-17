// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.graphics.Bitmap
import androidx.core.view.isVisible
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.databinding.ViewSlideBackgroundBinding
import com.tinkernorth.trivia.ui.common.SlideCanvasLayout

/**
 * Draws the slide artboard's background for each PlayerUiState: the letterbox and the background in
 * the theme's colours, the theme's picture behind the slide and its decorations. With no slide on
 * screen the background glows in the accent. A picture that is not decoded yet is drawn when it
 * arrives.
 */
class SlideRenderer(
    private val canvas: SlideCanvasLayout,
    private val background: ViewSlideBackgroundBinding,
    private val media: SlideMedia,
) {
    private val decorations =
        listOf(background.decorationFirst, background.decorationSecond, background.decorationThird, background.decorationFourth)
    private var state: PlayerUiState? = null
    private var picture: Bitmap? = null

    // While render() asks for what the state needs, an answer that is ready at once only stores it, so
    // the artboard is drawn once at the end rather than once per answer.
    private var collecting = false

    fun render(state: PlayerUiState) {
        this.state = state
        val look = state.look
        collecting = true
        media.picture(background.backgroundPaint, state.slide?.background ?: look.idleBackground, ::showPicture)
        decorations.forEachIndexed { index, view ->
            val file = look.decorations.getOrNull(index)
            view.isVisible = file != null
            media.picture(view, file, view::setImageBitmap)
        }
        collecting = false
        draw()
    }

    private fun showPicture(loaded: Bitmap?) {
        picture = loaded
        draw()
    }

    private fun draw() {
        val state = state ?: return
        if (collecting) return
        val theme = state.look.theme
        val colors = theme.colors
        canvas.setBackgroundColor(colors.background)
        val glow = glowOf(state.slide, colors)
        background.backgroundPaint.setLook(BackgroundLook(colors.background, colors.backgroundGradientEnd, glow, theme.glowAlpha, picture))
    }
}

// Questions glow in their round's colour and answers in the correct colour; with no slide, the accent.
private fun glowOf(
    slide: SlideModel?,
    colors: SlideColors,
): Int =
    when (slide?.kind) {
        null -> colors.accent
        SlideKind.Question -> colors.rounds.getValue(slide.round)
        SlideKind.Answer -> colors.correct
    }
