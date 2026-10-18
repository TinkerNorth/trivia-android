// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.Round
import com.tinkernorth.trivia.core.model.SlideSeconds
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.session.DegradeReport
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.SessionAssets
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.core.slideshow.SessionMetadata
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.questionDurationsOf
import com.tinkernorth.trivia.core.slideshow.timelineFor
import java.io.File

internal val FOLDER = File("/sessions/session-1")

internal const val CROWN_URL = "https://example.com/v1/media/crown.png"
internal const val CROWN_FILE = "crown-file.png"

// A multiple choice question, then two true or false questions.
internal val NEMO =
    Question.MultipleChoice(QuestionCommon("nemo"), Round.Standard, "What kind of fish is Nemo?", listOf("A clownfish", "A goldfish"), 0)
internal val LION =
    Question.TrueFalse(
        QuestionCommon("lion", funFact = "Mufasa's younger brother is Scar.", image = CROWN_URL),
        "In The Lion King, Simba's father is named Mufasa.",
        answer = true,
    )
internal val KITES = Question.TrueFalse(QuestionCommon("kites"), "In Up, Carl's house is lifted into the sky by kites.", answer = false)

// One question of each of the other kinds the slides draw.
internal val SNOWMAN =
    Question.FinishTheLine(
        QuestionCommon("snowman", movie = "Frozen"),
        "Do you want to build a ____?",
        "snowman",
        "Do you want to build a snowman?",
        "Anna",
    )
internal val MOANA = Question.MixedUpTitle(QuestionCommon("moana"), "MOANA", hint = "She sails with Maui", scrambled = "NAMOA")
internal val POOH = Question.Emoji(QuestionCommon("pooh"), "🐻🍯🎈", images = emptyList(), answer = "Winnie the Pooh")

// A mystery star with no pictures of its own.
internal val STAR =
    Question.MysteryStar(
        QuestionCommon("star"),
        "Neil Armstrong",
        listOf("I commanded Apollo 11."),
        null,
        PortraitSources(),
    )

/**
 * A loaded session of [questions] at 30 seconds a slide, whose [files] arrived in [FOLDER] and whose
 * mystery stars were prepared as [portraits] say.
 */
internal fun sessionOf(
    questions: List<Question> = listOf(NEMO, LION, KITES),
    theme: SlideTheme = TINKERNORTH_SLIDE_THEME,
    files: Map<String, String> = mapOf(CROWN_URL to CROWN_FILE),
    credits: List<String> = emptyList(),
    music: AudioTrack? = null,
    report: DegradeReport = DegradeReport(),
    portraits: Map<String, StoredPortrait> = emptyMap(),
): LoadedSession {
    val pack = Pack("night", "Movie night", SlideSeconds(30, 30), null, null, credits, questions)
    val metadata = SessionMetadata("session-1", "night", "Movie night", "hash", 0, "pack")
    val assets =
        SessionAssets(
            packUrl = "https://example.com/v1/packs/night.json",
            theme = themeDocumentOf(theme),
            files = files,
            portraits = portraits,
            report = report,
        )
    return LoadedSession(metadata, pack, theme, music, assets, FOLDER)
}

internal fun slidesOf(session: LoadedSession): List<Slide> = timelineFor(questionDurationsOf(session.pack), overrideSeconds = null)
