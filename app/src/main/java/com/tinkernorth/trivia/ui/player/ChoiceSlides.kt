// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ViewSlideChoiceAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideChoiceQuestionBinding
import com.tinkernorth.trivia.databinding.ViewSlideOptionBinding
import com.tinkernorth.trivia.databinding.ViewSlideOptionCompactBinding
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * A multiple choice question: the prompt beside the pictogram's medallion, ringed in the round's colour,
 * over the grid of lettered cards. Without a pictogram the prompt takes the width.
 */
class ChoiceQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideChoiceQuestionBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val prompt = SlideText(binding.prompt, display = false)
    private val medallion = MedallionPart(binding.medallion)
    private val cards = with(binding) { listOf(optionA, optionB, optionC, optionD).map(::optionPartOf) }

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.ChoiceQuestion ?: return
        prompt.paint(style.colors.onBackground, style)
        prompt.view.text = content.prompt.resolve(words)
        medallion.bind(content.pictogram, style.colors.rounds.getValue(slide.round), style)
        cards.forEachIndexed { index, card -> card.bind(content.options.getOrNull(index), style) }
    }
}

/**
 * A multiple choice answer: the prompt again, quieter; the same grid of cards, smaller, with the correct
 * card in the theme's correct colour and a check, the others faded; and the fun fact.
 */
class ChoiceAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideChoiceAnswerBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val recap = SlideText(binding.recap, display = false)
    private val cards = with(binding) { listOf(optionA, optionB, optionC, optionD).map(::optionPartOf) }
    private val funFact = FunFactPart(binding.funFactCard)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.ChoiceAnswer ?: return
        recap.paint(style.colors.muted, style)
        recap.view.text = content.prompt.resolve(words)
        cards.forEachIndexed { index, card -> card.bind(content.options.getOrNull(index), style) }
        funFact.bind(content.funFact, style)
    }
}

/** One answer card (view_slide_option or its compact twin): gone when the question has fewer options. */
class OptionPart(
    private val card: View,
    badge: TextView,
    option: TextView,
    private val check: ImageView,
) {
    private val badge = SlideText(badge, display = true)
    private val option = SlideText(option, display = false)

    fun bind(
        model: OptionCard?,
        style: SlideStyle,
    ) {
        card.isVisible = model != null
        if (model == null) return
        card.paintCard(model.fill, model.stroke)
        card.alpha = model.alpha
        badge.view.paintBadge(model.badge, model.badgeStroke)
        badge.paint(model.badgeInk, style)
        badge.view.text = model.letter
        option.paint(model.ink, style)
        option.view.text = model.text
        option.view.contentDescription = if (model.correct) card.context.getString(R.string.slide_correct_option, model.text) else null
        // The check badge inverts the card: a disc in the card's ink with the check in its fill.
        check.isVisible = model.correct
        check.paintBadge(model.ink)
        check.paintIcon(model.fill)
    }
}

private fun optionPartOf(card: ViewSlideOptionBinding): OptionPart = OptionPart(card.root, card.badge, card.option, card.check)

private fun optionPartOf(card: ViewSlideOptionCompactBinding): OptionPart = OptionPart(card.root, card.badge, card.option, card.check)
