// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class MovieStartTimeTest {
    private val zone = TimeZone.getTimeZone("America/Toronto")

    private fun instant(text: String) = Instant.parse(text).toEpochMilli()

    @Test
    fun `a start a few seconds away is available and midnight belongs to tomorrow`() {
        val now = instant("2026-01-01T04:59:56Z")
        val midnight = nextMovieStart(now, 0, 0, zone)
        assertEquals(instant("2026-01-01T05:00:00Z"), midnight)
        assertFalse(isOnLocalDay(midnight, now, zone))
        assertTrue(isOnLocalDay(midnight + 1, midnight, zone))
    }

    @Test
    fun `a missed clock time has its next occurrence tomorrow`() {
        val now = instant("2026-11-29T18:30:01Z")
        assertEquals(instant("2026-11-30T18:30:00Z"), nextMovieStart(now, 13, 30, zone))
    }

    @Test
    fun `the skipped spring hour is available the next day`() {
        val now = instant("2026-03-08T06:45:00Z")
        val chosen = nextMovieStart(now, 2, 15, zone)
        assertEquals(instant("2026-03-09T06:15:00Z"), chosen)
        assertFalse(isOnLocalDay(chosen, now, zone))
    }

    @Test
    fun `a missed time on the eve of a spring transition can fall two dates ahead`() {
        val now = instant("2026-03-07T18:00:00Z")
        val chosen = nextMovieStart(now, 2, 15, zone)
        assertFalse(isOnLocalDay(chosen, now, zone, daysAhead = 1))
        assertTrue(isOnLocalDay(chosen, now, zone, daysAhead = 2))
    }

    @Test
    fun `a second occurrence of the fall hour is still available today`() {
        assertEquals(instant("2026-11-01T05:15:00Z"), nextMovieStart(instant("2026-11-01T05:05:03Z"), 1, 15, zone))
        val now = instant("2026-11-01T05:45:00Z")
        val chosen = nextMovieStart(now, 1, 15, zone)
        assertEquals(instant("2026-11-01T06:15:00Z"), chosen)
        assertTrue(isOnLocalDay(chosen, now, zone))
    }
}
