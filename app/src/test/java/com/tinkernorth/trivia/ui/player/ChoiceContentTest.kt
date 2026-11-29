// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.Round
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChoiceContentTest {
    private val colors = TINKERNORTH_SLIDE_THEME.colors
    private val english = EnglishStrings()
    private val fish =
        Question.MultipleChoice(
            QuestionCommon("nemo-fish", funFact = "Real clownfish make their homes in stinging sea anemones."),
            Round.Standard,
            "In Finding Nemo, what kind of fish is Nemo?",
            listOf("A clownfish", "A blue tang", "A pufferfish", "A goldfish"),
            answer = 0,
        )

    @Test
    fun `the question's cards are lettered A to D in the pack's order and painted alike`() {
        val cards = choiceQuestionOf(fish, colors, pictogram = null).options
        assertEquals(listOf("A", "B", "C", "D"), cards.map { it.letter })
        assertEquals(fish.options, cards.map { it.text })
        for (card in cards) {
            assertEquals(colors.surface, card.fill)
            assertEquals(colors.surfaceStroke, card.stroke)
            assertEquals(colors.onSurface, card.ink)
            assertFalse(card.correct)
        }
    }

    @Test
    fun `each badge keeps its letter colour and readable ink`() {
        val cards = choiceQuestionOf(fish, colors, pictogram = null).options
        assertEquals(colors.options, cards.map { it.badge })
        assertEquals(listOf(BLACK, BLACK, NORD0, NORD0), cards.map { it.badgeInk })
        assertEquals(listOf<Int?>(null, null, null, null), cards.map { it.badgeStroke })
    }

    @Test
    fun `on the answer the correct card takes the correct colour and the check, the others fade without turning red`() {
        val answer = choiceAnswerOf(fish.copy(answer = 2), colors)
        val correct = answer.options[2]
        assertTrue(correct.correct)
        assertEquals(colors.correct, correct.fill)
        assertEquals(colors.onCorrect, correct.ink)
        assertNull(correct.stroke)
        for (wrong in answer.options - correct) {
            assertFalse(wrong.correct)
            assertEquals(colors.surface, wrong.fill)
            assertNotEquals(colors.incorrect, wrong.fill)
            assertTrue(contrastRatio(wrong.fill, wrong.ink) >= 4.5)
            assertTrue(contrastRatio(wrong.badge, wrong.badgeInk) >= 4.5)
        }
        assertEquals(fish.common.funFact, answer.funFact)
    }

    @Test
    fun `similar theme colours keep the option text and the correct check legible`() {
        val lowContrast = colors.copy(onSurface = colors.surface, onCorrect = colors.correct, muted = colors.surface)
        val question = choiceQuestionOf(fish, lowContrast, pictogram = null)
        val answer = choiceAnswerOf(fish, lowContrast)
        for (card in question.options + answer.options) {
            assertTrue(contrastRatio(card.fill, card.ink) >= 4.5)
            assertTrue(contrastRatio(card.badge, card.badgeInk) >= 4.5)
        }
    }

    @Test
    fun `the correct card's badge keeps its letter's colour, ringed where it melts into the correct colour`() {
        // C is teal, about 1:1 against the correct green.
        val cards = choiceAnswerOf(fish.copy(answer = 2), colors).options
        assertEquals(colors.options[2], cards[2].badge)
        assertEquals(withAlpha(colors.onCorrect, 0.4f), cards[2].badgeStroke)
    }

    @Test
    fun `a badge that would vanish into a light card gets a hairline in the card's ink`() {
        // The light theme's yellow D badge is 1.5:1 on its white cards.
        val light = colors.copy(background = NORD6, backgroundGradientEnd = NORD5, surface = WHITE, onBackground = NORD0, onSurface = NORD0)
        val strokes = choiceQuestionOf(fish, light, pictogram = null).options.map { it.badgeStroke }
        assertEquals(listOf(null, null, null, withAlpha(NORD0, 0.4f)), strokes)
    }

    @Test
    fun `a who said it prompt is the quote between quote marks, any other prompt as the pack wrote it`() {
        val quote = fish.copy(round = Round.WhoSaidIt, prompt = "To infinity and beyond!")
        assertEquals("“To infinity and beyond!”", choiceQuestionOf(quote, colors, pictogram = null).prompt.resolve(english))
        assertEquals("“To infinity and beyond!”", choiceAnswerOf(quote, colors).prompt.resolve(english))
        for (round in listOf(Round.Standard, Round.OddOneOut, Round.WhereInTheWorld)) {
            assertEquals(UiText.Verbatim(fish.prompt), choiceQuestionOf(fish.copy(round = round), colors, pictogram = null).prompt)
        }
    }

    @Test
    fun `two or three options make two or three cards`() {
        val two = choiceQuestionOf(fish.copy(options = fish.options.take(2)), colors, pictogram = null)
        val three = choiceAnswerOf(fish.copy(options = fish.options.take(3), answer = 2), colors)
        assertEquals(listOf("A", "B"), two.options.map { it.letter })
        assertEquals(listOf("A", "B", "C"), three.options.map { it.letter })
        assertTrue(three.options[2].correct)
    }

    @Test
    fun `the pictogram that arrived goes on the question`() {
        val picture = File("/sessions/session-1/fish-file.png")
        assertEquals(picture, choiceQuestionOf(fish, colors, picture).pictogram)
        assertNull(choiceQuestionOf(fish, colors, pictogram = null).pictogram)
    }

    @Test
    fun `alpha replaces a colour's own`() {
        assertEquals(0x662E3440, withAlpha(NORD0, 0.4f))
        assertEquals(NORD0, withAlpha(0x002E3440, 1f))
    }

    private companion object {
        const val NORD0 = 0xFF2E3440.toInt()
        const val NORD5 = 0xFFE5E9F0.toInt()
        const val NORD6 = 0xFFECEFF4.toInt()
        const val BLACK = -0x1000000
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
