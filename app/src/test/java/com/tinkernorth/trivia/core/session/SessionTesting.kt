// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.SlideSeconds
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME

internal const val BASE = "https://example.com/v1/"

internal fun media(name: String): String = "${BASE}media/$name"

internal fun pack(
    vararg questions: Question,
    theme: String? = null,
    audio: String? = null,
): Pack = Pack("night", "Movie night", SlideSeconds(30, 30), theme, audio, emptyList(), questions.toList())

internal fun entry(
    theme: String? = null,
    audio: String? = null,
): PackEntry = PackEntry(id = "night", title = "Movie night", url = "${BASE}packs/night.json", theme = theme, audio = audio)

internal fun catalog(
    themes: Map<String, SlideTheme> = emptyMap(),
    audio: Map<String, AudioTrack> = emptyMap(),
    defaultTheme: String? = null,
    defaultAudio: String? = null,
): Catalog = Catalog(listOf(entry()), themes, audio, defaultTheme, defaultAudio)

internal fun themeNamed(id: String): SlideTheme = TINKERNORTH_SLIDE_THEME.copy(id = id, name = id)

internal fun track(id: String): AudioTrack = AudioTrack(id = id, url = media("$id.ogg"), gainDb = -3f)

internal fun trueFalse(
    id: String,
    image: String? = null,
): Question = Question.TrueFalse(QuestionCommon(id, image = image), "Nemo is a clownfish.", true)

internal fun emoji(
    id: String,
    vararg images: String,
): Question.Emoji = Question.Emoji(QuestionCommon(id), "🐻🍯🎈", images.toList(), "Winnie the Pooh")

internal fun star(
    id: String,
    portrait: PortraitSources,
    image: String? = null,
): Question = Question.MysteryStar(QuestionCommon(id, image = image), "Sally Ride", listOf("I studied physics."), null, portrait)
