// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

/**
 * One pass through a movie-night pack. Each draw removes a question from the available pool, as the
 * player needs it. Back, process restoration and a change of pace replay the same draws from the
 * session ID and cycle; the snapshot never needs to grow with the length of the evening.
 */
class MovieSlides(
    private val questions: List<QuestionDurations>,
    private val overrideSeconds: Int?,
    private val sessionId: String,
    val cycle: Int = 0,
) : AbstractList<Slide>() {
    private val pool = IntArray(questions.size) { it }
    private val draws = SplitMix64(fnv1a64("draw:$sessionId:$cycle"))
    private var drawn = 0

    override val size: Int get() = questions.size * SLIDES_PER_QUESTION

    override fun get(index: Int): Slide {
        if (index !in indices) throw IndexOutOfBoundsException(index.toString())
        val question = questionAt(questionIndexOfSlide(index))
        val seconds = slideSecondsFor(questions[question], overrideSeconds)
        val kind = slideKindOf(index)
        return Slide(question, kind, (if (kind == SlideKind.Question) seconds.question else seconds.answer) * MS_PER_SECOND)
    }

    fun atCycle(number: Int): MovieSlides = MovieSlides(questions, overrideSeconds, sessionId, number)

    // One Fisher-Yates draw at a time. Once drawn, a question's position never changes.
    @Synchronized
    private fun questionAt(position: Int): Int {
        while (drawn <= position && drawn < pool.lastIndex) {
            val pick =
                when {
                    drawn == 0 -> firstQuestion(cycle)
                    // When only two are left, draw the next cycle's opening question now if it is
                    // among them. The last answer then never meets the very same question again.
                    drawn == pool.lastIndex - 1 && pool.last() == firstQuestion(cycle + 1) -> pool.lastIndex
                    drawn == pool.lastIndex - 1 && pool[drawn] == firstQuestion(cycle + 1) -> drawn
                    else -> drawn + draws.nextBelow(pool.size - drawn)
                }
            swap(drawn, pick)
            drawn++
        }
        return pool[position]
    }

    private fun firstQuestion(number: Int): Int {
        val seedCycle = if (pool.size == 2) 0 else number
        return SplitMix64(fnv1a64("first:$sessionId:$seedCycle")).nextBelow(pool.size)
    }

    private fun swap(
        first: Int,
        second: Int,
    ) {
        val value = pool[first]
        pool[first] = pool[second]
        pool[second] = value
    }
}
