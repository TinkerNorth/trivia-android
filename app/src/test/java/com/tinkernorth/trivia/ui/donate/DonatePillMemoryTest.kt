// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Dish's reminder rule: always shown, except for a day after "Not now", and never to a monthly supporter.
class DonatePillMemoryTest {
    @Test
    fun `the reminder shows to a host who never put it off`() {
        assertTrue(donatePillShown(dismissedAtMs = 0, supporter = false, nowMs = NOW_MS))
    }

    @Test
    fun `not now keeps it away for a day, then it asks again`() {
        val putOff = NOW_MS
        assertFalse(donatePillShown(putOff, supporter = false, nowMs = putOff))
        assertFalse(donatePillShown(putOff, supporter = false, nowMs = putOff + DAY_MS - 1))
        assertTrue(donatePillShown(putOff, supporter = false, nowMs = putOff + DAY_MS))
        assertTrue(donatePillShown(putOff, supporter = false, nowMs = putOff + 3 * DAY_MS))
    }

    @Test
    fun `a monthly supporter never sees it`() {
        assertFalse(donatePillShown(dismissedAtMs = 0, supporter = true, nowMs = NOW_MS))
        assertFalse(donatePillShown(dismissedAtMs = NOW_MS - 3 * DAY_MS, supporter = true, nowMs = NOW_MS))
    }

    @Test
    fun `a day is twenty-four hours of the wall clock`() {
        assertEquals(24L * 60 * 60 * 1000, DONATE_PILL_DISMISS_WINDOW_MS)
    }

    @Test
    fun `a clock set back before the put-off keeps the reminder away until it passes the day again`() {
        assertFalse(donatePillShown(dismissedAtMs = NOW_MS, supporter = false, nowMs = NOW_MS - DAY_MS))
    }

    private companion object {
        const val NOW_MS = 1_790_000_000_000L
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
