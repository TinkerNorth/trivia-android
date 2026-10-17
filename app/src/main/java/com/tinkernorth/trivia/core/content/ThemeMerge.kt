// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.RoundColorsDto
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeBackgroundsDto
import com.tinkernorth.trivia.core.model.ThemeColorsDto
import com.tinkernorth.trivia.core.model.ThemeDto
import com.tinkernorth.trivia.core.model.ThemeFonts
import com.tinkernorth.trivia.core.net.MAX_DECORATIONS
import com.tinkernorth.trivia.core.net.MAX_THEME_NAME_LENGTH
import kotlinx.serialization.json.JsonElement

/**
 * [theme] merged over [base] key by key (docs/api.md, Theme): every colour, round colour, font and
 * background the theme leaves out, or sends in a form the app cannot use, keeps the base's value.
 * `options` replaces the base's list only as exactly 4 valid colours, `glowAlpha` is clamped into 0..1,
 * and decorations past the 4th are dropped. Each repair is noted in [fields] under [at], the theme's path.
 */
internal fun mergeTheme(
    theme: ThemeDto,
    base: SlideTheme,
    fields: FieldReader,
    at: String,
): SlideTheme =
    SlideTheme(
        id = theme.id,
        name = fields.text(theme.name, MAX_THEME_NAME_LENGTH, "$at/name"),
        colors = theme.colors?.let { mergeColors(it, base.colors, fields, "$at/colors") } ?: base.colors,
        glowAlpha = fields.clamp(theme.glowAlpha, GLOW_ALPHA_RANGE, "$at/glowAlpha")?.toFloat() ?: base.glowAlpha,
        fonts =
            ThemeFonts(
                display = fields.url(theme.fonts?.display, "$at/fonts/display") ?: base.fonts.display,
                body = fields.url(theme.fonts?.body, "$at/fonts/body") ?: base.fonts.body,
            ),
        backgrounds = theme.backgrounds?.let { mergeBackgrounds(it, base.backgrounds, fields, "$at/backgrounds") } ?: base.backgrounds,
        decorations = theme.decorations?.let { decorationsOf(it, fields, "$at/decorations") } ?: base.decorations,
    )

private fun mergeColors(
    colors: ThemeColorsDto,
    base: SlideColors,
    fields: FieldReader,
    at: String,
): SlideColors =
    SlideColors(
        background = fields.colour(colors.background, base.background, "$at/background"),
        backgroundGradientEnd = fields.colour(colors.backgroundGradientEnd, base.backgroundGradientEnd, "$at/backgroundGradientEnd"),
        surface = fields.colour(colors.surface, base.surface, "$at/surface"),
        surfaceStroke = fields.colour(colors.surfaceStroke, base.surfaceStroke, "$at/surfaceStroke"),
        onBackground = fields.colour(colors.onBackground, base.onBackground, "$at/onBackground"),
        onSurface = fields.colour(colors.onSurface, base.onSurface, "$at/onSurface"),
        muted = fields.colour(colors.muted, base.muted, "$at/muted"),
        accent = fields.colour(colors.accent, base.accent, "$at/accent"),
        onAccent = fields.colour(colors.onAccent, base.onAccent, "$at/onAccent"),
        correct = fields.colour(colors.correct, base.correct, "$at/correct"),
        onCorrect = fields.colour(colors.onCorrect, base.onCorrect, "$at/onCorrect"),
        incorrect = fields.colour(colors.incorrect, base.incorrect, "$at/incorrect"),
        onIncorrect = fields.colour(colors.onIncorrect, base.onIncorrect, "$at/onIncorrect"),
        options = optionsOf(colors.options, base.options, fields, "$at/options"),
        timerQuestion = fields.colour(colors.timerQuestion, base.timerQuestion, "$at/timerQuestion"),
        timerAnswer = fields.colour(colors.timerAnswer, base.timerAnswer, "$at/timerAnswer"),
        timerTrack = fields.colour(colors.timerTrack, base.timerTrack, "$at/timerTrack"),
        silhouette = fields.colour(colors.silhouette, base.silhouette, "$at/silhouette"),
        silhouetteBackdrop = fields.colour(colors.silhouetteBackdrop, base.silhouetteBackdrop, "$at/silhouetteBackdrop"),
        rounds =
            colors.rounds?.let { rounds ->
                RoundKey.entries.associateWith { key ->
                    fields.colour(rounds.colourFor(key), base.rounds.getValue(key), "$at/rounds/${key.wireName}")
                }
            } ?: base.rounds,
    )

private fun FieldReader.colour(
    value: String?,
    base: Int,
    at: String,
): Int {
    if (value == null) return base
    val colour = parseColour(value)
    if (colour == null) noteDefaulted(at)
    return colour ?: base
}

// The A to D badges: exactly four colours, all valid, or the base's four.
private fun optionsOf(
    options: List<JsonElement>?,
    base: List<Int>,
    fields: FieldReader,
    at: String,
): List<Int> {
    if (options == null) return base
    val colours = options.mapNotNull { option -> option.textOrNull()?.let(::parseColour) }
    val isComplete = options.size == OPTION_COLOURS && colours.size == OPTION_COLOURS
    if (!isComplete) fields.noteDefaulted(at)
    return if (isComplete) colours else base
}

private fun mergeBackgrounds(
    backgrounds: ThemeBackgroundsDto,
    base: ThemeBackgrounds,
    fields: FieldReader,
    at: String,
): ThemeBackgrounds {
    val rounds =
        RoundKey.entries.mapNotNull { key ->
            val image = fields.url(backgrounds.imageFor(key), "$at/${key.wireName}") ?: base.rounds[key]
            image?.let { key to it }
        }
    return ThemeBackgrounds(
        default = fields.url(backgrounds.default, "$at/default") ?: base.default,
        question = fields.url(backgrounds.question, "$at/question") ?: base.question,
        answer = fields.url(backgrounds.answer, "$at/answer") ?: base.answer,
        rounds = rounds.toMap(),
    )
}

// Items past the 4th are dropped as a list; an item that is not a usable URL is dropped on its own, and
// a null one silently, as check_trivia_server.py does.
private fun decorationsOf(
    decorations: List<JsonElement>,
    fields: FieldReader,
    at: String,
): List<String> {
    if (decorations.size > MAX_DECORATIONS) fields.noteTruncated(at)
    return decorations.take(MAX_DECORATIONS).mapIndexedNotNull { index, item ->
        if (item.isAbsent()) null else fields.urlItem(item, "$at/$index")
    }
}

private fun RoundColorsDto.colourFor(key: RoundKey): String? =
    when (key) {
        RoundKey.Standard -> standard
        RoundKey.OddOneOut -> oddOneOut
        RoundKey.WhereInTheWorld -> whereInTheWorld
        RoundKey.WhoSaidIt -> whoSaidIt
        RoundKey.TrueFalse -> trueFalse
        RoundKey.FinishTheLine -> finishTheLine
        RoundKey.MixedUpTitle -> mixedUpTitle
        RoundKey.Emoji -> emoji
        RoundKey.MysteryStar -> mysteryStar
    }

private fun ThemeBackgroundsDto.imageFor(key: RoundKey): String? =
    when (key) {
        RoundKey.Standard -> standard
        RoundKey.OddOneOut -> oddOneOut
        RoundKey.WhereInTheWorld -> whereInTheWorld
        RoundKey.WhoSaidIt -> whoSaidIt
        RoundKey.TrueFalse -> trueFalse
        RoundKey.FinishTheLine -> finishTheLine
        RoundKey.MixedUpTitle -> mixedUpTitle
        RoundKey.Emoji -> emoji
        RoundKey.MysteryStar -> mysteryStar
    }

private const val OPTION_COLOURS = 4
private val GLOW_ALPHA_RANGE = 0.0..1.0
