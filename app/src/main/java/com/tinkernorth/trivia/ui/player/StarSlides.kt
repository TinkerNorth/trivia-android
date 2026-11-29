// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.tinkernorth.trivia.core.session.PictureSlot
import com.tinkernorth.trivia.databinding.ViewSlideClueBinding
import com.tinkernorth.trivia.databinding.ViewSlideStarAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideStarQuestionBinding
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * A mystery star question: "Who's that movie star?" in the accent, the line that says how many clues
 * follow, the numbered clue cards, and the medallion with the star's silhouette, ringed in the round's
 * colour (or the muted one where it would vanish into the background).
 */
class StarQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideStarQuestionBinding.inflate(inflater, parent, false)
    private val words = ContextStringLookup(binding.root.context)
    private val title = SlideText(binding.title, display = false)
    private val lead = SlideText(binding.lead, display = false)
    private val clues = with(binding) { listOf(clueFirst, clueSecond, clueThird).map(::CluePart) }

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.StarQuestion ?: return
        val colors = style.colors
        val round = colors.rounds.getValue(slide.round)
        title.paint(colors.accent, style)
        lead.paint(colors.muted, style)
        lead.view.text = content.lead.resolve(words)
        clues.forEachIndexed { index, part -> part.bind(content.clues.getOrNull(index), round, style) }
        showMedallion(binding.medallion, content.picture, visibleOn(round, colors.background, colors.muted), style)
    }
}

/**
 * A mystery star answer: "IT'S…", the star's name in the accent, the reveal line, the fun fact card,
 * and the medallion with the star, ringed in the correct colour (or the muted one where it would vanish
 * into the background), over the portrait's credit in small print.
 */
class StarAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideStarAnswerBinding.inflate(inflater, parent, false)
    private val label = SlideText(binding.label, display = true)
    private val name = SlideText(binding.name, display = false)
    private val reveal = SlideText(binding.reveal, display = false)
    private val credit = SlideText(binding.credit, display = false)
    private val funFact = FunFactPart(binding.funFactCard)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.StarAnswer ?: return
        val colors = style.colors
        label.paint(colors.muted, style)
        name.paint(colors.accent, style)
        name.view.text = content.name
        reveal.paint(colors.onBackground, style)
        reveal.view.isVisible = content.reveal != null
        reveal.view.text = content.reveal
        funFact.bind(content.funFact, style)
        // Kept in place when there is none, so the medallion stands where it stood on the question.
        credit.paint(colors.muted, style)
        credit.view.visibility = if (content.credit != null) View.VISIBLE else View.INVISIBLE
        credit.view.text = content.credit
        showMedallion(binding.medallion, content.picture, visibleOn(colors.correct, colors.background, colors.muted), style)
    }
}

/** One clue card (view_slide_clue): its number on a badge in the round's colour; gone past the last clue. */
private class CluePart(
    private val binding: ViewSlideClueBinding,
) {
    private val number = SlideText(binding.number, display = true)
    private val text = SlideText(binding.clue, display = false)

    fun bind(
        clue: Clue?,
        round: Int,
        style: SlideStyle,
    ) {
        binding.root.isVisible = clue != null
        if (clue == null) return
        val colors = style.colors
        binding.root.paintCard(colors.surface, colors.surfaceStroke)
        // A badge that would all but vanish into the card gets a hairline in the card's ink.
        binding.number.paintBadge(round, withAlpha(colors.onSurface, HAIRLINE_ALPHA).takeUnless { standsOutOn(round, colors.surface) })
        number.paint(inkOn(round, colors), style)
        number.view.text = clue.number
        text.paint(colors.onSurface, style)
        text.view.text = clue.text
    }
}

// The medallion in the slide theme's backdrop and silhouette colours, with its picture when it has one.
private fun showMedallion(
    medallion: MedallionView,
    picture: StarPicture,
    ring: Int,
    style: SlideStyle,
) {
    val colors = style.colors
    medallion.show(picture, MedallionLook(ring, colors.silhouetteBackdrop, colors.silhouette, boldOf(style.displayFont)))
    style.media.picture(medallion, picture.file, PictureSlot.Portrait, medallion::setPicture)
}

private const val HAIRLINE_ALPHA = 0.4f
