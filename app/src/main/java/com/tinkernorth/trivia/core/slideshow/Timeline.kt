// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.content.MAX_SLIDE_SECONDS
import com.tinkernorth.trivia.core.content.MIN_SLIDE_SECONDS
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.SlideSeconds

/** Which half of a question a slide shows. */
enum class SlideKind {
    Question,
    Answer,
}

/** One slide of the show: the question it belongs to (its index in the pack), which half, and how long it shows. */
data class Slide(
    val questionIndex: Int,
    val kind: SlideKind,
    val durationMs: Long,
)

/**
 * What sets a question's two slide durations before the host's setting: the pack's seconds (30 each
 * where the pack set none) and the question's own, null where it set none.
 */
data class QuestionDurations(
    val pack: SlideSeconds,
    val questionSeconds: Int? = null,
    val answerSeconds: Int? = null,
)

/** The durations each of [pack]'s questions asks for, in the pack's order. */
fun questionDurationsOf(pack: Pack): List<QuestionDurations> =
    pack.questions.map { question ->
        QuestionDurations(pack.seconds, question.common.questionSeconds, question.common.answerSeconds)
    }

/**
 * How long a question's two slides show. The host's "Seconds per slide" setting ([overrideSeconds],
 * clamped into 5..300) sets both when chosen; otherwise each slide takes the question's own seconds,
 * else the pack's.
 */
fun slideSecondsFor(
    question: QuestionDurations,
    overrideSeconds: Int?,
): SlideSeconds {
    val override = overrideSeconds?.coerceIn(MIN_SLIDE_SECONDS, MAX_SLIDE_SECONDS)
    return SlideSeconds(
        question = override ?: question.questionSeconds ?: question.pack.question,
        answer = override ?: question.answerSeconds ?: question.pack.answer,
    )
}

/** The whole show in order: each question's question slide, then its answer slide. */
fun timelineFor(
    questions: List<QuestionDurations>,
    overrideSeconds: Int?,
): List<Slide> =
    questions.flatMapIndexed { questionIndex, question ->
        val seconds = slideSecondsFor(question, overrideSeconds)
        listOf(
            Slide(questionIndex, SlideKind.Question, seconds.question * MS_PER_SECOND),
            Slide(questionIndex, SlideKind.Answer, seconds.answer * MS_PER_SECOND),
        )
    }

/** The question, by its index in the show, that the slide at [slideIndex] belongs to. */
fun questionIndexOfSlide(slideIndex: Int): Int = slideIndex / SLIDES_PER_QUESTION

/** Which half of its question the slide at [slideIndex] shows. */
fun slideKindOf(slideIndex: Int): SlideKind = if (slideIndex % SLIDES_PER_QUESTION == 0) SlideKind.Question else SlideKind.Answer

/** How long the whole show runs. */
fun List<Slide>.totalMs(): Long = sumOf(Slide::durationMs)

/** How long the slides after [index] run together (all of them for an index before the first). */
fun List<Slide>.remainingAfter(index: Int): Long = drop((index + 1).coerceAtLeast(0)).sumOf(Slide::durationMs)

/** How many questions the show holds. */
fun List<Slide>.questionCount(): Int = if (this is MovieSlides) size / SLIDES_PER_QUESTION else count { it.kind == SlideKind.Question }

internal const val MS_PER_SECOND = 1_000L

// timelineFor gives every question its question slide and then its answer slide.
internal const val SLIDES_PER_QUESTION = 2
