// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicRestart
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.Persist
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ShowEnd
import org.junit.Assert.assertEquals
import org.junit.Test

// Whole shows in virtual time: sixty questions of two 30 s slides, driven tick by tick the way the
// SessionCoordinator drives the machine, with nothing but the scheduled times to go on.
class SlideshowMachineRunTest {
    private val show = evenSlides(SIXTY, 30)

    @Test
    fun `sixty questions finish exactly one hour after the start when every tick is on time`() {
        val run = readyRun()
        run.send(SlideshowEvent.Start(T0))
        run.playOut()
        assertEquals(SlideshowPhase.Finished, run.state.phase)
        assertEquals(slideEnds(SLIDE_COUNT), run.scheduledTicks)
        assertEquals((0 until SLIDE_COUNT).toList(), run.shownSlides())
        assertEquals(1, run.effects.count { it == ShowEnd })
    }

    @Test
    fun `late and spurious ticks still end the show exactly one hour of slides after the start`() {
        val run = readyRun()
        run.send(SlideshowEvent.Start(T0))
        var count = 0
        while (run.state.phase == SlideshowPhase.Playing && count < MAX_TICKS) {
            val dueMs = checkNotNull(run.pendingTickMs)
            if (count % SPURIOUS_EVERY == 0) run.send(SlideshowEvent.Tick(dueMs - 1_500))
            run.send(SlideshowEvent.Tick(dueMs + lateness(count)))
            count += 1
        }
        assertEquals(SlideshowPhase.Finished, run.state.phase)
        assertEquals(slideEnds(SLIDE_COUNT), run.scheduledTicks.distinct())
        assertEquals(T0 + ONE_HOUR_MS, run.scheduledTicks.last())
        assertEquals((0 until SLIDE_COUNT).toList(), run.shownSlides())
    }

    @Test
    fun `a pause in the middle adds exactly the time paused to the end of the show`() {
        val run = readyRun()
        run.send(SlideshowEvent.Start(T0))
        run.tickOnTimeUntil(index = 50)
        val slideStartMs = T0 + 50 * SLIDE_MS
        run.send(SlideshowEvent.Pause(slideStartMs + 10_000))
        assertEquals(Persist(snapshotAt(SessionStatus.Paused, 50, 10_000, 30, 30, questionCount = SIXTY)), run.effects.last())
        run.send(SlideshowEvent.Resume(slideStartMs + 10_000 + FIVE_MINUTES_MS))
        run.playOut()
        assertEquals(SlideshowPhase.Finished, run.state.phase)
        assertEquals(T0 + ONE_HOUR_MS + FIVE_MINUTES_MS, run.scheduledTicks.last())
        assertEquals((0 until SLIDE_COUNT).toList(), run.shownSlides())
    }

    @Test
    fun `a show that starts over keeps looping on the same 30 second beat`() {
        val run = readyRun(EndBehaviour.StartOver)
        run.send(SlideshowEvent.Start(T0))
        repeat(TWO_AND_A_HALF_LAPS) { count -> run.send(SlideshowEvent.Tick(checkNotNull(run.pendingTickMs) + lateness(count))) }
        assertEquals(SlideshowPhase.Playing, run.state.phase)
        assertEquals(slideEnds(TWO_AND_A_HALF_LAPS + 1), run.scheduledTicks)
        assertEquals(List(TWO_AND_A_HALF_LAPS + 1) { it % SLIDE_COUNT }, run.shownSlides())
        assertEquals(2, run.effects.count { it == MusicRestart })
    }

    @Test
    fun `new durations in the middle of a slide reshape the rest of the show without losing time`() {
        val run = readyRun()
        run.send(SlideshowEvent.Start(T0))
        run.tickOnTimeUntil(index = 10)
        // 20 s into slide 10, every slide becomes 15 s long: slide 10 is over and ends at once.
        val changedAtMs = T0 + 10 * SLIDE_MS + 20_000
        run.send(SlideshowEvent.DurationsChanged(evenSlides(SIXTY, 15), changedAtMs))
        run.playOut()
        assertEquals(SlideshowPhase.Finished, run.state.phase)
        assertEquals(changedAtMs + (SLIDE_COUNT - 11) * 15_000L, run.scheduledTicks.last())
        assertEquals((0 until SLIDE_COUNT).toList(), run.shownSlides())
    }

    private fun readyRun(endBehaviour: EndBehaviour = EndBehaviour.ShowEnd): SlideshowRun {
        val run = SlideshowRun(SlideshowState(endBehaviour = endBehaviour))
        run.send(SlideshowEvent.Prepared(show, SESSION))
        return run
    }

    // Delivers every tick when it is due until the show stops playing.
    private fun SlideshowRun.playOut() {
        var count = 0
        while (state.phase == SlideshowPhase.Playing && count < MAX_TICKS) {
            send(SlideshowEvent.Tick(checkNotNull(pendingTickMs)))
            count += 1
        }
    }

    private fun SlideshowRun.tickOnTimeUntil(index: Int) {
        repeat(MAX_TICKS) {
            if (state.index == index) return
            send(SlideshowEvent.Tick(checkNotNull(pendingTickMs)))
        }
    }

    // When the first [count] slides of a show of 30 s slides end, in order.
    private fun slideEnds(count: Int): List<Long> = (1..count).map { T0 + it * SLIDE_MS }

    // Up to 2 s late, varying from tick to tick but the same on every run.
    private fun lateness(count: Int): Long = count * 7_919L % 2_000

    private companion object {
        const val SIXTY = 60
        const val SLIDE_COUNT = 120
        const val SLIDE_MS = 30_000L
        const val ONE_HOUR_MS = 60L * 60 * 1000
        const val FIVE_MINUTES_MS = 5L * 60 * 1000
        const val TWO_AND_A_HALF_LAPS = 300
        const val SPURIOUS_EVERY = 7
        const val MAX_TICKS = 1_000
    }
}
