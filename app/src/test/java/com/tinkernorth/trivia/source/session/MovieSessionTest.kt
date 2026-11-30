// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.core.slideshow.slideElapsedMs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MovieSessionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = CoordinatorRig(this, File(folder.root, "sessions"))

    @Test
    fun `a short show opens directly in the player and has time for its answer`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            val deadline = rig.wallNow + 6_000
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, deadline)
            runCurrent()
            assertEquals(SessionPhase.Ready, show.phase)
            assertTrue(rig.music.calls.isEmpty())
            assertFalse(show.onHostStarted())
            assertEquals(SessionPhase.Playing, show.phase)
            assertEquals(0, show.slide)
            assertEquals(deadline, rig.stored?.movieStartsAtMs)

            // Every question in this pack sets its question twice as long as its answer.
            rig.advance(3_999)
            assertEquals(0, show.slide)
            rig.advance(1)
            assertEquals(1, show.slide)
            rig.advance(1_999)
            assertEquals(SessionPhase.Playing, show.phase)
            rig.advance(1)
            assertEquals(SessionPhase.Finished, show.phase)
            assertEquals(SessionStatus.Finished, rig.stored?.status)
            show.startOver()
            assertEquals(SessionPhase.Finished, show.phase)
            assertEquals(listOf("play", "stop"), rig.music.calls)
        }

    @Test
    fun `leaving during preparation never starts music behind another app`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            val gate = CompletableDeferred<Unit>()
            rig.preparations.behaviour = { request ->
                gate.await()
                rig.preparations.prepareNight(request)
            }
            show.onHostStarted()
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 15_000)
            runCurrent()
            show.onHostStopped()
            gate.complete(Unit)
            runCurrent()
            assertEquals(SessionPhase.Ready, show.phase)
            assertTrue(rig.music.calls.isEmpty())
            rig.advance(15_000)
            assertEquals(SessionPhase.Finished, show.phase)
            assertTrue(show.onHostStarted())
        }

    @Test
    fun `an expired download clears its retry while preserving the previous session`() =
        runTest {
            val rig = rig()
            val show = rig.ready()
            val oldId = rig.storedId
            rig.preparations.behaviour = { awaitCancellation() }
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 6_000)
            rig.advance(6_000)
            assertEquals(PreparationFailure.MovieStarted, show.state.value.failure)
            assertEquals(1, rig.preparations.cancelled)
            assertEquals(oldId, rig.storedId)
            show.cancelPreparation()
            assertEquals(SessionPhase.Ready, show.phase)
        }

    @Test
    fun `a replacement crossing the deadline during handover preserves the previous session`() =
        runTest {
            val rig = rig()
            val show = rig.ready()
            val previous = rig.storedId
            rig.preparations.behaviour = { request ->
                rig.preparations.prepareNight(request).also { rig.wallAdjustmentMs = 6_000 }
            }
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 5_000)
            runCurrent()
            assertEquals(previous, rig.storedId)
            assertEquals(PreparationFailure.MovieStarted, show.state.value.failure)
            assertFalse(rig.folderOf("session-2").exists())
        }

    @Test
    fun `resuming a kept movie show waits until the restored player is visible`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 60_000)
            runCurrent()
            show.onHostStarted()
            show.onHostStopped()
            val restored = rig.restarted()
            rig.music.calls.clear()
            restored.resume()
            runCurrent()
            assertEquals(SessionPhase.Paused, restored.phase)
            assertTrue(rig.music.calls.isEmpty())
            restored.onHostStarted()
            assertEquals(SessionPhase.Playing, restored.phase)
            assertEquals(listOf("play"), rig.music.calls)
        }

    @Test
    fun `pausing does not move the movie time and expired restoration never starts audio`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            val deadline = rig.wallNow + 20_000
            show.onHostStarted()
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, deadline)
            runCurrent()
            rig.advance(1_000)
            show.onHostStopped()
            val banked = rig.stored?.slideElapsedMs
            assertNotNull(banked)
            val restored = rig.restarted()
            restored.restoreIfNeeded()
            runCurrent()
            assertEquals(SessionPhase.Paused, restored.phase)
            assertEquals(banked, rig.stored?.slideElapsedMs)
            rig.advance(19_000)
            assertEquals(SessionPhase.Finished, restored.phase)
            val late = rig.restarted()
            rig.music.calls.clear()
            late.resume()
            runCurrent()
            assertEquals(SessionPhase.Finished, late.phase)
            assertTrue(late.onHostStarted())
            assertTrue(rig.music.calls.isEmpty())
        }

    @Test
    fun `next and back cross cycles without repeating questions or restarting music`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            show.onHostStarted()
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 3_600_000)
            runCurrent()
            rig.advance(90_000)
            assertEquals(1, rig.stored?.questionCycle)
            assertEquals(0, show.slide)
            val first =
                show.state.value.slideshow.slides
                    .first()
                    .questionIndex
            show.previous()
            val last =
                show.state.value.slideshow.slides
                    .last()
            assertNotEquals(first, last.questionIndex)
            assertEquals(SlideKind.Answer, last.kind)
            assertEquals(0, rig.stored?.questionCycle)
            assertEquals(5, show.slide)
            show.next()
            assertEquals(listOf("play"), rig.music.calls)
            val restored = rig.restarted()
            restored.restoreIfNeeded()
            runCurrent()
            val rebuilt = restored.state.value.slideshow
            assertEquals(first, rebuilt.slides[rebuilt.index].questionIndex)
            assertEquals(1, rig.stored?.questionCycle)
            restored.previous()
            assertEquals(
                last,
                restored.state.value.slideshow.slides
                    .last(),
            )
        }

    @Test
    fun `a wall clock correction changes the deadline timer and preserves elapsed slide time`() =
        runTest {
            val rig = rig()
            val show = rig.coordinator()
            show.onHostStarted()
            show.start(NIGHT_ENTRY, NIGHT_CATALOG, rig.wallNow + 60_000)
            runCurrent()
            rig.advance(1_000)
            rig.wallAdjustmentMs = -60_000
            show.onClockChanged()
            assertEquals(1_000, slideElapsedMs(show.state.value.slideshow, rig.now))
            show.pause()
            rig.advance(60_000)
            assertEquals(SessionPhase.Paused, show.phase)
            rig.wallAdjustmentMs = 60_000
            show.onClockChanged()
            assertEquals(SessionPhase.Finished, show.phase)
        }
}
