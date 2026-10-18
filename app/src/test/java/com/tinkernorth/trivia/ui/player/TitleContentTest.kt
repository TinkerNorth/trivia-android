// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.slideshow.mixedUpWords
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleContentTest {
    private val english = EnglishStrings()
    private val moana =
        Question.MixedUpTitle(
            QuestionCommon("moana-title"),
            "MOANA",
            hint = "She sails across the ocean with Maui",
            scrambled = "NAMOA",
        )
    private val incredibles =
        Question.MixedUpTitle(
            QuestionCommon("incredibles-title", funFact = "The family's last name is Parr."),
            "THE INCREDIBLES",
            hint = "A family of superheroes",
            scrambled = null,
        )

    @Test
    fun `the question shows the pack's own mix when it is a fair one`() {
        val tiles = titleQuestionOf(moana).words
        assertEquals(listOf("NAMOA"), textOf(tiles))
        assertTrue(tiles.flatten().all { it.letter })
    }

    @Test
    fun `without the pack's own mix every word is mixed the same way on every showing`() {
        val words = textOf(titleQuestionOf(incredibles).words)
        assertEquals(mixedUpWords(incredibles.id, incredibles.title, scrambled = null), words)
        assertNotEquals(listOf("THE", "INCREDIBLES"), words)
        assertEquals(titleQuestionOf(incredibles), titleQuestionOf(incredibles))
    }

    @Test
    fun `digits and punctuation stay fixed, off the tiles`() {
        val wallE = titleAnswerOf(Question.MixedUpTitle(QuestionCommon("wall-e"), "WALL-E", hint = null, scrambled = null))
        assertEquals(
            listOf(Tile("W", true), Tile("A", true), Tile("L", true), Tile("L", true), Tile("-", false), Tile("E", true)),
            wallE.words.single(),
        )
        val dalmatians = titleAnswerOf(Question.MixedUpTitle(QuestionCommon("dalmatians"), "101 DALMATIANS", hint = null, scrambled = null))
        assertEquals(listOf(false, false, false), dalmatians.words.first().map { it.letter })
    }

    @Test
    fun `a letter written with a combining mark is one tile`() {
        val acute = Char(0x0301)
        val tiles =
            titleAnswerOf(
                Question.MixedUpTitle(QuestionCommon("amelie"), "AME${acute}LIE", hint = null, scrambled = null),
            ).words.single()
        assertEquals(6, tiles.size)
        assertEquals(Tile("E$acute", letter = true), tiles[2])
    }

    @Test
    fun `the hint reads as a hint, and is gone when the pack gives none`() {
        assertEquals("Hint: She sails across the ocean with Maui", titleQuestionOf(moana).hint?.resolve(english))
        assertNull(titleQuestionOf(moana.copy(hint = null)).hint)
        assertNull(titleQuestionOf(moana.copy(hint = " ")).hint)
    }

    @Test
    fun `the answer shows the title in order with its fun fact`() {
        val answer = titleAnswerOf(incredibles)
        assertEquals(listOf("THE", "INCREDIBLES"), textOf(answer.words))
        assertEquals("The family's last name is Parr.", answer.funFact)
        assertNull(titleAnswerOf(moana).funFact)
    }

    private fun textOf(words: List<List<Tile>>): List<String> = words.map { word -> word.joinToString("") { it.text } }
}
