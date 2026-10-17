// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.model.SlideSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DurationsTest {
    private val pack = SlideSeconds(question = 25, answer = 20)

    @Test
    fun `the documented durations are 30 seconds within 5 to 300`() {
        assertEquals(SlideSeconds(30, 30), DEFAULT_PACK_SECONDS)
        assertEquals(listOf(5, 300), listOf(MIN_SLIDE_SECONDS, MAX_SLIDE_SECONDS))
        assertTrue(isValidSlideSeconds(5) && isValidSlideSeconds(300))
        assertFalse(isValidSlideSeconds(4) || isValidSlideSeconds(301))
    }

    @Test
    fun `a question without its own seconds takes the pack's`() {
        assertEquals(pack, slideSecondsFor(pack, QuestionCommon("q"), overrideSeconds = null))
    }

    @Test
    fun `a question's own seconds win over the pack's, slide by slide`() {
        assertEquals(SlideSeconds(40, 20), slideSecondsFor(pack, QuestionCommon("q", questionSeconds = 40), overrideSeconds = null))
        assertEquals(SlideSeconds(25, 15), slideSecondsFor(pack, QuestionCommon("q", answerSeconds = 15), overrideSeconds = null))
    }

    @Test
    fun `the host's seconds per slide win over everything, for both slides`() {
        val question = QuestionCommon("q", questionSeconds = 40, answerSeconds = 15)
        assertEquals(SlideSeconds(45, 45), slideSecondsFor(pack, question, overrideSeconds = 45))
    }

    @Test
    fun `the host's seconds are clamped into 5 to 300`() {
        assertEquals(SlideSeconds(5, 5), slideSecondsFor(pack, QuestionCommon("q"), overrideSeconds = 1))
        assertEquals(SlideSeconds(300, 300), slideSecondsFor(pack, QuestionCommon("q"), overrideSeconds = 900))
    }
}
