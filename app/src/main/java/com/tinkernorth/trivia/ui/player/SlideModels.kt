// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideColors
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.MediaKind
import com.tinkernorth.trivia.core.session.backgroundFor
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.ui.common.UiText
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

    // A multiple choice question: its prompt (a who said it quote between quote marks), its 2 to 4
    // cards, and its pictogram when it arrived.
    data class ChoiceQuestion(
        val prompt: UiText,
        val options: List<OptionCard>,
        val pictogram: File? = null,
    ) : SlideContent

    // Its answer: the prompt again, the cards with the correct one marked and the others faded, and
    // the fun fact when there is one.
    data class ChoiceAnswer(
        val prompt: UiText,
        val options: List<OptionCard>,
        val funFact: String? = null,
    ) : SlideContent

    // A finish the line question: the line with its blank (the four underscores at [blank], drawn as a
    // gap to fill), who says it, and the pictogram when it arrived.
    data class LineQuestion(
        val line: String,
        val blank: IntRange?,
        val attribution: UiText?,
        val pictogram: File? = null,
    ) : SlideContent

    // Its answer: the full line with the missing words at [answer], who says it, and the fun fact.
    data class LineAnswer(
        val line: String,
        val answer: IntRange?,
        val attribution: UiText?,
        val funFact: String? = null,
    ) : SlideContent

    // A mixed-up title question: the title's tiles mixed up word by word, and the hint when there is one.
    data class TitleQuestion(
        val words: List<List<Tile>>,
        val hint: UiText?,
    ) : SlideContent

    // Its answer: the title's tiles in order, and the fun fact when there is one.
    data class TitleAnswer(
        val words: List<List<Tile>>,
        val funFact: String? = null,
    ) : SlideContent

    // An emoji question: its row of emoji, as pictures or as text.
    data class EmojiQuestion(
        val row: EmojiRow,
    ) : SlideContent

    // Its answer: the row again, the film's title, and the fun fact when there is one.
    data class EmojiAnswer(
        val row: EmojiRow,
        val title: String,
        val funFact: String? = null,
    ) : SlideContent

    // A mystery star question: the line that says how many clues follow, the clues hardest first, and
    // the star's silhouette (or a question mark alone) in the medallion.
    data class StarQuestion(
        val lead: UiText,
        val clues: List<Clue>,
        val picture: StarPicture,
    ) : SlideContent

    // Its answer: the star's name, the reveal line and the fun fact when there are, the star in the
    // medallion, and the portrait's credit under it when there is one.
    data class StarAnswer(
        val name: String,
        val reveal: String?,
        val funFact: String?,
        val picture: StarPicture,
        val credit: String?,
    ) : SlideContent
}

/** One clue of a mystery star: its [number] in the row's badge, and its [text]. */
data class Clue(
    val number: String,
    val text: String,
)

/**
 * One answer card of a multiple choice slide: its [letter] and [text]; the badge in the theme's colour
 * for that letter, with the ink that reads on it and a hairline in the card's ink when the badge would
 * all but vanish into the card; and the card's own paint. On the question every card looks alike. On
 * the answer the correct card takes the theme's correct colour and a check, and the others fade to
 * [alpha], their own colours dimmed rather than painted red: nobody picked them.
 */
data class OptionCard(
    val letter: String,
    val text: String,
    val badge: Int,
    val badgeInk: Int,
    val badgeStroke: Int?,
    val fill: Int,
    val stroke: Int?,
    val ink: Int,
    val correct: Boolean = false,
    val alpha: Float = 1f,
)

/**
 * One tile of a mixed-up title: a character as a reader sees it, on a tile of its own when it is a
 * [letter], fixed in place without one when it is a digit or punctuation.
 */
data class Tile(
    val text: String,
    val letter: Boolean,
)

/** What an emoji question's row shows. */
sealed interface EmojiRow {
    // The pack's pictures, in order: every one of them arrived.
    data class Pictures(
        val files: List<File>,
        val emoji: String,
    ) : EmojiRow

    // The emoji as text, drawn with the device's fonts.
    data class Text(
        val text: String,
    ) : EmojiRow
}

/** What a mystery star's medallion shows inside its ring. */
sealed interface StarPicture {
    // The star's shape: the mask whose transparency is the silhouette, with the face at [focus].
    data class Silhouette(
        val mask: File,
        val focus: Focus,
    ) : StarPicture

    // No shape to show: a question mark alone.
    data object Unknown : StarPicture

    // The star cut out, standing on the disc.
    data class Cutout(
        val file: File,
        val focus: Focus,
    ) : StarPicture

    // The star's ordinary photo, filling the disc.
    data class Photo(
        val file: File,
        val focus: Focus,
    ) : StarPicture

    // Nothing to show of the star but their initials.
    data class Initials(
        val text: String,
    ) : StarPicture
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
        content = contentOf(question, slide.kind, session, theme.colors),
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
        displayFont = session?.fileFor(theme.fonts.display, MediaKind.Font),
        bodyFont = session?.fileFor(theme.fonts.body, MediaKind.Font),
        decorations = theme.decorations.mapNotNull { session?.fileFor(it) },
        idleBackground = session?.fileFor(theme.backgrounds.default),
    )

private fun contentOf(
    question: Question,
    kind: SlideKind,
    session: LoadedSession,
    colors: SlideColors,
): SlideContent =
    when (question) {
        is Question.MultipleChoice ->
            when (kind) {
                SlideKind.Question -> choiceQuestionOf(question, colors, session.fileFor(question.common.image))
                SlideKind.Answer -> choiceAnswerOf(question, colors)
            }
        is Question.TrueFalse ->
            when (kind) {
                SlideKind.Question -> SlideContent.TrueFalseQuestion(question.statement, session.fileFor(question.common.image))
                SlideKind.Answer -> SlideContent.TrueFalseAnswer(question.statement, question.answer, question.common.funFact)
            }
        is Question.FinishTheLine ->
            when (kind) {
                SlideKind.Question -> lineQuestionOf(question, session.fileFor(question.common.image))
                SlideKind.Answer -> lineAnswerOf(question)
            }
        is Question.MixedUpTitle ->
            when (kind) {
                SlideKind.Question -> titleQuestionOf(question)
                SlideKind.Answer -> titleAnswerOf(question)
            }
        is Question.Emoji ->
            when (kind) {
                SlideKind.Question -> emojiQuestionOf(question) { session.fileFor(it) }
                SlideKind.Answer -> emojiAnswerOf(question) { session.fileFor(it) }
            }
        is Question.MysteryStar -> {
            val portrait = session.assets.portraits[question.id]
            when (kind) {
                SlideKind.Question -> starQuestionOf(question, portrait, session::fileNamed)
                SlideKind.Answer -> starAnswerOf(question, portrait, session::fileNamed)
            }
        }
    }
