// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.AudioTrackDto
import com.tinkernorth.trivia.core.model.RoundColorsDto
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeBackgroundsDto
import com.tinkernorth.trivia.core.model.ThemeColorsDto
import com.tinkernorth.trivia.core.model.ThemeDto
import com.tinkernorth.trivia.core.model.ThemeFontsDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

// A session keeps the theme and the track it was prepared with in its own folder, so it plays again
// after a restart without its catalog. They are kept as the documents a catalog would send, with
// every field set, and read back by the same parser, so a kept session is held to the contract's
// rules like anything a server sends.

/** [theme] as a theme document with every field set: [readStoredTheme] gives [theme] back exactly. */
fun themeDocumentOf(theme: SlideTheme): ThemeDto =
    ThemeDto(
        id = theme.id,
        name = theme.name,
        colors = colorsDocumentOf(theme.colors),
        // Through its text, so 0.22 stays 0.22 rather than the double nearest the float.
        glowAlpha = theme.glowAlpha.toString().toDouble(),
        fonts = ThemeFontsDto(display = theme.fonts.display, body = theme.fonts.body),
        backgrounds = backgroundsDocumentOf(theme.backgrounds),
        decorations = theme.decorations.map(::JsonPrimitive),
    )

/** [track] as an audio track document: [readStoredAudioTrack] gives [track] back exactly. */
fun audioTrackDocumentOf(track: AudioTrack): AudioTrackDto =
    AudioTrackDto(
        id = track.id,
        url = track.url,
        title = track.title,
        artist = track.artist,
        license = track.license,
        attribution = track.attribution,
        gainDb = track.gainDb.toString().toDouble(),
    )

/**
 * The theme a stored [document] holds, read like a catalog's; null when it no longer reads. Its URLs are
 * absolute already, so [baseUrl] only stands in for the catalog's URL.
 */
fun readStoredTheme(
    document: ThemeDto,
    baseUrl: String,
    json: Json,
    allowCleartext: Boolean,
): SlideTheme? {
    val bytes = json.encodeToString(ThemeDto.serializer(), document).toByteArray()
    return parseThemeDocument(bytes, baseUrl, TINKERNORTH_SLIDE_THEME, json, allowCleartext)?.model
}

/** The track a stored [document] holds, read like a catalog's; null when it no longer reads. */
fun readStoredAudioTrack(
    document: AudioTrackDto,
    baseUrl: String,
    json: Json,
    allowCleartext: Boolean,
): AudioTrack? {
    val bytes = json.encodeToString(AudioTrackDto.serializer(), document).toByteArray()
    return parseAudioTrackDocument(bytes, baseUrl, json, allowCleartext)?.model
}

private fun colorsDocumentOf(colors: SlideColors): ThemeColorsDto =
    ThemeColorsDto(
        background = hexOf(colors.background),
        backgroundGradientEnd = hexOf(colors.backgroundGradientEnd),
        surface = hexOf(colors.surface),
        surfaceStroke = hexOf(colors.surfaceStroke),
        onBackground = hexOf(colors.onBackground),
        onSurface = hexOf(colors.onSurface),
        muted = hexOf(colors.muted),
        accent = hexOf(colors.accent),
        onAccent = hexOf(colors.onAccent),
        correct = hexOf(colors.correct),
        onCorrect = hexOf(colors.onCorrect),
        incorrect = hexOf(colors.incorrect),
        onIncorrect = hexOf(colors.onIncorrect),
        options = colors.options.map { JsonPrimitive(hexOf(it)) },
        timerQuestion = hexOf(colors.timerQuestion),
        timerAnswer = hexOf(colors.timerAnswer),
        timerTrack = hexOf(colors.timerTrack),
        silhouette = hexOf(colors.silhouette),
        silhouetteBackdrop = hexOf(colors.silhouetteBackdrop),
        rounds = roundColorsDocumentOf { key -> colors.rounds[key]?.let(::hexOf) },
    )

private fun roundColorsDocumentOf(colourFor: (RoundKey) -> String?): RoundColorsDto =
    RoundColorsDto(
        standard = colourFor(RoundKey.Standard),
        oddOneOut = colourFor(RoundKey.OddOneOut),
        whereInTheWorld = colourFor(RoundKey.WhereInTheWorld),
        whoSaidIt = colourFor(RoundKey.WhoSaidIt),
        trueFalse = colourFor(RoundKey.TrueFalse),
        finishTheLine = colourFor(RoundKey.FinishTheLine),
        mixedUpTitle = colourFor(RoundKey.MixedUpTitle),
        emoji = colourFor(RoundKey.Emoji),
        mysteryStar = colourFor(RoundKey.MysteryStar),
    )

private fun backgroundsDocumentOf(backgrounds: ThemeBackgrounds): ThemeBackgroundsDto {
    val round = backgrounds.rounds
    return ThemeBackgroundsDto(
        default = backgrounds.default,
        question = backgrounds.question,
        answer = backgrounds.answer,
        standard = round[RoundKey.Standard],
        oddOneOut = round[RoundKey.OddOneOut],
        whereInTheWorld = round[RoundKey.WhereInTheWorld],
        whoSaidIt = round[RoundKey.WhoSaidIt],
        trueFalse = round[RoundKey.TrueFalse],
        finishTheLine = round[RoundKey.FinishTheLine],
        mixedUpTitle = round[RoundKey.MixedUpTitle],
        emoji = round[RoundKey.Emoji],
        mysteryStar = round[RoundKey.MysteryStar],
    )
}

// #RRGGBB, the one form the contract takes; themes are opaque, so the alpha byte is dropped.
private fun hexOf(colour: Int): String = "#%06X".format(colour and RGB_MASK)

private const val RGB_MASK = 0xFFFFFF
