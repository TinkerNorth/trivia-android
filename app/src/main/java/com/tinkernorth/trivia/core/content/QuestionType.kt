// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.content.FieldShape.LiteralBoolean
import com.tinkernorth.trivia.core.content.FieldShape.Text
import com.tinkernorth.trivia.core.content.FieldShape.TextList
import com.tinkernorth.trivia.core.content.FieldShape.WholeNumber
import com.tinkernorth.trivia.core.model.EmojiDto
import com.tinkernorth.trivia.core.model.FinishTheLineDto
import com.tinkernorth.trivia.core.model.MixedUpTitleDto
import com.tinkernorth.trivia.core.model.MultipleChoiceDto
import com.tinkernorth.trivia.core.model.MysteryStarDto
import com.tinkernorth.trivia.core.model.QuestionDto
import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.TrueFalseDto
import com.tinkernorth.trivia.core.net.MAX_ANSWER_LENGTH
import com.tinkernorth.trivia.core.net.MAX_CLUES
import com.tinkernorth.trivia.core.net.MAX_CLUE_LENGTH
import com.tinkernorth.trivia.core.net.MAX_EMOJI_LENGTH
import com.tinkernorth.trivia.core.net.MAX_LINE_LENGTH
import com.tinkernorth.trivia.core.net.MAX_MIXED_UP_TITLE_CHARACTERS
import com.tinkernorth.trivia.core.net.MAX_MIXED_UP_TITLE_WORDS
import com.tinkernorth.trivia.core.net.MAX_NAME_LENGTH
import com.tinkernorth.trivia.core.net.MAX_OPTIONS
import com.tinkernorth.trivia.core.net.MAX_OPTION_LENGTH
import com.tinkernorth.trivia.core.net.MAX_PROMPT_LENGTH
import com.tinkernorth.trivia.core.net.MAX_STATEMENT_LENGTH
import com.tinkernorth.trivia.core.net.MIN_CLUES
import com.tinkernorth.trivia.core.net.MIN_OPTIONS
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The question types this version knows: their wire name, DTO and required fields in table order. */
internal enum class QuestionType(
    val wireName: String,
    val dto: DeserializationStrategy<QuestionDto>,
    val required: List<RequiredField>,
) {
    MultipleChoice(
        "multiple_choice",
        MultipleChoiceDto.serializer(),
        listOf(RequiredField("prompt", Text), RequiredField("options", TextList), RequiredField("answer", WholeNumber)),
    ),
    TrueFalse("true_false", TrueFalseDto.serializer(), listOf(RequiredField("statement", Text), RequiredField("answer", LiteralBoolean))),
    FinishTheLine("finish_the_line", FinishTheLineDto.serializer(), listOf(RequiredField("line", Text), RequiredField("answer", Text))),
    MixedUpTitle("mixed_up_title", MixedUpTitleDto.serializer(), listOf(RequiredField("title", Text))),
    Emoji("emoji", EmojiDto.serializer(), listOf(RequiredField("emoji", Text), RequiredField("answer", Text))),
    MysteryStar("mystery_star", MysteryStarDto.serializer(), listOf(RequiredField("name", Text), RequiredField("clues", TextList))),
}

/**
 * Steps 4 to 6 of a question's checks (docs/api.md, "Skipped items"), after its position and id:
 * its `type`, its required fields in table order, then the rules of its type in documented order.
 */
internal fun DocumentReader.checkQuestion(
    item: JsonObject,
    fields: FieldReader,
    at: String,
): ItemCheck<QuestionDto> {
    val type = item["type"]
    val questionType =
        QuestionType.entries.firstOrNull { it.wireName == type.textOrNull() }
            ?: return ItemCheck.Failed(typeProblem(type))
    val missing = requiredFieldsProblem(item, questionType.required)
    if (missing != null) return ItemCheck.Failed(missing)
    val dto = screenAndDecode(item, questionType.dto, at, fields) ?: return ItemCheck.Failed(SkipReason.WrongFieldType)
    val broken = ruleProblem(dto)
    return if (broken != null) ItemCheck.Failed(broken) else ItemCheck.Passed(dto)
}

private fun typeProblem(type: JsonElement?): SkipReason =
    when {
        type.isAbsent() || type.textOrNull() == "" -> SkipReason.MissingField
        type.textOrNull() == null -> SkipReason.WrongFieldType
        else -> SkipReason.UnknownType
    }

private fun ruleProblem(dto: QuestionDto): SkipReason? =
    when (dto) {
        is MultipleChoiceDto -> multipleChoiceProblem(dto)
        is TrueFalseDto -> tooLongUnless(dto.statement.codePointLength() <= MAX_STATEMENT_LENGTH)
        is FinishTheLineDto -> finishTheLineProblem(dto)
        is MixedUpTitleDto -> mixedUpTitleProblem(dto.title)
        is EmojiDto -> tooLongUnless(dto.emoji.codePointLength() <= MAX_EMOJI_LENGTH && dto.answer.codePointLength() <= MAX_ANSWER_LENGTH)
        is MysteryStarDto -> mysteryStarProblem(dto)
    }

private fun multipleChoiceProblem(dto: MultipleChoiceDto): SkipReason? =
    when {
        dto.prompt.codePointLength() > MAX_PROMPT_LENGTH -> SkipReason.TooLong
        dto.options.size !in MIN_OPTIONS..MAX_OPTIONS -> SkipReason.OptionCount
        dto.options.any { it.codePointLength() > MAX_OPTION_LENGTH } -> SkipReason.TooLong
        dto.options.toSet().size != dto.options.size -> SkipReason.DuplicateOptions
        dto.answer !in dto.options.indices -> SkipReason.AnswerOutOfRange
        else -> null
    }

private fun finishTheLineProblem(dto: FinishTheLineDto): SkipReason? {
    val blanks = dto.line.count { it == '_' }
    val hasOneBlank = blanks == BLANK.length && BLANK in dto.line
    return when {
        dto.line.codePointLength() > MAX_LINE_LENGTH || dto.answer.codePointLength() > MAX_ANSWER_LENGTH -> SkipReason.TooLong
        !hasOneBlank -> SkipReason.BlankCount
        else -> null
    }
}

// A title of spaces alone has nothing to show, which counts as missing.
private fun mixedUpTitleProblem(title: String): SkipReason? {
    val words = titleWords(title)
    val fits = words.size <= MAX_MIXED_UP_TITLE_WORDS && tileCount(title) <= MAX_MIXED_UP_TITLE_CHARACTERS
    return when {
        words.isEmpty() -> SkipReason.MissingField
        !fits -> SkipReason.TooLong
        else -> null
    }
}

private fun mysteryStarProblem(dto: MysteryStarDto): SkipReason? =
    when {
        dto.name.codePointLength() > MAX_NAME_LENGTH -> SkipReason.TooLong
        dto.clues.size < MIN_CLUES -> SkipReason.TooFewItems
        dto.clues.size > MAX_CLUES -> SkipReason.TooManyItems
        dto.clues.any { it.codePointLength() > MAX_CLUE_LENGTH } -> SkipReason.TooLong
        else -> null
    }

private fun tooLongUnless(fits: Boolean): SkipReason? = if (fits) null else SkipReason.TooLong

/** The blank of a finish-the-line `line`: four underscores in a row, the only underscores in it. */
internal const val BLANK = "____"
