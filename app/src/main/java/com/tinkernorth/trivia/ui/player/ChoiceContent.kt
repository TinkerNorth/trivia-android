// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.Round
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.ui.common.UiText
import java.io.File
import kotlin.math.roundToInt

/** The question slide of [question]: its prompt, its cards and the [pictogram] that arrived, in [colors]. */
fun choiceQuestionOf(
    question: Question.MultipleChoice,
    colors: SlideColors,
    pictogram: File?,
): SlideContent.ChoiceQuestion =
    SlideContent.ChoiceQuestion(
        prompt = promptOf(question),
        options = question.options.mapIndexed { index, text -> optionCardOf(index, text, OptionState.Asked, colors) },
        pictogram = pictogram,
    )

/** The answer slide of [question]: the prompt again, the cards with the correct one marked, and the fun fact. */
fun choiceAnswerOf(
    question: Question.MultipleChoice,
    colors: SlideColors,
): SlideContent.ChoiceAnswer =
    SlideContent.ChoiceAnswer(
        prompt = promptOf(question),
        options =
            question.options.mapIndexed { index, text ->
                optionCardOf(index, text, if (index == question.answer) OptionState.Correct else OptionState.Wrong, colors)
            },
        funFact = question.common.funFact,
    )

/** The letter of the card at [index]: A to D, in the order the pack lists the options. */
fun letterOf(index: Int): String = ('A' + index).toString()

/** [color] with its alpha replaced by [alpha], from 0 (clear) to 1 (opaque). */
fun withAlpha(
    color: Int,
    alpha: Float,
): Int = (color and RGB_MASK) or ((alpha * ALPHA_MAX).roundToInt() shl ALPHA_SHIFT)

private enum class OptionState { Asked, Correct, Wrong }

// A who said it prompt is the quote alone (docs/api.md), so the slide puts it between the language's
// own quote marks; any other prompt is shown as the pack wrote it.
private fun promptOf(question: Question.MultipleChoice): UiText =
    if (question.round == Round.WhoSaidIt) UiText.Res(R.string.slide_quote, listOf(question.prompt)) else UiText.Verbatim(question.prompt)

private fun optionCardOf(
    index: Int,
    text: String,
    state: OptionState,
    colors: SlideColors,
): OptionCard {
    val correct = state == OptionState.Correct
    val fill = if (correct) colors.correct else colors.surface
    val subdued = state == OptionState.Wrong
    val preferredInk =
        when (state) {
            OptionState.Asked -> colors.onSurface
            OptionState.Correct -> colors.onCorrect
            OptionState.Wrong -> colors.muted
        }
    val ink = readableInk(fill, preferredInk)
    val badge = if (subdued) subduedBadge(colors.options[index], fill) else colors.options[index]
    val badgeInk = inkOn(badge, colors)
    return OptionCard(
        letter = letterOf(index),
        text = text,
        badge = badge,
        badgeInk = readableInk(badge, badgeInk),
        // A badge that would all but vanish into its card (yellow on a light theme's white card is
        // 1.5:1) gets a hairline in the card's ink.
        badgeStroke = withAlpha(ink, HAIRLINE_ALPHA).takeUnless { standsOutOn(badge, fill) },
        fill = fill,
        stroke =
            when {
                correct -> null
                subdued -> withAlpha(colors.surfaceStroke, DIMMED_ALPHA)
                else -> colors.surfaceStroke
            },
        ink = ink,
        correct = correct,
    )
}

// Mix just the badge decoration with the card. The letter and the option keep opaque ink.
private fun subduedBadge(
    color: Int,
    surface: Int,
): Int {
    fun channel(shift: Int): Int {
        val front = (color ushr shift) and 255
        val back = (surface ushr shift) and 255
        return (back + (front - back) * DIMMED_ALPHA).roundToInt() shl shift
    }
    return -0x1000000 or channel(16) or channel(8) or channel(0)
}

private const val DIMMED_ALPHA = 0.4f

private const val HAIRLINE_ALPHA = 0.4f

private const val RGB_MASK = 0x00FFFFFF
private const val ALPHA_MAX = 255
private const val ALPHA_SHIFT = 24
