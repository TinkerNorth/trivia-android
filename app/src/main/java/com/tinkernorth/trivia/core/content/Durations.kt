// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.SlideSeconds

/** How long each slide shows when a pack does not say. */
const val DEFAULT_SLIDE_SECONDS = 30

/** The shortest and longest slide a pack, a question or the host may ask for. */
const val MIN_SLIDE_SECONDS = 5
const val MAX_SLIDE_SECONDS = 300

/** A pack's durations when it sets none. */
val DEFAULT_PACK_SECONDS = SlideSeconds(question = DEFAULT_SLIDE_SECONDS, answer = DEFAULT_SLIDE_SECONDS)

/** Whether a pack or a question may ask for [seconds]: a whole number from 5 to 300; any other is ignored. */
fun isValidSlideSeconds(seconds: Int): Boolean = seconds in MIN_SLIDE_SECONDS..MAX_SLIDE_SECONDS

/**
 * How long a question's two slides show. The host's "Seconds per slide" setting ([overrideSeconds],
 * clamped into 5..300) sets both when chosen; otherwise each slide takes the question's own seconds,
 * else the pack's ([pack] already holds 30 where the pack set none).
 */
fun slideSecondsFor(
    pack: SlideSeconds,
    question: QuestionCommon,
    overrideSeconds: Int?,
): SlideSeconds {
    val override = overrideSeconds?.coerceIn(MIN_SLIDE_SECONDS, MAX_SLIDE_SECONDS)
    return SlideSeconds(
        question = override ?: question.questionSeconds ?: pack.question,
        answer = override ?: question.answerSeconds ?: pack.answer,
    )
}
