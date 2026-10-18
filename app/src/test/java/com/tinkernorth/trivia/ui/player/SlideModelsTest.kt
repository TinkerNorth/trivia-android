// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeFonts
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.core.slideshow.SlideKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class SlideModelsTest {
    private val session = sessionOf()
    private val slides = slidesOf(session)

    private fun slide(index: Int): SlideModel? = slideModelOf(session, slides, index, TINKERNORTH_SLIDE_THEME)

    @Test
    fun `a true or false question shows its statement and the pictogram that arrived`() {
        assertEquals(
            SlideModel(
                index = 2,
                kind = SlideKind.Question,
                round = RoundKey.TrueFalse,
                content = SlideContent.TrueFalseQuestion(LION.statement, File(FOLDER, CROWN_FILE)),
            ),
            slide(2),
        )
    }

    @Test
    fun `a pictogram that did not arrive is left off`() {
        val noFiles = sessionOf(files = emptyMap())
        val question = slideModelOf(noFiles, slides, 2, TINKERNORTH_SLIDE_THEME)?.content
        assertEquals(SlideContent.TrueFalseQuestion(LION.statement, pictogram = null), question)
    }

    @Test
    fun `a true or false answer recalls the statement with its verdict and fun fact`() {
        assertEquals(SlideContent.TrueFalseAnswer(LION.statement, answer = true, funFact = LION.common.funFact), slide(3)?.content)
        assertEquals(SlideContent.TrueFalseAnswer(KITES.statement, answer = false, funFact = null), slide(5)?.content)
        assertEquals(SlideKind.Answer, slide(5)?.kind)
    }

    @Test
    fun `a multiple choice question shows its cards, then its answer`() {
        val colors = TINKERNORTH_SLIDE_THEME.colors
        assertEquals(SlideModel(0, SlideKind.Question, RoundKey.Standard, choiceQuestionOf(NEMO, colors, pictogram = null)), slide(0))
        assertEquals(SlideModel(1, SlideKind.Answer, RoundKey.Standard, choiceAnswerOf(NEMO, colors)), slide(1))
    }

    @Test
    fun `every other kind of question shows the slides its own mapper makes`() {
        val questions = listOf(SNOWMAN, MOANA, POOH)
        val kinds = sessionOf(questions = questions, files = emptyMap())
        val slides = slidesOf(kinds)
        val contents = slides.indices.map { slideModelOf(kinds, slides, it, TINKERNORTH_SLIDE_THEME)?.content }
        val expected =
            listOf(
                lineQuestionOf(SNOWMAN, pictogram = null),
                lineAnswerOf(SNOWMAN),
                titleQuestionOf(MOANA),
                titleAnswerOf(MOANA),
                emojiQuestionOf(POOH) { null },
                emojiAnswerOf(POOH) { null },
            )
        assertEquals(expected, contents)
        assertEquals(listOf(RoundKey.FinishTheLine, RoundKey.MixedUpTitle, RoundKey.Emoji), questions.map { it.roundKey })
    }

    @Test
    fun `a mystery star shows its clues, then the star, as its stored portrait says`() {
        val portrait = StoredPortrait(PortraitMode.Prepared, mask = "star.mask.png", reveal = "cutout-file.png")
        val stars = sessionOf(questions = listOf(STAR), portraits = mapOf("star" to portrait))
        val slides = slidesOf(stars)
        val fileNamed: (String) -> File? = { File(FOLDER, it) }

        assertEquals(
            SlideModel(0, SlideKind.Question, RoundKey.MysteryStar, starQuestionOf(STAR, portrait, fileNamed)),
            slideModelOf(stars, slides, 0, TINKERNORTH_SLIDE_THEME),
        )
        assertEquals(
            SlideModel(1, SlideKind.Answer, RoundKey.MysteryStar, starAnswerOf(STAR, portrait, fileNamed)),
            slideModelOf(stars, slides, 1, TINKERNORTH_SLIDE_THEME),
        )
        val question = slideModelOf(stars, slides, 0, TINKERNORTH_SLIDE_THEME)?.content as? SlideContent.StarQuestion
        assertEquals(File(FOLDER, "star.mask.png"), question?.picture?.file)
    }

    @Test
    fun `there is no slide past either end of the show`() {
        assertNull(slide(-1))
        assertNull(slide(slides.size))
    }

    @Test
    fun `a slide is drawn over the theme picture its round and half choose, when it arrived`() {
        val backgrounds =
            ThemeBackgrounds(
                default = "https://example.com/default.png",
                question = "https://example.com/question.png",
                answer = "https://example.com/answer.png",
                rounds = mapOf(RoundKey.Standard to "https://example.com/standard.png"),
            )
        val theme = TINKERNORTH_SLIDE_THEME.copy(backgrounds = backgrounds)
        val pictures =
            sessionOf(
                theme = theme,
                files =
                    mapOf(
                        "https://example.com/question.png" to "question-file.png",
                        "https://example.com/standard.png" to "standard-file.png",
                    ),
            )
        assertEquals(File(FOLDER, "standard-file.png"), slideModelOf(pictures, slides, 1, theme)?.background)
        assertEquals(File(FOLDER, "question-file.png"), slideModelOf(pictures, slides, 2, theme)?.background)
        assertNull("the answer picture did not arrive", slideModelOf(pictures, slides, 3, theme)?.background)
    }

    @Test
    fun `the look brings the theme's fonts, decorations and default picture that arrived`() {
        val theme =
            TINKERNORTH_SLIDE_THEME.copy(
                fonts = ThemeFonts(display = "https://example.com/display.ttf", body = "https://example.com/body.ttf"),
                backgrounds = ThemeBackgrounds(default = "https://example.com/stars.png"),
                decorations = listOf("https://example.com/star.png", "https://example.com/moon.png"),
            )
        val files =
            mapOf(
                "https://example.com/display.ttf" to "display-file.ttf",
                "https://example.com/star.png" to "star-file.png",
                "https://example.com/stars.png" to "stars-file.png",
            )
        assertEquals(
            SlideLook(
                theme = theme,
                displayFont = File(FOLDER, "display-file.ttf"),
                bodyFont = null,
                decorations = listOf(File(FOLDER, "star-file.png")),
                idleBackground = File(FOLDER, "stars-file.png"),
            ),
            slideLookOf(sessionOf(theme = theme, files = files), theme),
        )
    }

    @Test
    fun `without a session the look is the theme alone`() {
        assertEquals(SlideLook(TINKERNORTH_SLIDE_THEME), slideLookOf(null, TINKERNORTH_SLIDE_THEME))
    }
}
