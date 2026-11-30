// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** The next actual occurrence of this local clock minute, including a repeated hour after the clocks go back. */
internal fun nextMovieStart(
    now: Long,
    hour: Int,
    minute: Int,
    zone: TimeZone = TimeZone.getDefault(),
): Long {
    require(hour in 0 until HOURS_PER_DAY && minute in 0 until MINUTES_PER_HOUR)
    val clock = Calendar.getInstance(zone)
    clock.timeInMillis = minuteStart(now)
    do {
        clock.add(Calendar.MINUTE, 1)
    } while (clock.get(Calendar.HOUR_OF_DAY) != hour || clock.get(Calendar.MINUTE) != minute)
    return clock.timeInMillis
}

internal fun minuteStart(time: Long): Long = TimeUnit.MINUTES.toMillis(TimeUnit.MILLISECONDS.toMinutes(time))

internal fun isOnLocalDay(
    time: Long,
    now: Long,
    zone: TimeZone = TimeZone.getDefault(),
    daysAhead: Int = 0,
): Boolean {
    val clock = Calendar.getInstance(zone)
    clock.timeInMillis = now
    clock.add(Calendar.DAY_OF_MONTH, daysAhead)
    val year = clock.get(Calendar.YEAR)
    val day = clock.get(Calendar.DAY_OF_YEAR)
    clock.timeInMillis = time
    return clock.get(Calendar.YEAR) == year && clock.get(Calendar.DAY_OF_YEAR) == day
}

private const val HOURS_PER_DAY = 24
private const val MINUTES_PER_HOUR = 60
