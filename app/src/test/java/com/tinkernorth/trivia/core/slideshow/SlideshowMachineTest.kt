// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.CancelTick
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.DeleteSession
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicPause
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicPlay
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicRestart
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.MusicStop
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.Persist
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.Prefetch
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ScheduleTick
import com.tinkernorth.trivia.core.slideshow.SlideshowEffect.ShowSlide
import org.junit.Assert.assertEquals
import org.junit.Test

// Every phase against every event: the state each pair leaves and its exact effects, in order. The
// scenario tests (SlideshowMachineTimingTest, SlideshowMachineRunTest) cover what one row cannot.
class SlideshowMachineTest {
    private val preparing = SlideshowState()
    private val ready = SlideshowState(SlideshowPhase.Ready, SLIDES, session = SESSION)

    // Slide 2 runs 45 s; with 5 s banked and running since T0 it ends at T0 + 40 s.
    private val playing =
        SlideshowState(SlideshowPhase.Playing, SLIDES, index = 2, elapsedBeforeMs = 5_000, runningSinceMs = T0, session = SESSION)
    private val paused = SlideshowState(SlideshowPhase.Paused, SLIDES, index = 2, elapsedBeforeMs = 15_000, session = SESSION)
    private val finished = SlideshowState(SlideshowPhase.Finished, SLIDES, index = 5, elapsedBeforeMs = 5_000, session = SESSION)
    private val stopped = SlideshowState(phase = SlideshowPhase.Stopped)

    // The same show with every slide twice as long.
    private val longer = SLIDES.map { it.copy(durationMs = it.durationMs * 2) }

    private val prepared = SlideshowEvent.Prepared(SLIDES, SESSION)
    private val start = SlideshowEvent.Start(NOW)
    private val tick = SlideshowEvent.Tick(NOW)
    private val pause = SlideshowEvent.Pause(NOW)
    private val resume = SlideshowEvent.Resume(NOW)
    private val next = SlideshowEvent.Next(NOW)
    private val previous = SlideshowEvent.Previous(NOW)
    private val startOver = SlideshowEvent.StartOver(NOW)
    private val restore = SlideshowEvent.Restore(snapshotAt(SessionStatus.Paused, 3, 4_000, 45, 15), SLIDES)
    private val stop = SlideshowEvent.Stop
    private val focusLost = SlideshowEvent.FocusLost(NOW)
    private val durationsChanged = SlideshowEvent.DurationsChanged(longer, NOW)
    private val endBehaviourChanged = SlideshowEvent.EndBehaviourChanged(EndBehaviour.StartOver)

    private val events =
        listOf(
            prepared,
            start,
            tick,
            pause,
            resume,
            next,
            previous,
            startOver,
            restore,
            stop,
            focusLost,
            durationsChanged,
            endBehaviourChanged,
        )

    private val stopping = listOf(MusicStop, CancelTick, DeleteSession)
    private val firstSlideFromNow =
        listOf(ScheduleTick(NOW + 30_000), ShowSlide(0), Prefetch(0), Persist(snapshotAt(SessionStatus.Playing, 0, 0, 30, 20)))

    @Test
    fun `every phase answers every event with the state and effects in the table`() {
        for (case in allCases()) {
            val reduction = reduce(case.state, case.event)
            val label = "${case.state.phase} x ${kindOf(case.event)}"
            assertEquals(label, case.next, reduction.next)
            assertEquals(label, case.effects, reduction.effects)
        }
    }

    @Test
    fun `the table holds every phase and event pair exactly once`() {
        val pairs = allCases().map { it.state.phase to kindOf(it.event) }
        val everyPair = SlideshowPhase.entries.flatMap { phase -> events.map { phase to kindOf(it) } }
        assertEquals(EVENT_KINDS, events.map(::kindOf).toSet().size)
        assertEquals(everyPair.toSet(), pairs.toSet())
        assertEquals(pairs.size, pairs.toSet().size)
    }

    private fun allCases(): List<Case> = preparingCases() + readyCases() + playingCases() + pausedCases() + finishedCases() + stoppedCases()

    private fun preparingCases(): List<Case> =
        listOf(
            Case(preparing, prepared, ready, listOf(Prefetch(0), Persist(snapshotAt(SessionStatus.Ready, 0, 0, 30, 20)))),
            Case(preparing, restore, pausedAt(3).copy(elapsedBeforeMs = 4_000), listOf(ShowSlide(3), Prefetch(3))),
            Case(preparing, stop, stopped, stopping),
            Case(preparing, endBehaviourChanged, preparing.copy(endBehaviour = EndBehaviour.StartOver)),
        ) + ignored(preparing, start, tick, pause, resume, next, previous, startOver, focusLost, durationsChanged)

    private fun readyCases(): List<Case> =
        listOf(
            Case(ready, start, playingAt(0), listOf(MusicPlay) + firstSlideFromNow),
            Case(ready, startOver, playingAt(0), listOf(MusicRestart) + firstSlideFromNow),
            Case(ready, stop, stopped, stopping),
            Case(ready, durationsChanged, ready.copy(slides = longer), listOf(Persist(snapshotAt(SessionStatus.Ready, 0, 0, 60, 40)))),
            Case(ready, endBehaviourChanged, ready.copy(endBehaviour = EndBehaviour.StartOver)),
        ) + ignored(ready, prepared, tick, pause, resume, next, previous, restore, focusLost)

    private fun playingCases(): List<Case> {
        val pausing = listOf(MusicPause, CancelTick, Persist(snapshotAt(SessionStatus.Paused, 2, 15_000, 45, 15)))
        val longerFromNow = playing.copy(slides = longer, elapsedBeforeMs = 15_000, runningSinceMs = NOW)
        return listOf(
            Case(playing, tick, playing, listOf(ScheduleTick(T0 + 40_000))),
            Case(playing, pause, paused, pausing),
            Case(playing, focusLost, paused, pausing),
            Case(playing, next, playingAt(3), listOf(ScheduleTick(NOW + 15_000), ShowSlide(3), Prefetch(3), playingSnapshot(3, 45, 15))),
            Case(
                playing,
                previous,
                playingAt(1),
                listOf(ScheduleTick(NOW + 20_000), ShowSlide(1), Prefetch(1), playingSnapshot(1, 30, 20)),
            ),
            Case(playing, startOver, playingAt(0), listOf(MusicRestart) + firstSlideFromNow),
            Case(playing, stop, stopped, stopping),
            Case(
                playing,
                durationsChanged,
                longerFromNow,
                listOf(ScheduleTick(NOW + 75_000), Persist(snapshotAt(SessionStatus.Playing, 2, 15_000, 90, 30))),
            ),
            Case(playing, endBehaviourChanged, playing.copy(endBehaviour = EndBehaviour.StartOver)),
        ) + ignored(playing, prepared, start, resume, restore)
    }

    private fun pausedCases(): List<Case> {
        val resumed = paused.copy(phase = SlideshowPhase.Playing, runningSinceMs = NOW)
        return listOf(
            Case(
                paused,
                resume,
                resumed,
                listOf(MusicPlay, ScheduleTick(NOW + 30_000), Persist(snapshotAt(SessionStatus.Playing, 2, 15_000, 45, 15))),
            ),
            Case(paused, next, pausedAt(3), listOf(ShowSlide(3), Prefetch(3), Persist(snapshotAt(SessionStatus.Paused, 3, 0, 45, 15)))),
            Case(paused, previous, pausedAt(1), listOf(ShowSlide(1), Prefetch(1), Persist(snapshotAt(SessionStatus.Paused, 1, 0, 30, 20)))),
            Case(paused, startOver, playingAt(0), listOf(MusicRestart) + firstSlideFromNow),
            Case(paused, stop, stopped, stopping),
            Case(
                paused,
                durationsChanged,
                paused.copy(slides = longer),
                listOf(Persist(snapshotAt(SessionStatus.Paused, 2, 15_000, 90, 30))),
            ),
            Case(paused, endBehaviourChanged, paused.copy(endBehaviour = EndBehaviour.StartOver)),
        ) + ignored(paused, prepared, start, tick, pause, restore, focusLost)
    }

    private fun finishedCases(): List<Case> =
        listOf(
            Case(finished, startOver, playingAt(0), listOf(MusicRestart) + firstSlideFromNow),
            Case(finished, stop, stopped, stopping),
            Case(
                finished,
                durationsChanged,
                finished.copy(slides = longer),
                listOf(Persist(snapshotAt(SessionStatus.Finished, 5, 5_000, 20, 10))),
            ),
            Case(finished, endBehaviourChanged, finished.copy(endBehaviour = EndBehaviour.StartOver)),
        ) + ignored(finished, prepared, start, tick, pause, resume, next, previous, restore, focusLost)

    private fun stoppedCases(): List<Case> = ignored(stopped, *events.toTypedArray())

    private fun playingAt(index: Int) =
        SlideshowState(SlideshowPhase.Playing, SLIDES, index = index, runningSinceMs = NOW, session = SESSION)

    private fun pausedAt(index: Int) = SlideshowState(SlideshowPhase.Paused, SLIDES, index = index, session = SESSION)

    private fun playingSnapshot(
        index: Int,
        questionSeconds: Int,
        answerSeconds: Int,
    ) = Persist(snapshotAt(SessionStatus.Playing, index, 0, questionSeconds, answerSeconds))

    private fun ignored(
        state: SlideshowState,
        vararg events: SlideshowEvent,
    ): List<Case> = events.map { Case(state, it, state) }

    // Exhaustive, so a new kind of event does not compile until the table answers it in every phase.
    private fun kindOf(event: SlideshowEvent): String =
        when (event) {
            is SlideshowEvent.Prepared -> "Prepared"
            is SlideshowEvent.Start -> "Start"
            is SlideshowEvent.Tick -> "Tick"
            is SlideshowEvent.Pause -> "Pause"
            is SlideshowEvent.Resume -> "Resume"
            is SlideshowEvent.Next -> "Next"
            is SlideshowEvent.Previous -> "Previous"
            is SlideshowEvent.StartOver -> "StartOver"
            is SlideshowEvent.Restore -> "Restore"
            SlideshowEvent.Stop -> "Stop"
            is SlideshowEvent.FocusLost -> "FocusLost"
            is SlideshowEvent.DurationsChanged -> "DurationsChanged"
            is SlideshowEvent.EndBehaviourChanged -> "EndBehaviourChanged"
        }

    private class Case(
        val state: SlideshowState,
        val event: SlideshowEvent,
        val next: SlideshowState,
        val effects: List<SlideshowEffect> = emptyList(),
    )

    private companion object {
        // Ten seconds after T0: 15 s into the playing fixture's slide, 25 s before its end.
        const val NOW = T0 + 10_000
        const val EVENT_KINDS = 13
    }
}
