// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.tinkernorth.trivia.core.session.PictureSlot
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.databinding.ViewSlideEmojiAnswerBinding
import com.tinkernorth.trivia.databinding.ViewSlideEmojiQuestionBinding

/** An emoji question: the emoji row in a box ringed in the round's colour, or the muted one where it would vanish. */
class EmojiQuestionBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideEmojiQuestionBinding.inflate(inflater, parent, false)
    private val text = SlideText(binding.emojiText, display = false)
    private val pictures = EmojiPictures()

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.EmojiQuestion ?: return
        val colors = style.colors
        val round = colors.rounds.getValue(slide.round)
        binding.emojiRow.paintCard(colors.surface, visibleOn(round, colors.surface, colors.muted))
        text.paint(colors.onSurface, style)
        pictures.show(content.row, binding.emojiRow, style.media, slide.kind)
    }
}

/** An emoji answer: the emoji row again, small; the film's title on a card in the correct colour; the fun fact. */
class EmojiAnswerBinder(
    inflater: LayoutInflater,
    parent: ViewGroup,
) : SlideBinder {
    private val binding = ViewSlideEmojiAnswerBinding.inflate(inflater, parent, false)
    private val text = SlideText(binding.emojiText, display = false)
    private val title = SlideText(binding.title, display = false)
    private val pictures = EmojiPictures()
    private val funFact = FunFactPart(binding.funFactCard)

    override val root: View get() = binding.root

    override fun bind(
        slide: SlideModel,
        style: SlideStyle,
    ) {
        val content = slide.content as? SlideContent.EmojiAnswer ?: return
        val colors = style.colors
        text.paint(colors.onBackground, style)
        pictures.show(content.row, binding.emojiRow, style.media, slide.kind)
        binding.title.paintCard(colors.correct)
        title.paint(colors.onCorrect, style)
        title.view.text = content.title
        funFact.bind(content.funFact, style)
    }
}

/**
 * Hands an emoji row its pictures. Each place in the row asks SlideMedia for its file under a key of its
 * own; places the row does not use, and every place while the row shows text, let go of their file, so
 * a picture asked for again later is delivered again rather than taken as already shown.
 */
private class EmojiPictures {
    private val places = List(MAX_PICTURES) { Any() }

    fun show(
        row: EmojiRow,
        view: EmojiRowView,
        media: SlideMedia,
        kind: SlideKind,
    ) {
        val files = (row as? EmojiRow.Pictures)?.files.orEmpty()
        when (row) {
            is EmojiRow.Text -> view.showText(row.text)
            is EmojiRow.Pictures -> view.showPictures(files.size, row.emoji)
        }
        val slot = PictureSlot.Emoji(kind, files.size)
        places.forEachIndexed { index, place ->
            media.picture(place, files.getOrNull(index), slot) { picture -> view.showPicture(index, picture) }
        }
    }

    private companion object {
        // The most pictures an emoji question may have (docs/api.md).
        const val MAX_PICTURES = 8
    }
}
