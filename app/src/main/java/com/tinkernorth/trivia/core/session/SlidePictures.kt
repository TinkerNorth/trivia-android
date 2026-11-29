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

/**
 * The pictures a slide of [question] draws, by their names in the session folder, for decoding ahead:
 * its background and the theme's decorations, the pictogram on the question, the emoji pictures, and
 * the portrait's shape on the question or its reveal on the answer. Pictures that did not arrive are
 * left out.
 */
fun pictureFilesOf(
    question: Question,
    kind: SlideKind,
    theme: SlideTheme,
    assets: SessionAssets,
): List<String> {
    val pictogram = question.common.image.takeIf { kind == SlideKind.Question }
    val emoji = (question as? Question.Emoji)?.images.orEmpty()
    val urls = listOfNotNull(backgroundFor(theme, question.roundKey, kind)) + theme.decorations + listOfNotNull(pictogram) + emoji
    val portrait = (question as? Question.MysteryStar)?.let { assets.portraits[it.id] }
    val portraitFile = if (kind == SlideKind.Question) portrait?.mask else portrait?.reveal
    return (urls.mapNotNull(assets.files::get).filter(MediaKind.Image::accepts) + listOfNotNull(portraitFile)).distinct()
}
