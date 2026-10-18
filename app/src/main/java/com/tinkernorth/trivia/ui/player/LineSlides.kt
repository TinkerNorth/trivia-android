// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ViewSlideLineAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideLineQuestionBinding
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * A finish the line question: the line on a quote card ringed in the round's colour (the theme's muted
 * colour where the round's would vanish into the card), its blank drawn as a gap in the accent, who
 * says it under the card, and the pictogram's medallion when it arrived.
 */
class LineQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideLineQuestionBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val line = SlideText(binding.line, display = false)
    private val attribution = SlideText(binding.attribution, display = false)
    private val medallion = MedallionPart(binding.medallion)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.LineQuestion ?: return
        val colors = style.colors
        val round = colors.rounds.getValue(slide.round)
        // The card's outline and quote marks wear the round's colour unless it would vanish into the card.
        val marks = visibleOn(round, colors.surface, colors.muted)
        binding.quoteCard.paintCard(colors.surface, marks)
        binding.quoteOpen.paintIcon(marks)
        binding.quoteClose.paintIcon(marks)
        line.paint(colors.onSurface, style)
        line.view.text = SpannableString(content.line).apply { content.blank?.let { span(BlankSpan(colors.accent), it) } }
        attribution.paint(colors.muted, style)
        attribution.view.isVisible = content.attribution != null
        attribution.view.text = content.attribution?.resolve(words)
        medallion.bind(content.pictogram, round, style)
    }
}

/**
 * A finish the line answer: the full line on a card in the theme's correct colour, the missing words
 * picked out in the card's colours turned round, who says it, and the fun fact.
 */
class LineAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideLineAnswerBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val line = SlideText(binding.line, display = false)
    private val attribution = SlideText(binding.attribution, display = false)
    private val funFact = FunFactPart(binding.funFactCard)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.LineAnswer ?: return
        val colors = style.colors
        binding.line.paintCard(colors.correct)
        line.paint(colors.onCorrect, style)
        line.view.text =
            SpannableString(content.line).apply {
                content.answer?.let {
                    span(BackgroundColorSpan(colors.onCorrect), it)
                    span(ForegroundColorSpan(colors.correct), it)
                }
            }
        attribution.paint(colors.muted, style)
        attribution.view.isVisible = content.attribution != null
        attribution.view.text = content.attribution?.resolve(words)
        funFact.bind(content.funFact, style)
    }
}

private fun SpannableString.span(
    what: Any,
    range: IntRange,
) = setSpan(what, range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
