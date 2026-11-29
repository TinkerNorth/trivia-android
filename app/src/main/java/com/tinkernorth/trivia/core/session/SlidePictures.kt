// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.slideshow.SlideKind

/**
 * The background image a slide shows (docs/api.md, Theme): its round's, else the theme's for questions
 * or answers, else the theme's default; null for the gradient alone.
 */
fun backgroundFor(
    theme: SlideTheme,
    round: RoundKey,
    kind: SlideKind,
): String? {
    val backgrounds = theme.backgrounds
    val forKind = if (kind == SlideKind.Question) backgrounds.question else backgrounds.answer
    return backgrounds.rounds[round] ?: forKind ?: backgrounds.default
}

/** The same role identifies a picture during prefetch and when its slide is bound. */
sealed interface PictureSlot {
    data object Background : PictureSlot

    data object Decoration : PictureSlot

    data object Pictogram : PictureSlot

    data object Portrait : PictureSlot

    data class Emoji(
        val kind: SlideKind,
        val count: Int,
    ) : PictureSlot
}

data class SlidePicture(
    val name: String,
    val slot: PictureSlot,
)

/** Only the pictures this slide can display, including the row length that determines an emoji's size. */
fun pictureFilesOf(
    question: Question,
    kind: SlideKind,
    theme: SlideTheme,
    assets: SessionAssets,
): List<SlidePicture> =
    buildList {
        fun imageName(url: String?): String? = assets.files[url]?.takeIf(MediaKind.Image::accepts)

        fun addUrl(
            url: String?,
            slot: PictureSlot,
        ) {
            imageName(url)?.let { add(SlidePicture(it, slot)) }
        }
        addUrl(backgroundFor(theme, question.roundKey, kind), PictureSlot.Background)
        theme.decorations.forEach { addUrl(it, PictureSlot.Decoration) }
        val drawsPictogram = question is Question.MultipleChoice || question is Question.TrueFalse || question is Question.FinishTheLine
        if (kind == SlideKind.Question && drawsPictogram) addUrl(question.common.image, PictureSlot.Pictogram)
        if (question is Question.Emoji && question.images.all { imageName(it) != null }) {
            val slot = PictureSlot.Emoji(kind, question.images.size)
            question.images.forEach { addUrl(it, slot) }
        }
        if (question is Question.MysteryStar) {
            val portrait = assets.portraits[question.id]
            val name = if (kind == SlideKind.Question) portrait?.mask else portrait?.reveal
            name?.let { add(SlidePicture(it, PictureSlot.Portrait)) }
        }
    }
