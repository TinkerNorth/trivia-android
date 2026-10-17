// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.SlideSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DurationsTest {
    @Test
    fun `the documented durations are 30 seconds within 5 to 300`() {
        assertEquals(SlideSeconds(30, 30), DEFAULT_PACK_SECONDS)
        assertEquals(listOf(5, 300), listOf(MIN_SLIDE_SECONDS, MAX_SLIDE_SECONDS))
        assertTrue(isValidSlideSeconds(5) && isValidSlideSeconds(300))
        assertFalse(isValidSlideSeconds(4) || isValidSlideSeconds(301))
    }
}
