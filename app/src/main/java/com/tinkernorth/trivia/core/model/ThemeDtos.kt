// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// A theme as sent (api/schema/theme.schema.json): every field optional, merged over the built-in
// theme key by key. Colours stay text until they are checked one by one, so one bad colour only
// costs itself. `options` stays raw JSON because its four colours count only together, and
// `decorations` because an item that is not a usable URL is dropped on its own.

@Serializable
data class ThemeDto(
    val id: String = "",
    val name: String? = null,
    val colors: ThemeColorsDto? = null,
    val glowAlpha: Double? = null,
    val fonts: ThemeFontsDto? = null,
    val backgrounds: ThemeBackgroundsDto? = null,
    val decorations: List<JsonElement>? = null,
)

@Serializable
data class ThemeColorsDto(
    val background: String? = null,
    val backgroundGradientEnd: String? = null,
    val surface: String? = null,
    val surfaceStroke: String? = null,
    val onBackground: String? = null,
    val onSurface: String? = null,
    val muted: String? = null,
    val accent: String? = null,
    val onAccent: String? = null,
    val correct: String? = null,
    val onCorrect: String? = null,
    val incorrect: String? = null,
    val onIncorrect: String? = null,
    val options: List<JsonElement>? = null,
    val timerQuestion: String? = null,
    val timerAnswer: String? = null,
    val timerTrack: String? = null,
    val silhouette: String? = null,
    val silhouetteBackdrop: String? = null,
    val rounds: RoundColorsDto? = null,
)

@Serializable
data class RoundColorsDto(
    val standard: String? = null,
    @SerialName("odd_one_out") val oddOneOut: String? = null,
    @SerialName("where_in_the_world") val whereInTheWorld: String? = null,
    @SerialName("who_said_it") val whoSaidIt: String? = null,
    @SerialName("true_false") val trueFalse: String? = null,
    @SerialName("finish_the_line") val finishTheLine: String? = null,
    @SerialName("mixed_up_title") val mixedUpTitle: String? = null,
    val emoji: String? = null,
    @SerialName("mystery_star") val mysteryStar: String? = null,
)

@Serializable
data class ThemeFontsDto(
    val display: String? = null,
    val body: String? = null,
)

@Serializable
data class ThemeBackgroundsDto(
    val default: String? = null,
    val question: String? = null,
    val answer: String? = null,
    val standard: String? = null,
    @SerialName("odd_one_out") val oddOneOut: String? = null,
    @SerialName("where_in_the_world") val whereInTheWorld: String? = null,
    @SerialName("who_said_it") val whoSaidIt: String? = null,
    @SerialName("true_false") val trueFalse: String? = null,
    @SerialName("finish_the_line") val finishTheLine: String? = null,
    @SerialName("mixed_up_title") val mixedUpTitle: String? = null,
    val emoji: String? = null,
    @SerialName("mystery_star") val mysteryStar: String? = null,
)
