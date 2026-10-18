// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.content.graphemesOf
import com.tinkernorth.trivia.core.content.titleWords
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.slideshow.mixedUpWords
import com.tinkernorth.trivia.ui.common.UiText

/** The question slide of [question]: its title's tiles mixed up, word by word, and the hint when there is one. */
fun titleQuestionOf(question: Question.MixedUpTitle): SlideContent.TitleQuestion =
    SlideContent.TitleQuestion(
        words = tileWordsOf(mixedUpWords(question.id, question.title, question.scrambled)),
        hint = question.hint?.takeIf { it.isNotBlank() }?.let { UiText.Res(R.string.slide_hint, listOf(it)) },
    )

/** The answer slide of [question]: the title's tiles in order, and the fun fact. */
fun titleAnswerOf(question: Question.MixedUpTitle): SlideContent.TitleAnswer =
    SlideContent.TitleAnswer(words = tileWordsOf(titleWords(question.title)), funFact = question.common.funFact)

/**
 * The tiles of [words]: one per character as a reader sees it (an accented letter written with a
 * combining mark is one), letters on tiles of their own, and digits and punctuation fixed in place.
 */
fun tileWordsOf(words: List<String>): List<List<Tile>> =
    words.map { word -> graphemesOf(word).map { Tile(it, letter = Character.isLetter(it.codePointAt(0))) } }
