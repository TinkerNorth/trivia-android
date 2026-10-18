// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class LineContentTest {
    private val english = EnglishStrings()
    private val snowman =
        Question.FinishTheLine(
            QuestionCommon("frozen-snowman", funFact = "Anna sings it to her sister Elsa through a closed door.", movie = "Frozen"),
            line = "Do you want to build a ____?",
            answer = "snowman",
            fullLine = "Do you want to build a snowman?",
            speaker = "Anna",
        )

    @Test
    fun `the question shows the line with its blank, who says it and the pictogram`() {
        val picture = File("/sessions/session-1/snowflake-file.png")
        val slide = lineQuestionOf(snowman, picture)
        assertEquals("Do you want to build a ____?", slide.line)
        assertEquals("____", slide.line.substring(slide.blank!!))
        assertEquals(23..26, slide.blank)
        assertEquals("Anna, Frozen", slide.attribution?.resolve(english))
        assertEquals(picture, slide.pictogram)
    }

    @Test
    fun `the answer marks the missing word where the blank was`() {
        val slide = lineAnswerOf(snowman)
        assertEquals("Do you want to build a snowman?", slide.line)
        assertEquals("snowman", slide.line.substring(slide.answer!!))
        assertEquals(snowman.common.funFact, slide.funFact)
        assertEquals("Anna, Frozen", slide.attribution?.resolve(english))
    }

    @Test
    fun `the blank's own place counts, not the first match`() {
        val range = answerRangeOf("Just keep swimming, just keep ____.", "Just keep swimming, just keep swimming.", "swimming")
        assertEquals(30..37, range)
    }

    @Test
    fun `the line around the blank may differ in case`() {
        val full = "Ogres are like ONIONS."
        assertEquals("ONIONS", full.substring(answerRangeOf("ogres are like ____.", full, "onions")!!))
    }

    @Test
    fun `a filling longer than the answer marks the answer in it, or all of it when worded otherwise`() {
        val said = "I'll be back, she said."
        assertEquals("back", said.substring(answerRangeOf("I'll be ____.", said, "back")!!))
        val snowmen = "Do you want to build some snowmen ?"
        assertEquals("some snowmen", snowmen.substring(answerRangeOf("Do you want to build ____?", snowmen, "a snowman")!!))
    }

    @Test
    fun `a reworded full line marks the answer nearest the blank's place`() {
        val reworded = "Onions! Shrek says ogres are like onions, not cakes."
        val range = answerRangeOf("Ogres are like ____.", reworded, "onions")
        assertEquals(34..39, range)
        assertEquals("onions", reworded.substring(range!!))
    }

    @Test
    fun `nothing is marked when the full line does not hold the answer`() {
        assertNull(answerRangeOf("Ogres are like ____.", "Shrek talks about layers.", "onions"))
    }

    @Test
    fun `the attribution names the speaker and the film, or whichever is known, once when they match`() {
        assertEquals("Anna, Frozen", attributionOf("Anna", "Frozen")?.resolve(english))
        assertEquals(UiText.Verbatim("Anna"), attributionOf("Anna", null))
        assertEquals(UiText.Verbatim("Frozen"), attributionOf(null, "Frozen"))
        assertEquals(UiText.Verbatim("Shrek"), attributionOf("Shrek", "shrek"))
        assertEquals(UiText.Verbatim("Frozen"), attributionOf(" ", "Frozen"))
        assertNull(attributionOf(null, null))
    }

    @Test
    fun `a line without a blank has none to draw`() {
        assertNull(blankOf("No blank here."))
    }
}
