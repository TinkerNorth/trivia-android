// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.AudioTrackDto
import com.tinkernorth.trivia.core.model.CatalogDto
import com.tinkernorth.trivia.core.model.MultipleChoiceDto
import com.tinkernorth.trivia.core.model.MysteryStarDto
import com.tinkernorth.trivia.core.model.PackDto
import com.tinkernorth.trivia.core.model.PackEntryDto
import com.tinkernorth.trivia.core.model.ThemeDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldScreeningTest {
    private fun screen(
        text: String,
        defaulted: MutableList<String> = mutableListOf(),
    ): JsonObject = screenFields(checkNotNull(readStrictJson(text)).jsonObject, MultipleChoiceDto.serializer().descriptor, "/q", defaulted)

    @Test
    fun `the gate knows the json type of every dto field`() {
        val dtos =
            listOf(
                CatalogDto.serializer(),
                PackEntryDto.serializer(),
                AudioTrackDto.serializer(),
                PackDto.serializer(),
                ThemeDto.serializer(),
            ) +
                QuestionType.entries.map { it.dto }
        dtos.forEach { dto -> assertTrue(dto.descriptor.serialName, isScreenable(dto.descriptor)) }
    }

    @Test
    fun `text, numbers and booleans never stand in for one another`() {
        val defaulted = mutableListOf<String>()
        val screened = screen("""{"prompt": 5, "answer": "1", "questionSeconds": true, "funFact": "Fine."}""", defaulted)
        assertEquals(setOf("funFact"), screened.keys)
        assertEquals(listOf("/q/answer", "/q/prompt", "/q/questionSeconds"), defaulted.sorted())
    }

    @Test
    fun `whole decimals become ints and fractions are refused`() {
        val defaulted = mutableListOf<String>()
        val screened = screen("""{"answer": 1.0, "questionSeconds": 1e2, "answerSeconds": 4.5}""", defaulted)
        assertEquals(JsonPrimitive(1), screened["answer"])
        assertEquals(JsonPrimitive(100), screened["questionSeconds"])
        assertEquals(listOf("/q/answerSeconds"), defaulted)
    }

    @Test
    fun `whole numbers far outside an int saturate instead of failing`() {
        assertEquals(JsonPrimitive(Int.MAX_VALUE), screen("""{"answer": 1e400}""")["answer"])
        assertEquals(JsonPrimitive(Int.MIN_VALUE), screen("""{"answer": -99999999999}""")["answer"])
    }

    @Test
    fun `a list of text holding anything else is refused whole, null and unknown fields are left out`() {
        val defaulted = mutableListOf<String>()
        val screened = screen("""{"options": ["A", 2], "round": null, "colour": "red"}""", defaulted)
        assertEquals(emptySet<String>(), screened.keys)
        assertEquals(listOf("/q/options"), defaulted)
    }

    @Test
    fun `nested objects are screened field by field under their own path`() {
        val defaulted = mutableListOf<String>()
        val star = """{"portrait": {"cutout": 5, "credit": "NASA", "focus": "centre"}}"""
        val screened = screenFields(checkNotNull(readStrictJson(star)).jsonObject, MysteryStarDto.serializer().descriptor, "/q", defaulted)
        assertEquals(setOf("credit", "focus"), screened.getValue("portrait").jsonObject.keys)
        assertEquals(listOf("/q/portrait/cutout"), defaulted)
    }
}
