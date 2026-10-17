// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ViewSlideTrueFalseAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideTrueFalseQuestionBinding

/**
 * A true or false question: the statement on a surface card, TRUE and FALSE on cards in the theme's
 * correct and incorrect colours with their own inks, and the pictogram in a medallion ringed in the
 * round's colour when the question has one that arrived.
 */
class TrueFalseQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideTrueFalseQuestionBinding.inflate(inflater, parent, false)
    private val statement = SlideText(binding.statement, display = false)
    private val trueLabel = SlideText(binding.choiceTrueLabel, display = false)
    private val falseLabel = SlideText(binding.choiceFalseLabel, display = false)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.TrueFalseQuestion ?: return
        val colors = style.colors
        binding.statementCard.paintCard(colors.surface, colors.surfaceStroke)
        statement.paint(colors.onSurface, style)
        statement.view.text = content.statement
        binding.choiceTrue.paintCard(colors.correct)
        binding.choiceTrueIcon.paintIcon(colors.onCorrect)
        trueLabel.paint(colors.onCorrect, style)
        binding.choiceFalse.paintCard(colors.incorrect)
        binding.choiceFalseIcon.paintIcon(colors.onIncorrect)
        falseLabel.paint(colors.onIncorrect, style)
        binding.medallion.paintDisc(colors.surface, colors.rounds.getValue(slide.round))
        binding.medallion.isVisible = content.pictogram != null
        style.media.picture(binding.pictogram, content.pictogram, binding.pictogram::setImageBitmap)
    }
}

/**
 * A true or false answer: the statement again in the theme's muted colour, the verdict on a card in
 * the correct or incorrect colour with a YEP or NOPE badge in the accent, and the fun fact on a
 * surface card when there is one.
 */
class TrueFalseAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideTrueFalseAnswerBinding.inflate(inflater, parent, false)
    private val recap = SlideText(binding.recap, display = false)
    private val verdict = SlideText(binding.verdictLabel, display = false)
    private val badge = SlideText(binding.verdictBadge, display = true)
    private val funFactLabel = SlideText(binding.funFactLabel, display = true)
    private val funFact = SlideText(binding.funFact, display = false)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.TrueFalseAnswer ?: return
        val colors = style.colors
        recap.paint(colors.muted, style)
        recap.view.text = content.statement
        val fill = if (content.answer) colors.correct else colors.incorrect
        val ink = if (content.answer) colors.onCorrect else colors.onIncorrect
        binding.verdictCard.paintCard(fill)
        binding.verdictIcon.setImageResource(if (content.answer) R.drawable.ic_check else R.drawable.ic_cross)
        binding.verdictIcon.paintIcon(ink)
        verdict.paint(ink, style)
        verdict.view.setText(if (content.answer) R.string.slide_true else R.string.slide_false)
        binding.verdictBadge.paintPill(colors.accent)
        badge.paint(colors.onAccent, style)
        badge.view.setText(if (content.answer) R.string.slide_verdict_true else R.string.slide_verdict_false)
        binding.funFactCard.isVisible = content.funFact != null
        binding.funFactCard.paintCard(colors.surface, colors.surfaceStroke)
        funFactLabel.paint(colors.muted, style)
        funFact.paint(colors.onSurface, style)
        funFact.view.text = content.funFact
    }
}
