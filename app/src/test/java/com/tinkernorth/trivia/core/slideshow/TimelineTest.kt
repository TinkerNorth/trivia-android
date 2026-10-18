// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.content.acceptedPack
import com.tinkernorth.trivia.core.model.SlideSeconds
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {
    private val pack = SlideSeconds(question = 25, answer = 20)

    // ── Durations ───────────────────────────────────────────────────────────

    @Test
    fun `a question without its own seconds takes the pack's`() {
        assertEquals(pack, slideSecondsFor(QuestionDurations(pack), overrideSeconds = null))
    }

    @Test
    fun `a question's own seconds win over the pack's, slide by slide`() {
        assertEquals(SlideSeconds(40, 20), slideSecondsFor(QuestionDurations(pack, questionSeconds = 40), overrideSeconds = null))
        assertEquals(SlideSeconds(25, 15), slideSecondsFor(QuestionDurations(pack, answerSeconds = 15), overrideSeconds = null))
    }

    @Test
    fun `the host's seconds per slide win over everything, for both slides`() {
        val question = QuestionDurations(pack, questionSeconds = 40, answerSeconds = 15)
        assertEquals(SlideSeconds(45, 45), slideSecondsFor(question, overrideSeconds = 45))
    }

    @Test
    fun `the host's seconds are clamped into 5 to 300`() {
        assertEquals(SlideSeconds(5, 5), slideSecondsFor(QuestionDurations(pack), overrideSeconds = 1))
        assertEquals(SlideSeconds(300, 300), slideSecondsFor(QuestionDurations(pack), overrideSeconds = 900))
    }

    @Test
    fun `a parsed pack lends every question its own seconds or the pack's 30`() {
        val parsed =
            acceptedPack(
                """{"id": "own", "type": "true_false", "statement": "Up is a film.", "answer": true, "questionSeconds": 40}""",
            ).model
        val defaults = SlideSeconds(30, 30)
        assertEquals(listOf(QuestionDurations(defaults), QuestionDurations(defaults, questionSeconds = 40)), questionDurationsOf(parsed))
    }

    // ── Slides ──────────────────────────────────────────────────────────────

    @Test
    fun `each question becomes its question slide then its answer slide`() {
        val questions = listOf(QuestionDurations(pack), QuestionDurations(pack, questionSeconds = 40, answerSeconds = 10))
        val expected =
            listOf(
                Slide(0, SlideKind.Question, 25_000),
                Slide(0, SlideKind.Answer, 20_000),
                Slide(1, SlideKind.Question, 40_000),
                Slide(1, SlideKind.Answer, 10_000),
            )
        assertEquals(expected, timelineFor(questions, overrideSeconds = null))
    }

    @Test
    fun `the host's seconds replace every slide's duration`() {
        val questions = listOf(QuestionDurations(pack), QuestionDurations(pack, questionSeconds = 40, answerSeconds = 10))
        val slides = timelineFor(questions, overrideSeconds = 15)
        assertEquals(listOf(15_000L, 15_000L, 15_000L, 15_000L), slides.map(Slide::durationMs))
        assertEquals(listOf(0, 0, 1, 1), slides.map(Slide::questionIndex))
    }

    @Test
    fun `a pack of no questions is a show of no slides`() {
        assertEquals(emptyList<Slide>(), timelineFor(emptyList(), overrideSeconds = 30))
    }

    @Test
    fun `a slide index names its question and its half, as the timeline lays them out`() {
        val slides = timelineFor(List(3) { QuestionDurations(pack) }, overrideSeconds = null)

        for ((index, slide) in slides.withIndex()) {
            assertEquals("slide $index", slide.questionIndex, questionIndexOfSlide(index))
            assertEquals("slide $index", slide.kind, slideKindOf(index))
        }
    }

    // ── Totals ──────────────────────────────────────────────────────────────

    @Test
    fun `sixty questions at the default 30 seconds run one hour`() {
        val slides = timelineFor(List(SIXTY) { QuestionDurations(SlideSeconds(30, 30)) }, overrideSeconds = null)
        assertEquals(120, slides.size)
        assertEquals(SIXTY, slides.questionCount())
        assertEquals(ONE_HOUR_MS, slides.totalMs())
    }

    @Test
    fun `what remains after a slide is every later slide together`() {
        val slides = timelineFor(listOf(QuestionDurations(pack), QuestionDurations(pack, questionSeconds = 40, answerSeconds = 10)), null)
        assertEquals(95_000L, slides.remainingAfter(-1))
        assertEquals(70_000L, slides.remainingAfter(0))
        assertEquals(10_000L, slides.remainingAfter(2))
        assertEquals(0L, slides.remainingAfter(3))
        assertEquals(0L, slides.remainingAfter(9))
        assertEquals(95_000L, slides.remainingAfter(-5))
    }

    private companion object {
        const val SIXTY = 60
        const val ONE_HOUR_MS = 60L * 60 * 1000
    }
}
