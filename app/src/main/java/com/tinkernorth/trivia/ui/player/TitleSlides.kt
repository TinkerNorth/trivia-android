// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ViewSlideTitleAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideTitleQuestionBinding
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * A mixed-up title question: the mixed-up tiles on surface squares ringed in the round's colour, and the
 * hint under them when the question has one.
 */
class TitleQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideTitleQuestionBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val hint = SlideText(binding.hint, display = false)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.TitleQuestion ?: return
        val colors = style.colors
        val round = colors.rounds.getValue(slide.round)
        val look = TileLook(colors.surface, visibleOn(round, colors.surface, colors.muted), colors.onSurface, colors.onBackground)
        binding.tiles.setTiles(content.words, look, boldOf(style.displayFont))
        hint.paint(colors.muted, style)
        hint.view.isVisible = content.hint != null
        hint.view.text = content.hint?.resolve(words)
    }
}

/** A mixed-up title answer: the title in order on tiles of the theme's correct colour, and the fun fact. */
class TitleAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideTitleAnswerBinding.inflate(inflater, parent, false)
    private val funFact = FunFactPart(binding.funFactCard)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.TitleAnswer ?: return
        val colors = style.colors
        // Digits and punctuation stand on the background, so they keep its ink: the correct colour is
        // a fill, too faint as text on a light theme.
        binding.tiles.setTiles(
            content.words,
            TileLook(colors.correct, null, colors.onCorrect, colors.onBackground),
            boldOf(style.displayFont),
        )
        funFact.bind(content.funFact, style)
    }
}

// Tiles are set in the bold of the theme's display face; null keeps the app's own.
private fun boldOf(typeface: Typeface?): Typeface? = typeface?.let { Typeface.create(it, Typeface.BOLD) }
