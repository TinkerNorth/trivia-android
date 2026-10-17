// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.backgroundFor
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.SlideKind
import java.io.File

/**
 * One slide as the artboard draws it: which question half it is, the round its chip and glow colours
 * come from, what it shows, and the theme picture behind it when that arrived. [index] is its place in
 * the show, so stepping to the next slide is a new slide even when two slides look alike.
 */
data class SlideModel(
    val index: Int,
    val kind: SlideKind,
    val round: RoundKey,
    val content: SlideContent,
    val background: File? = null,
)

/** What a slide shows, one case per slide layout. */
sealed interface SlideContent {
    // The statement, with its pictogram when the question has one and it arrived.
    data class TrueFalseQuestion(
        val statement: String,
        val pictogram: File? = null,
    ) : SlideContent

    // The statement again, whether it was true, and the fun fact when there is one.
    data class TrueFalseAnswer(
        val statement: String,
        val answer: Boolean,
        val funFact: String? = null,
    ) : SlideContent

    // A kind of question whose slides this version does not draw yet: the show still plays through it.
    data object ComingSoon : SlideContent
}

/**
 * The theme the artboard is drawn in, with the files of the theme's own fonts, decorations and default
 * picture where they arrived; a font that is missing leaves the app's own in its place.
 */
data class SlideLook(
    val theme: SlideTheme,
    val displayFont: File? = null,
    val bodyFont: File? = null,
    val decorations: List<File> = emptyList(),
    // The picture behind the artboard when no slide shows (the ready card, the end).
    val idleBackground: File? = null,
)

/** Slide [index] of [slides] from [session], drawn in [theme]; null past either end of the show. */
fun slideModelOf(
    session: LoadedSession,
    slides: List<Slide>,
    index: Int,
    theme: SlideTheme,
): SlideModel? {
    val slide = slides.getOrNull(index) ?: return null
    val question = session.pack.questions.getOrNull(slide.questionIndex) ?: return null
    return SlideModel(
        index = index,
        kind = slide.kind,
        round = question.roundKey,
        content = contentOf(question, slide.kind, session),
        background = session.fileFor(backgroundFor(theme, question.roundKey, slide.kind)),
    )
}

/** How [theme] draws [session]'s slides, or the app's own look before any session is loaded. */
fun slideLookOf(
    session: LoadedSession?,
    theme: SlideTheme,
): SlideLook =
    SlideLook(
        theme = theme,
        displayFont = session?.fileFor(theme.fonts.display),
        bodyFont = session?.fileFor(theme.fonts.body),
        decorations = theme.decorations.mapNotNull { session?.fileFor(it) },
        idleBackground = session?.fileFor(theme.backgrounds.default),
    )

private fun contentOf(
    question: Question,
    kind: SlideKind,
    session: LoadedSession,
): SlideContent =
    when (question) {
        is Question.TrueFalse ->
            when (kind) {
                SlideKind.Question -> SlideContent.TrueFalseQuestion(question.statement, session.fileFor(question.common.image))
                SlideKind.Answer -> SlideContent.TrueFalseAnswer(question.statement, question.answer, question.common.funFact)
            }
        is Question.MultipleChoice,
        is Question.FinishTheLine,
        is Question.MixedUpTitle,
        is Question.Emoji,
        is Question.MysteryStar,
        -> SlideContent.ComingSoon
    }
