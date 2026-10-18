// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.ui.common.UiText
import java.io.File
import kotlin.math.abs

/** The question slide of [question]: the line with its blank, who says it, and the [pictogram] that arrived. */
fun lineQuestionOf(
    question: Question.FinishTheLine,
    pictogram: File?,
): SlideContent.LineQuestion =
    SlideContent.LineQuestion(
        line = question.line,
        blank = blankOf(question.line),
        attribution = attributionOf(question.speaker, question.common.movie),
        pictogram = pictogram,
    )

/** The answer slide of [question]: the full line with the missing words marked, who says it, and the fun fact. */
fun lineAnswerOf(question: Question.FinishTheLine): SlideContent.LineAnswer =
    SlideContent.LineAnswer(
        line = question.fullLine,
        answer = answerRangeOf(question.line, question.fullLine, question.answer),
        attribution = attributionOf(question.speaker, question.common.movie),
        funFact = question.common.funFact,
    )

/** Where [line]'s blank is: its four underscores in a row, or null for a line without one. */
fun blankOf(line: String): IntRange? {
    val start = line.indexOf(BLANK)
    return if (start < 0) null else start until start + BLANK.length
}

/**
 * Where the missing words sit in [fullLine]. When the full line keeps the rest of [line] around the
 * blank, they are the [answer] within what fills the blank, or all of that filling when the pack words
 * it otherwise ("snowmen" for "snowman"); when the full line is reworded, they are the answer where it
 * appears nearest the blank's place, as a share of the line. It is the blank's place that counts, not the
 * first match: in "Just keep swimming, just keep ____." the answer is the second "swimming". Null when
 * nothing can be marked.
 */
fun answerRangeOf(
    line: String,
    fullLine: String,
    answer: String,
): IntRange? {
    val blank = blankOf(line) ?: return nearestOccurrence(fullLine, answer, around = 0)
    val before = line.substring(0, blank.first)
    val after = line.substring(blank.last + 1)
    val keepsTheRest =
        fullLine.length > before.length + after.length &&
            fullLine.startsWith(before, ignoreCase = true) &&
            fullLine.endsWith(after, ignoreCase = true)
    // A reworded line keeps no positions, so the blank's place is taken as the same share of its length.
    if (!keepsTheRest) return nearestOccurrence(fullLine, answer, around = blank.first * fullLine.length / line.length)
    val fillStart = before.length
    val fillEnd = fullLine.length - after.length
    val inFill = nearestOccurrence(fullLine.substring(fillStart, fillEnd), answer, around = 0)
    return inFill?.let { (fillStart + it.first)..(fillStart + it.last) } ?: trimmedRange(fullLine, fillStart, fillEnd)
}

/**
 * Who says the line, in which film: "Anna, Frozen", or whichever of the two the pack gives; once when
 * they are the same name ("Shrek"). Null when the pack gives neither.
 */
fun attributionOf(
    speaker: String?,
    movie: String?,
): UiText? {
    val who = speaker?.takeIf { it.isNotBlank() }
    val film = movie?.takeIf { it.isNotBlank() }
    return when {
        who == null -> film?.let(UiText::Verbatim)
        film == null || film.equals(who, ignoreCase = true) -> UiText.Verbatim(who)
        else -> UiText.Res(R.string.slide_attribution, listOf(who, film))
    }
}

// The start of every case-blind occurrence of [answer] in [text], and the one nearest [around] wins.
private fun nearestOccurrence(
    text: String,
    answer: String,
    around: Int,
): IntRange? {
    if (answer.isEmpty()) return null
    val starts =
        generateSequence(text.indexOf(answer, ignoreCase = true).takeIf { it >= 0 }) { previous ->
            text.indexOf(answer, previous + 1, ignoreCase = true).takeIf { it >= 0 }
        }
    val start = starts.minByOrNull { abs(it - around) } ?: return null
    return start until start + answer.length
}

// [start] until [end] of [text], without the spaces at either end; null when nothing else is left.
private fun trimmedRange(
    text: String,
    start: Int,
    end: Int,
): IntRange? {
    var first = start
    var last = end - 1
    while (first <= last && text[first].isWhitespace()) first++
    while (last >= first && text[last].isWhitespace()) last--
    return if (first > last) null else first..last
}

// The blank a finish the line question holds (docs/api.md): four underscores in a row.
private const val BLANK = "____"
