// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.model.SlideSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieSlidesTest {
    @Test
    fun `each cycle uses every question before repeats and keeps its answer with it`() {
        for (size in 1..8) {
            val pool = List(size) { QuestionDurations(SlideSeconds(20, 10)) }
            var previousLast: Int? = null
            for (cycle in 0..30) {
                val slides = MovieSlides(pool, null, "movie-night", cycle)
                val pairs = slides.chunked(2)
                assertEquals(pool.indices.toSet(), pairs.map { it.first().questionIndex }.toSet())
                pairs.forEach { (question, answer) ->
                    assertEquals(SlideKind.Question, question.kind)
                    assertEquals(question.copy(kind = SlideKind.Answer, durationMs = 10_000), answer)
                }
                if (size > 1) assertNotEquals(previousLast, slides.first().questionIndex)
                previousLast = slides.last().questionIndex
            }
        }
    }

    @Test
    fun `later questions can be reconstructed in any order from the session and cycle`() {
        val pool = List(25) { QuestionDurations(SlideSeconds(20, 10)) }
        val first = MovieSlides(pool, null, "night", 5)
        val restored = MovieSlides(pool, null, "night", 5)
        for (slot in first.indices.reversed()) assertEquals(first[slot], restored[slot])
        val nextCycle = first.atCycle(6)
        assertTrue(first.indices.any { first[it].questionIndex != nextCycle[it].questionIndex })
        val anotherEvening = MovieSlides(pool, null, "matinee", 5)
        assertTrue(first.indices.any { first[it].questionIndex != anotherEvening[it].questionIndex })
    }

    @Test
    fun `an early tick keeps the final answer at its original scheduled time`() {
        val slides = MovieSlides(listOf(QuestionDurations(SlideSeconds(20, 10))), null, "night")
        val ready = SlideshowState(phase = SlideshowPhase.Ready, slides = slides, session = SESSION)
        val playing = reduce(ready, SlideshowEvent.Start(0)).fitMovieWindow(6_000, 0).next
        val early = reduce(playing, SlideshowEvent.Tick(3_000)).fitMovieWindow(3_000, 3_000)
        assertEquals(listOf(SlideshowEffect.ScheduleTick(4_000)), early.effects)
        assertEquals(playing, early.next)
    }

    @Test
    fun `opening and answering a question never reads durations of unshown questions`() {
        val accessed = mutableSetOf<Int>()
        val pool =
            object : AbstractList<QuestionDurations>() {
                override val size: Int = 100

                override fun get(index: Int): QuestionDurations {
                    accessed += index
                    return QuestionDurations(SlideSeconds(20, 10))
                }
            }
        val slides = MovieSlides(pool, null, "night")
        assertTrue(accessed.isEmpty())
        val question = slides.first().questionIndex
        val state = SlideshowState(phase = SlideshowPhase.Ready, slides = slides, session = SESSION)
        assertEquals(100, snapshotFrom(state)?.questionCount)
        assertEquals(question, slides[1].questionIndex)
        assertEquals(setOf(question), accessed)
    }
}
