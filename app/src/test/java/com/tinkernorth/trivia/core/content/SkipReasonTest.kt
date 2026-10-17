// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.SkippedItem
import org.junit.Assert.assertEquals
import org.junit.Test

/** One case per SkipReason a question can earn (docs/api.md, "Skipped items"), each beside a valid question. */
class SkipReasonTest {
    private fun skipsOf(vararg questions: String): List<SkippedItem> = acceptedPack(*questions).report.skipped

    private fun assertSkipped(
        reason: SkipReason,
        question: String,
    ) {
        assertEquals(question, listOf(reason), skipsOf(question).map { it.reason })
    }

    @Test
    fun `an unknown or differently cased type is UnknownType`() {
        assertSkipped(SkipReason.UnknownType, """{"id": "q", "type": "picture_round", "picture": "castle.png"}""")
        assertSkipped(SkipReason.UnknownType, """{"id": "q", "type": "True_False", "statement": "S.", "answer": true}""")
    }

    @Test
    fun `a required field that is absent, null or empty is MissingField`() {
        assertSkipped(SkipReason.MissingField, """{"type": "true_false", "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.MissingField, """{"id": "q", "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.MissingField, """{"id": "q", "type": "true_false", "statement": null, "answer": true}""")
        assertSkipped(SkipReason.MissingField, """{"id": "q", "type": "emoji", "emoji": "x", "answer": ""}""")
        assertSkipped(SkipReason.MissingField, """{"id": "q", "type": "mystery_star", "name": "N", "clues": ["", "A clue."]}""")
        assertSkipped(
            SkipReason.MissingField,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": [null, "B"], "answer": 1}""",
        )
        assertSkipped(SkipReason.MissingField, """{"id": "q", "type": "mixed_up_title", "title": "   "}""")
    }

    @Test
    fun `a required field of another json type is WrongFieldType`() {
        assertSkipped(SkipReason.WrongFieldType, """"not an object"""")
        assertSkipped(SkipReason.WrongFieldType, """{"id": 7, "type": "true_false", "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.WrongFieldType, """{"id": "q", "type": 2, "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.WrongFieldType, """{"id": "q", "type": "true_false", "statement": "S.", "answer": "true"}""")
        assertSkipped(
            SkipReason.WrongFieldType,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": 1.5}""",
        )
        assertSkipped(
            SkipReason.WrongFieldType,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": "1"}""",
        )
        assertSkipped(
            SkipReason.WrongFieldType,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": "A, B", "answer": 0}""",
        )
        assertSkipped(SkipReason.WrongFieldType, """{"id": "q", "type": "mystery_star", "name": "N", "clues": ["A clue.", 3]}""")
        assertSkipped(SkipReason.WrongFieldType, """{"id": "q", "type": "finish_the_line", "line": 42, "answer": "x"}""")
    }

    @Test
    fun `an id outside its pattern is InvalidId`() {
        assertSkipped(SkipReason.InvalidId, """{"id": "q 5", "type": "true_false", "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.InvalidId, """{"id": "q6-ü", "type": "true_false", "statement": "S.", "answer": true}""")
        assertSkipped(SkipReason.InvalidId, """{"id": "${"q".repeat(65)}", "type": "true_false", "statement": "S.", "answer": true}""")
    }

    @Test
    fun `a later copy of a kept id is DuplicateId, while a skipped copy claims nothing`() {
        val skips =
            skipsOf(
                """{"id": "ok", "type": "true_false", "statement": "Again.", "answer": false}""",
                """{"id": "q2", "type": "picture_round"}""",
                """{"id": "q2", "type": "true_false", "statement": "Kept.", "answer": true}""",
            )
        assertEquals(
            listOf(SkippedItem("/questions/1", "ok", SkipReason.DuplicateId), SkippedItem("/questions/2", "q2", SkipReason.UnknownType)),
            skips,
        )
    }

    @Test
    fun `an answer outside the options is AnswerOutOfRange`() {
        assertSkipped(
            SkipReason.AnswerOutOfRange,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": 2}""",
        )
        assertSkipped(
            SkipReason.AnswerOutOfRange,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": -1}""",
        )
        assertSkipped(
            SkipReason.AnswerOutOfRange,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": 1e30}""",
        )
    }

    @Test
    fun `fewer than 2 or more than 4 options is OptionCount`() {
        assertSkipped(SkipReason.OptionCount, """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A"], "answer": 0}""")
        assertSkipped(SkipReason.OptionCount, """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": [], "answer": 0}""")
        assertSkipped(
            SkipReason.OptionCount,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B", "C", "D", "E"], "answer": 0}""",
        )
    }

    @Test
    fun `the same option twice is DuplicateOptions, while options differing in case are not`() {
        assertSkipped(
            SkipReason.DuplicateOptions,
            """{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["Paris", "Rome", "Paris"], "answer": 0}""",
        )
        assertEquals(
            emptyList<SkippedItem>(),
            skipsOf("""{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["Paris", "paris"], "answer": 0}"""),
        )
    }

    @Test
    fun `a line without exactly one blank of four underscores is BlankCount`() {
        val lines = listOf("No blank.", "____ and ____", "Too long: _____", "Too short: ___", "An under_score and ____")
        lines.forEach { line ->
            assertSkipped(SkipReason.BlankCount, """{"id": "q", "type": "finish_the_line", "line": "$line", "answer": "x"}""")
        }
    }

    @Test
    fun `required text over its limit is TooLong, counting code points`() {
        assertSkipped(SkipReason.TooLong, """{"id": "q", "type": "true_false", "statement": "${"s".repeat(201)}", "answer": true}""")
        assertSkipped(SkipReason.TooLong, """{"id": "q", "type": "emoji", "emoji": "${"🎬".repeat(65)}", "answer": "A"}""")
        assertSkipped(SkipReason.TooLong, """{"id": "q", "type": "mixed_up_title", "title": "ONE TWO THREE FOUR FIVE SIX"}""")
        assertSkipped(SkipReason.TooLong, """{"id": "q", "type": "mixed_up_title", "title": "${"A".repeat(33)}"}""")
        assertEquals(emptyList<SkippedItem>(), skipsOf("""{"id": "q", "type": "emoji", "emoji": "${"🎬".repeat(64)}", "answer": "A"}"""))
        assertEquals(
            emptyList<SkippedItem>(),
            skipsOf("""{"id": "q", "type": "mixed_up_title", "title": "  ${"A".repeat(16)}   ${"B".repeat(16)} "}"""),
        )
    }

    @Test
    fun `more than 3 clues, or a question past the 500th, is TooManyItems`() {
        assertSkipped(SkipReason.TooManyItems, """{"id": "q", "type": "mystery_star", "name": "N", "clues": ["1", "2", "3", "4"]}""")
        val questions = (1..501).map { """{"id": "q$it", "type": "true_false", "statement": "S.", "answer": true}""" }
        val skips = parsePackText(packText(*questions.toTypedArray())).accepted().report.skipped
        assertEquals(listOf(SkippedItem("/questions/500", "q501", SkipReason.TooManyItems)), skips)
    }

    @Test
    fun `a mystery star without clues is TooFewItems`() {
        assertSkipped(SkipReason.TooFewItems, """{"id": "q", "type": "mystery_star", "name": "N", "clues": []}""")
    }
}
