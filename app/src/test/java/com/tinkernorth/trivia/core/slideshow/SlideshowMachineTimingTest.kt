// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.CancelTick
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicRestart
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicStop
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.Persist
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.Prefetch
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ScheduleTick
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ShowEnd
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ShowSlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The rules one row of SlideshowMachineTest cannot show: where a tick lands, the last slide, moving
// past either end, new durations and restored sessions.
class SlideshowMachineTimingTest {
    private val finishedShow = SlideshowState(SlideshowPhase.Finished, SLIDES, index = 5, elapsedBeforeMs = 5_000, session = SESSION)
    private val finishing = listOf(MusicStop, CancelTick, ShowEnd, Persist(snapshotAt(SessionStatus.Finished, 5, 5_000, 10, 5)))

    // ── Ticks ───────────────────────────────────────────────────────────────

    @Test
    fun `a tick at the scheduled end moves on, and the next slide starts at that end`() {
        val reduction = reduce(playingAt(2), SlideshowEvent.Tick(T0 + 45_000))
        assertEquals(playingAt(3, sinceMs = T0 + 45_000), reduction.next)
        assertEquals(listOf(ScheduleTick(T0 + 60_000), ShowSlide(3), Prefetch(3), persistPlaying(3, 45, 15)), reduction.effects)
    }

    @Test
    fun `a late tick moves on from the scheduled end, not from when it woke`() {
        val reduction = reduce(playingAt(2), SlideshowEvent.Tick(T0 + 45_750))
        assertEquals(playingAt(3, sinceMs = T0 + 45_000), reduction.next)
        assertEquals(ScheduleTick(T0 + 60_000), reduction.effects.first())
    }

    @Test
    fun `a tick a moment early only re-arms the timer for the same end`() {
        val state = playingAt(2)
        assertEquals(SlideshowReduction(state, listOf(ScheduleTick(T0 + 45_000))), reduce(state, SlideshowEvent.Tick(T0 + 44_999)))
    }

    @Test
    fun `a tick late past several slides shows only the slide that holds now`() {
        // Slide 2 ends at T0 + 45 s, slide 3 at T0 + 60 s and slide 4 at T0 + 70 s.
        val reduction = reduce(playingAt(2), SlideshowEvent.Tick(T0 + 63_000))
        assertEquals(playingAt(4, sinceMs = T0 + 60_000), reduction.next)
        assertEquals(listOf(ScheduleTick(T0 + 70_000), ShowSlide(4), Prefetch(4), persistPlaying(4, 10, 5)), reduction.effects)
    }

    @Test
    fun `the last slide running out shows the end screen and stops the music`() {
        val reduction = reduce(playingAt(5), SlideshowEvent.Tick(T0 + 5_000))
        assertEquals(finishedShow, reduction.next)
        assertEquals(finishing, reduction.effects)
    }

    @Test
    fun `a tick hours late ends the show without showing the slides it passed`() {
        val reduction = reduce(playingAt(1), SlideshowEvent.Tick(T0 + TEN_HOURS_MS))
        assertEquals(finishedShow, reduction.next)
        assertEquals(finishing, reduction.effects)
    }

    @Test
    fun `a show that starts over returns to the first slide at the scheduled end with the music from the top`() {
        val reduction = reduce(playingAt(5, endBehaviour = EndBehaviour.StartOver), SlideshowEvent.Tick(T0 + 5_200))
        assertEquals(playingAt(0, sinceMs = T0 + 5_000, endBehaviour = EndBehaviour.StartOver), reduction.next)
        assertEquals(
            listOf(MusicRestart, ScheduleTick(T0 + 35_000), ShowSlide(0), Prefetch(0), persistPlaying(0, 30, 20)),
            reduction.effects,
        )
    }

    @Test
    fun `a show that starts over and is far behind catches up one lap per tick`() {
        // One lap is 125 s. 288 laps and 60 s after T0, the show is 10 s into slide 2 of lap 288.
        val nowMs = T0 + LAPS * LAP_MS + 60_000
        val first = reduce(playingAt(0, endBehaviour = EndBehaviour.StartOver), SlideshowEvent.Tick(nowMs))
        assertEquals(playingAt(0, sinceMs = T0 + LAP_MS, endBehaviour = EndBehaviour.StartOver), first.next)
        assertEquals(ScheduleTick(T0 + LAP_MS + 30_000), first.effects[1])
        var reduction = first
        var ticks = 1
        while (reduction.next.index != 2 && ticks <= LAPS + 1) {
            reduction = reduce(reduction.next, SlideshowEvent.Tick(nowMs))
            ticks += 1
        }
        assertEquals(LAPS + 1, ticks)
        assertEquals(T0 + LAPS * LAP_MS + 50_000, reduction.next.runningSinceMs)
        assertEquals(ScheduleTick(T0 + LAPS * LAP_MS + 95_000), reduction.effects.first())
    }

    // ── Pause and resume ────────────────────────────────────────────────────

    @Test
    fun `a pause and a resume keep the time already spent in the slide`() {
        val paused = reduce(playingAt(0), SlideshowEvent.Pause(T0 + 12_000)).next
        assertEquals(12_000L, paused.elapsedBeforeMs)
        val resumed = reduce(paused, SlideshowEvent.Resume(T0 + ONE_HOUR_MS))
        assertEquals(ScheduleTick(T0 + ONE_HOUR_MS + 18_000), resumed.effects[1])
    }

    @Test
    fun `a pause after the slide ran out keeps it complete, and resuming moves on at once`() {
        val paused = reduce(playingAt(2), SlideshowEvent.Pause(T0 + 50_000)).next
        assertEquals(45_000L, paused.elapsedBeforeMs)
        val resumed = reduce(paused, SlideshowEvent.Resume(T0 + ONE_HOUR_MS))
        assertEquals(ScheduleTick(T0 + ONE_HOUR_MS), resumed.effects[1])
        val moved = reduce(resumed.next, SlideshowEvent.Tick(T0 + ONE_HOUR_MS))
        assertEquals(playingAt(3, sinceMs = T0 + ONE_HOUR_MS), moved.next)
    }

    // ── Moving past either end ──────────────────────────────────────────────

    @Test
    fun `next on the last slide ends the show, playing or paused`() {
        val playingLast = playingAt(5, sinceMs = T0 - 2_000)
        val pausedLast = SlideshowState(SlideshowPhase.Paused, SLIDES, index = 5, elapsedBeforeMs = 2_000, session = SESSION)
        for (state in listOf(playingLast, pausedLast)) {
            val reduction = reduce(state, SlideshowEvent.Next(T0))
            assertEquals(state.phase.name, finishedShow, reduction.next)
            assertEquals(state.phase.name, finishing, reduction.effects)
        }
    }

    @Test
    fun `next on the last slide of a show that starts over plays the first slide from now`() {
        val reduction = reduce(playingAt(5, endBehaviour = EndBehaviour.StartOver), SlideshowEvent.Next(T0 + 3_000))
        assertEquals(playingAt(0, sinceMs = T0 + 3_000, endBehaviour = EndBehaviour.StartOver), reduction.next)
        assertEquals(
            listOf(MusicRestart, ScheduleTick(T0 + 33_000), ShowSlide(0), Prefetch(0), persistPlaying(0, 30, 20)),
            reduction.effects,
        )
    }

    @Test
    fun `next on the last slide of a paused show that starts over waits on the first slide`() {
        val pausedLast =
            SlideshowState(
                SlideshowPhase.Paused,
                SLIDES,
                index = 5,
                elapsedBeforeMs = 2_000,
                endBehaviour = EndBehaviour.StartOver,
                session = SESSION,
            )
        val reduction = reduce(pausedLast, SlideshowEvent.Next(T0))
        assertEquals(pausedLast.copy(index = 0, elapsedBeforeMs = 0), reduction.next)
        assertEquals(listOf(ShowSlide(0), Prefetch(0), Persist(snapshotAt(SessionStatus.Paused, 0, 0, 30, 20))), reduction.effects)
    }

    @Test
    fun `previous on the first slide starts it again, playing or paused`() {
        val playing = reduce(playingAt(0), SlideshowEvent.Previous(T0 + 12_000))
        assertEquals(playingAt(0, sinceMs = T0 + 12_000), playing.next)
        assertEquals(listOf(ScheduleTick(T0 + 42_000), ShowSlide(0), Prefetch(0), persistPlaying(0, 30, 20)), playing.effects)
        val pausedFirst = SlideshowState(SlideshowPhase.Paused, SLIDES, index = 0, elapsedBeforeMs = 12_000, session = SESSION)
        val paused = reduce(pausedFirst, SlideshowEvent.Previous(T0))
        assertEquals(pausedFirst.copy(elapsedBeforeMs = 0), paused.next)
        assertEquals(listOf(ShowSlide(0), Prefetch(0), Persist(snapshotAt(SessionStatus.Paused, 0, 0, 30, 20))), paused.effects)
    }

    // ── New durations ───────────────────────────────────────────────────────

    @Test
    fun `longer slides keep the time spent in a playing slide and move its end out`() {
        val longer = SLIDES.map { it.copy(durationMs = it.durationMs * 2) }
        val reduction = reduce(playingAt(0), SlideshowEvent.DurationsChanged(longer, T0 + 12_000))
        assertEquals(playingAt(0, sinceMs = T0 + 12_000).copy(slides = longer, elapsedBeforeMs = 12_000), reduction.next)
        assertEquals(ScheduleTick(T0 + 60_000), reduction.effects.first())
    }

    @Test
    fun `shorter slides end a playing slide that already ran past its new length at once`() {
        val shorter = SLIDES.map { it.copy(durationMs = 10_000) }
        val reduction = reduce(playingAt(0), SlideshowEvent.DurationsChanged(shorter, T0 + 12_000))
        assertEquals(playingAt(0, sinceMs = T0 + 12_000).copy(slides = shorter, elapsedBeforeMs = 10_000), reduction.next)
        assertEquals(listOf(ScheduleTick(T0 + 12_000), Persist(snapshotAt(SessionStatus.Playing, 0, 10_000, 10, 10))), reduction.effects)
        val moved = reduce(reduction.next, SlideshowEvent.Tick(T0 + 12_000))
        assertEquals(playingAt(1, sinceMs = T0 + 12_000).copy(slides = shorter), moved.next)
    }

    @Test
    fun `a paused slide keeps at most its new length`() {
        val paused = SlideshowState(SlideshowPhase.Paused, SLIDES, index = 2, elapsedBeforeMs = 15_000, session = SESSION)
        val shorter = SLIDES.map { it.copy(durationMs = 10_000) }
        val reduction = reduce(paused, SlideshowEvent.DurationsChanged(shorter, T0))
        assertEquals(paused.copy(slides = shorter, elapsedBeforeMs = 10_000), reduction.next)
        assertEquals(listOf(Persist(snapshotAt(SessionStatus.Paused, 2, 10_000, 10, 10))), reduction.effects)
    }

    @Test
    fun `durations for a different show are ignored`() {
        val state = playingAt(2)
        for (slides in listOf(SLIDES.dropLast(2), SLIDES + SLIDES, emptyList())) {
            assertEquals(slides.size.toString(), SlideshowReduction(state), reduce(state, SlideshowEvent.DurationsChanged(slides, T0)))
        }
    }

    // ── Preparing and restoring ─────────────────────────────────────────────

    @Test
    fun `the end behaviour chosen while preparing carries into the show`() {
        val chosen = reduce(SlideshowState(), SlideshowEvent.EndBehaviourChanged(EndBehaviour.StartOver)).next
        val ready = reduce(chosen, SlideshowEvent.Prepared(SLIDES, SESSION)).next
        assertEquals(EndBehaviour.StartOver, ready.endBehaviour)
    }

    @Test
    fun `a show of no slides is never prepared or restored`() {
        val fresh = SlideshowState()
        assertEquals(SlideshowReduction(fresh), reduce(fresh, SlideshowEvent.Prepared(emptyList(), SESSION)))
        val kept = snapshotAt(SessionStatus.Paused, 0, 0, 30, 20)
        assertEquals(SlideshowReduction(fresh), reduce(fresh, SlideshowEvent.Restore(kept, emptyList())))
    }

    @Test
    fun `a session kept while playing comes back paused where it stood`() {
        val kept = snapshotAt(SessionStatus.Playing, 4, 6_500, 10, 5)
        val reduction = reduce(SlideshowState(), SlideshowEvent.Restore(kept, SLIDES))
        assertEquals(SlideshowState(SlideshowPhase.Paused, SLIDES, index = 4, elapsedBeforeMs = 6_500, session = SESSION), reduction.next)
        assertEquals(listOf(ShowSlide(4), Prefetch(4)), reduction.effects)
    }

    @Test
    fun `a session kept before it started comes back ready, and Start plays from where it stood`() {
        val kept = snapshotAt(SessionStatus.Ready, 2, 3_000, 45, 15)
        val restored = reduce(SlideshowState(), SlideshowEvent.Restore(kept, SLIDES))
        assertEquals(SlideshowState(SlideshowPhase.Ready, SLIDES, index = 2, elapsedBeforeMs = 3_000, session = SESSION), restored.next)
        assertEquals(listOf(Prefetch(2)), restored.effects)
        val started = reduce(restored.next, SlideshowEvent.Start(T0))
        assertEquals(ScheduleTick(T0 + 42_000), started.effects[1])
        assertEquals(ShowSlide(2), started.effects[2])
    }

    @Test
    fun `a session kept after it finished comes back to the end screen`() {
        val kept = snapshotAt(SessionStatus.Finished, 5, 5_000, 10, 5)
        val reduction = reduce(SlideshowState(), SlideshowEvent.Restore(kept, SLIDES))
        assertEquals(finishedShow, reduction.next)
        assertEquals(listOf(ShowEnd), reduction.effects)
    }

    @Test
    fun `a kept position is clamped into the show it comes back to`() {
        val cases =
            listOf(
                snapshotAt(SessionStatus.Paused, 9, 1_000, 10, 5) to (5 to 1_000L),
                snapshotAt(SessionStatus.Paused, 4, 99_999, 10, 5) to (4 to 10_000L),
                snapshotAt(SessionStatus.Paused, -3, -50, 30, 20) to (0 to 0L),
            )
        for ((kept, expected) in cases) {
            val restored = reduce(SlideshowState(), SlideshowEvent.Restore(kept, SLIDES)).next
            assertEquals(kept.toString(), expected, restored.index to restored.elapsedBeforeMs)
        }
    }

    @Test
    fun `the slide shown after a restore is always inside the show`() {
        val restored = reduce(SlideshowState(), SlideshowEvent.Restore(snapshotAt(SessionStatus.Paused, 40, 0, 30, 20), SLIDES))
        assertTrue(restored.next.index in SLIDES.indices)
        assertEquals(listOf(ShowSlide(5), Prefetch(5)), restored.effects)
    }

    // Playing slide [index] of SLIDES from [sinceMs] with nothing banked.
    private fun playingAt(
        index: Int,
        sinceMs: Long = T0,
        endBehaviour: EndBehaviour = EndBehaviour.ShowEnd,
    ) = SlideshowState(SlideshowPhase.Playing, SLIDES, index, runningSinceMs = sinceMs, endBehaviour = endBehaviour, session = SESSION)

    private fun persistPlaying(
        index: Int,
        questionSeconds: Int,
        answerSeconds: Int,
    ) = Persist(snapshotAt(SessionStatus.Playing, index, 0, questionSeconds, answerSeconds))

    private companion object {
        const val LAP_MS = 125_000L
        const val LAPS = 288
        const val ONE_HOUR_MS = 60L * 60 * 1000
        const val TEN_HOURS_MS = 10 * ONE_HOUR_MS
    }
}
