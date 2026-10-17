// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.EmojiDto
import com.tinkernorth.trivia.core.model.FinishTheLineDto
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.MixedUpTitleDto
import com.tinkernorth.trivia.core.model.MultipleChoiceDto
import com.tinkernorth.trivia.core.model.MysteryStarDto
import com.tinkernorth.trivia.core.model.PortraitDto
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.QuestionDto
import com.tinkernorth.trivia.core.model.Round
import com.tinkernorth.trivia.core.model.TrueFalseDto
import com.tinkernorth.trivia.core.net.MAX_EMOJI_IMAGES
import com.tinkernorth.trivia.core.net.MAX_FULL_LINE_LENGTH
import com.tinkernorth.trivia.core.net.MAX_FUN_FACT_LENGTH
import com.tinkernorth.trivia.core.net.MAX_HINT_LENGTH
import com.tinkernorth.trivia.core.net.MAX_MOVIE_LENGTH
import com.tinkernorth.trivia.core.net.MAX_PORTRAIT_CREDIT_LENGTH
import com.tinkernorth.trivia.core.net.MAX_REVEAL_LENGTH
import com.tinkernorth.trivia.core.net.MAX_SPEAKER_LENGTH
import com.tinkernorth.trivia.core.net.MIN_EMOJI_IMAGES
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal

/** A kept question with its optional fields read (docs/api.md, "Optional fields"), repairs noted under [at]. */
internal fun buildQuestion(
    dto: QuestionDto,
    fields: FieldReader,
    at: String,
): Question {
    val common =
        QuestionCommon(
            id = dto.id,
            funFact = fields.text(dto.funFact, MAX_FUN_FACT_LENGTH, "$at/funFact"),
            movie = fields.text(dto.movie, MAX_MOVIE_LENGTH, "$at/movie"),
            image = fields.url(dto.image, "$at/image"),
            questionSeconds = fields.seconds(dto.questionSeconds, "$at/questionSeconds"),
            answerSeconds = fields.seconds(dto.answerSeconds, "$at/answerSeconds"),
        )
    return when (dto) {
        is MultipleChoiceDto ->
            Question.MultipleChoice(
                common,
                roundOf(dto.round, fields, "$at/round"),
                dto.prompt,
                dto.options,
                dto.answer,
            )
        is TrueFalseDto -> Question.TrueFalse(common, dto.statement, dto.answer)
        is FinishTheLineDto ->
            Question.FinishTheLine(
                common = common,
                line = dto.line,
                answer = dto.answer,
                fullLine = fields.text(dto.fullLine, MAX_FULL_LINE_LENGTH, "$at/fullLine") ?: dto.line.replace(BLANK, dto.answer),
                speaker = fields.text(dto.speaker, MAX_SPEAKER_LENGTH, "$at/speaker"),
            )
        is MixedUpTitleDto ->
            Question.MixedUpTitle(
                common = common,
                title = dto.title,
                hint = fields.text(dto.hint, MAX_HINT_LENGTH, "$at/hint"),
                scrambled = scrambledOf(dto, fields, "$at/scrambled"),
            )
        is EmojiDto -> Question.Emoji(common, dto.emoji, emojiImagesOf(dto.images, fields, "$at/images"), dto.answer)
        is MysteryStarDto ->
            Question.MysteryStar(
                common = common,
                name = dto.name,
                clues = dto.clues,
                reveal = fields.text(dto.reveal, MAX_REVEAL_LENGTH, "$at/reveal"),
                portrait = dto.portrait?.let { portraitOf(it, fields, "$at/portrait") } ?: PortraitSources(),
            )
    }
}

// An unknown round plays as standard, so a newer pack still plays in an older app.
private fun roundOf(
    round: String?,
    fields: FieldReader,
    at: String,
): Round {
    val known = Round.entries.firstOrNull { it.wireName == round }
    if (round != null && known == null) fields.noteDefaulted(at)
    return known ?: Round.Standard
}

// The pack's own tiles count only as a fair mix of the title; otherwise the app mixes the letters.
private fun scrambledOf(
    dto: MixedUpTitleDto,
    fields: FieldReader,
    at: String,
): String? {
    val scrambled = dto.scrambled ?: return null
    val isFair = isValidScramble(dto.title, scrambled)
    if (!isFair) fields.noteDefaulted(at)
    return scrambled.takeIf { isFair }
}

// The pictures replace the emoji text only all together, so one unusable item drops the list.
private fun emojiImagesOf(
    images: List<JsonElement>?,
    fields: FieldReader,
    at: String,
): List<String> {
    if (images == null) return emptyList()
    val urls = if (images.size in MIN_EMOJI_IMAGES..MAX_EMOJI_IMAGES) images.map(fields::resolvedOrNull) else emptyList()
    val isUsable = urls.isNotEmpty() && urls.all { it != null }
    if (!isUsable) fields.noteDefaulted(at)
    return if (isUsable) urls.filterNotNull() else emptyList()
}

private fun portraitOf(
    dto: PortraitDto,
    fields: FieldReader,
    at: String,
): PortraitSources =
    PortraitSources(
        silhouette = fields.url(dto.silhouette, "$at/silhouette"),
        cutout = fields.url(dto.cutout, "$at/cutout"),
        original = fields.url(dto.original, "$at/original"),
        credit = fields.text(dto.credit, MAX_PORTRAIT_CREDIT_LENGTH, "$at/credit"),
        focus = focusOf(dto.focus, fields, "$at/focus"),
    )

// A focus counts only whole: an object whose x and y are both numbers from 0 to 1.
private fun focusOf(
    focus: JsonElement?,
    fields: FieldReader,
    at: String,
): Focus {
    if (focus == null) return DEFAULT_FOCUS
    val x = (focus as? JsonObject)?.get("x").numberOrNull()
    val y = (focus as? JsonObject)?.get("y").numberOrNull()
    if (x == null || y == null || x !in UNIT_RANGE || y !in UNIT_RANGE) {
        fields.noteDefaulted(at)
        return DEFAULT_FOCUS
    }
    return Focus(x.toFloat(), y.toFloat())
}

private val UNIT_RANGE = BigDecimal.ZERO..BigDecimal.ONE
