// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.model.Round
import com.tinkernorth.trivia.core.model.SlideSeconds
import com.tinkernorth.trivia.core.net.MAX_DOCUMENT_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContentParsingTest {
    private fun rejection(text: String): Parsed.Rejected? = parsePackText(text) as? Parsed.Rejected

    private fun rejection(bytes: ByteArray): Parsed.Rejected? = parsePack(bytes, PACK_URL, APP_JSON, false) as? Parsed.Rejected

    // ── Rejected documents ──────────────────────────────────────────────────

    @Test
    fun `a body over 2 MB is too large before it is read, and one of exactly 2 MB is read`() {
        val pack = packText(VALID_QUESTION)
        val atTheLimit = pack + " ".repeat(MAX_DOCUMENT_BYTES - pack.length)
        assertEquals(Parsed.Rejected(RejectReason.TooLarge), rejection("$atTheLimit "))
        assertNull(rejection(atTheLimit))
    }

    @Test
    fun `a body that is not a json object in utf-8 is not json`() {
        val notJson = Parsed.Rejected(RejectReason.NotJson)
        assertEquals(notJson, rejection("<!doctype html><title>404 Not Found</title>"))
        assertEquals(notJson, rejection("[$VALID_QUESTION]"))
        assertEquals(notJson, rejection(""))
        assertEquals(notJson, rejection(byteArrayOf(0x7B, 0xC3.toByte(), 0x28, 0x7D)))
        assertEquals(notJson, rejection(byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte())))
    }

    @Test
    fun `a schema version that is absent or not a number is missing`() {
        listOf("", """"schemaVersion": null,""", """"schemaVersion": "1",""", """"schemaVersion": true,""").forEach { field ->
            val text = """{$field "questions": [$VALID_QUESTION]}"""
            assertEquals(field, Parsed.Rejected(RejectReason.MissingSchemaVersion), rejection(text))
        }
    }

    @Test
    fun `a schema version other than 1 is unsupported, and only one above 1 asks for a newer app`() {
        val newer = Parsed.Rejected(RejectReason.UnsupportedSchemaVersion, needsNewerApp = true)
        val older = Parsed.Rejected(RejectReason.UnsupportedSchemaVersion, needsNewerApp = false)
        assertEquals(newer, rejection("""{"schemaVersion": 2, "questions": [$VALID_QUESTION]}"""))
        assertEquals(newer, rejection("""{"schemaVersion": 1.5, "questions": [$VALID_QUESTION]}"""))
        assertEquals(older, rejection("""{"schemaVersion": 0, "questions": [$VALID_QUESTION]}"""))
        assertNull(rejection("""{"schemaVersion": 1.0, "questions": [$VALID_QUESTION]}"""))
    }

    @Test
    fun `questions that are absent or not a list are missing`() {
        listOf(
            """{"schemaVersion": 1}""",
            """{"schemaVersion": 1, "questions": {}}""",
            """{"schemaVersion": 1, "questions": null}""",
        ).forEach { text ->
            assertEquals(text, Parsed.Rejected(RejectReason.MissingQuestions), rejection(text))
        }
    }

    @Test
    fun `a pack that keeps no question has no valid questions`() {
        assertEquals(Parsed.Rejected(RejectReason.NoValidQuestions), rejection(packText()))
        assertEquals(Parsed.Rejected(RejectReason.NoValidQuestions), rejection(packText("""{"id": "q", "type": "picture_round"}""")))
    }

    // ── The pack's own fields ───────────────────────────────────────────────

    @Test
    fun `a pack without durations shows each slide for 30 seconds`() {
        assertEquals(SlideSeconds(30, 30), acceptedPack().model.seconds)
    }

    @Test
    fun `valid durations are kept, whole decimals included, and invalid ones default to 30`() {
        assertEquals(SlideSeconds(20, 300), acceptedPack(fields = """"questionSeconds": 20.0, "answerSeconds": 300,""").model.seconds)
        val invalid = acceptedPack(fields = """"questionSeconds": 4.5, "answerSeconds": "20",""")
        assertEquals(SlideSeconds(30, 30), invalid.model.seconds)
        assertEquals(listOf("/questionSeconds", "/answerSeconds"), invalid.report.defaulted)
    }

    @Test
    fun `the pack's id, theme and audio must be slugs and its title is shortened`() {
        val title = "T".repeat(61)
        val pack = acceptedPack(fields = """"id": "Movie Night", "theme": "pumpkin", "audio": 7, "title": "$title",""")
        assertNull(pack.model.id)
        assertEquals("pumpkin", pack.model.theme)
        assertNull(pack.model.audio)
        assertEquals("T".repeat(59) + "…", pack.model.title)
        assertEquals(setOf("/id", "/audio"), pack.report.defaulted.toSet())
        assertEquals(listOf("/title"), pack.report.truncated)
    }

    @Test
    fun `credits keep 50 usable items, shortened to 200, and a null item is no item`() {
        val credits = listOf("\"Fine.\"", "\"${"c".repeat(201)}\"", "7", "\"\"", "null") + (5..51).map { "\"Credit $it.\"" }
        val pack = acceptedPack(fields = """"credits": [${credits.joinToString(",")}],""")
        assertEquals(47, pack.model.credits.size)
        assertEquals("c".repeat(199) + "…", pack.model.credits[1])
        assertEquals(setOf("/credits/2", "/credits/3"), pack.report.defaulted.toSet())
        assertEquals(setOf("/credits/1", "/credits"), pack.report.truncated.toSet())
    }

    // ── Questions ───────────────────────────────────────────────────────────

    @Test
    fun `a whole decimal answer picks its option`() {
        val question = readQuestion("""{"id": "q", "type": "multiple_choice", "prompt": "P", "options": ["A", "B"], "answer": 1.0}""")
        assertEquals(1, (question as Question.MultipleChoice).answer)
    }

    @Test
    fun `a missing or unknown round plays as standard`() {
        val unknown =
            acceptedPack(
                """{"id": "q", "type": "multiple_choice", "round": "lightning", "prompt": "P", "options": ["A", "B"], "answer": 0}""",
            )
        assertEquals(Round.Standard, (unknown.model.questions[1] as Question.MultipleChoice).round)
        assertEquals(listOf("/questions/1/round"), unknown.report.defaulted)
        val known =
            readQuestion(
                """{"id": "q", "type": "multiple_choice", "round": "who_said_it", "prompt": "P", "options": ["A", "B"], "answer": 0}""",
            )
        assertEquals(Round.WhoSaidIt, (known as Question.MultipleChoice).round)
    }

    @Test
    fun `a full line defaults to the line with its blank filled`() {
        val question = readQuestion("""{"id": "q", "type": "finish_the_line", "line": "Just keep ____.", "answer": "swimming"}""")
        assertEquals("Just keep swimming.", (question as Question.FinishTheLine).fullLine)
    }

    @Test
    fun `a pack's own tiles are kept only when they are a fair mix of the title`() {
        val fair = readQuestion("""{"id": "q", "type": "mixed_up_title", "title": "TOY STORY", "scrambled": "YOT YTROS"}""")
        assertEquals("YOT YTROS", (fair as Question.MixedUpTitle).scrambled)
        val unfair = acceptedPack("""{"id": "q", "type": "mixed_up_title", "title": "MOANA", "scrambled": "MOANA"}""")
        assertNull((unfair.model.questions[1] as Question.MixedUpTitle).scrambled)
        assertEquals(listOf("/questions/1/scrambled"), unfair.report.defaulted)
    }

    @Test
    fun `emoji pictures are used all together or not at all`() {
        val all =
            readQuestion("""{"id": "q", "type": "emoji", "emoji": "x", "images": ["a.png", "//cdn.example.com/b.png"], "answer": "A"}""")
        assertEquals(listOf("https://example.com/v1/packs/a.png", "https://cdn.example.com/b.png"), (all as Question.Emoji).images)
        val unusable =
            listOf(
                "[]",
                "[\"a.png\", \"ftp://example.com/b.png\"]",
                "[\"a.png\", 7]",
                "\"a.png\"",
                (1..9).joinToString(",", "[", "]") {
                    "\"$it.png\""
                },
            )
        unusable.forEach { images ->
            val pack = acceptedPack("""{"id": "q", "type": "emoji", "emoji": "x", "images": $images, "answer": "A"}""")
            assertEquals(images, emptyList<String>(), (pack.model.questions[1] as Question.Emoji).images)
            assertEquals(images, listOf("/questions/1/images"), pack.report.defaulted)
        }
    }

    @Test
    fun `a portrait keeps its usable urls and a focus only when x and y are in range`() {
        val portrait =
            """{"silhouette": "s.png", "cutout": "ftp://example.com/c.png", "original": "o.jpg", """ +
                """"credit": "NASA", "focus": {"x": 0.25, "y": 1}}"""
        val pack = acceptedPack("""{"id": "q", "type": "mystery_star", "name": "N", "clues": ["C"], "portrait": $portrait}""")
        val sources = (pack.model.questions[1] as Question.MysteryStar).portrait
        val expected =
            PortraitSources("https://example.com/v1/packs/s.png", null, "https://example.com/v1/packs/o.jpg", "NASA", Focus(0.25f, 1f))
        assertEquals(expected, sources)
        assertEquals(listOf("/questions/1/portrait/cutout"), pack.report.defaulted)
        listOf("{\"x\": 1.5, \"y\": 0.4}", "{\"x\": 0.5}", "{\"x\": \"0.5\", \"y\": 0.4}", "[0.5, 0.4]").forEach { focus ->
            val star = acceptedPack("""{"id": "q", "type": "mystery_star", "name": "N", "clues": ["C"], "portrait": {"focus": $focus}}""")
            assertEquals(focus, DEFAULT_FOCUS, (star.model.questions[1] as Question.MysteryStar).portrait.focus)
            assertEquals(focus, listOf("/questions/1/portrait/focus"), star.report.defaulted)
        }
    }

    @Test
    fun `a field of the wrong json type is ignored, not the question`() {
        val pack =
            acceptedPack(
                """{"id": "q", "type": "true_false", "statement": "S.", "answer": true, """ +
                    """"funFact": 5, "image": 7, "questionSeconds": "20"}""",
            )
        assertEquals(2, pack.model.questions.size)
        assertEquals(setOf("/questions/1/funFact", "/questions/1/image", "/questions/1/questionSeconds"), pack.report.defaulted.toSet())
    }

    @Test
    fun `http urls count only where cleartext is allowed`() {
        val question = """{"id": "q", "type": "true_false", "statement": "S.", "answer": true, "image": "http://example.com/x.png"}"""
        val release = parsePackText(packText(question)).accepted()
        val debug = parsePackText(packText(question), allowCleartext = true).accepted()
        assertNull(
            release.model.questions[0]
                .common.image,
        )
        assertEquals(
            "http://example.com/x.png",
            debug.model.questions[0]
                .common.image,
        )
    }
}
