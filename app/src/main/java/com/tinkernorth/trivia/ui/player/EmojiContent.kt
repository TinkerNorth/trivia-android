// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import java.io.File

/** The question slide of [question]: its emoji row, from the files that arrived ([fileFor]). */
fun emojiQuestionOf(
    question: Question.Emoji,
    fileFor: (String) -> File?,
): SlideContent.EmojiQuestion = SlideContent.EmojiQuestion(emojiRowOf(question, fileFor))

/** The answer slide of [question]: the emoji row again, small, the film's title and the fun fact. */
fun emojiAnswerOf(
    question: Question.Emoji,
    fileFor: (String) -> File?,
): SlideContent.EmojiAnswer = SlideContent.EmojiAnswer(emojiRowOf(question, fileFor), question.answer, question.common.funFact)

/**
 * What [question]'s row shows (docs/api.md, emoji): the pack's pictures, in order, when it sent some
 * and every one of them arrived; otherwise the emoji as text, which an old TV may draw only in part
 * (preparation counts those questions, so the ready card has said so).
 */
fun emojiRowOf(
    question: Question.Emoji,
    fileFor: (String) -> File?,
): EmojiRow {
    val pictures = question.images.map(fileFor)
    val arrived = pictures.filterNotNull()
    return if (pictures.isNotEmpty() && arrived.size == pictures.size) {
        EmojiRow.Pictures(arrived, question.emoji)
    } else {
        EmojiRow.Text(question.emoji)
    }
}
