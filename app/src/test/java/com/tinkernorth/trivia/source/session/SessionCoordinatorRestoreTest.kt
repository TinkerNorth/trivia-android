// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.slideElapsedMs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// Sessions outliving the process, and sessions replacing one another: what is kept, what comes back,
// and in which order the old session's files go.
@OptIn(ExperimentalCoroutinesApi::class)
class SessionCoordinatorRestoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = CoordinatorRig(this, File(folder.root, "sessions"))

    // Plays the night session into its third slide, 3 s in, and leaves the player.
    private fun TestScope.keptAtThirdSlide(rig: CoordinatorRig) {
        val coordinator = rig.ready()
        coordinator.startPrepared()
        rig.advance(18_000)
        coordinator.onHostStopped()
        runCurrent()
    }

    // ── Coming back after the process died ──────────────────────────────────

    @Test
    fun `after the process dies, the kept session comes back paused where it stood`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            val before = rig.stored

            val coordinator = rig.restarted()
            assertEquals(SessionPhase.None, coordinator.phase)
            coordinator.restoreIfNeeded()
            assertEquals(SessionPhase.Restoring, coordinator.phase)
            runCurrent()

            val ui = coordinator.state.value
            assertEquals(SessionPhase.Paused, ui.phase)
            assertEquals(2, ui.currentSlide)
            assertEquals(3_000, slideElapsedMs(ui.slideshow, rig.now))
            assertEquals("session-1", ui.session?.metadata?.sessionId)
            assertEquals(File(rig.folderOf("session-1"), CHIME_FILE), rig.music.currentTrack)
            assertEquals(before, rig.stored)
        }

    @Test
    fun `a session that comes back plays on from its place when the host resumes`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            val coordinator = rig.restarted()
            coordinator.restoreIfNeeded()
            runCurrent()

            coordinator.resume()
            rig.advance(16_999)
            assertEquals(2, coordinator.slide)
            rig.advance(1)
            assertEquals(3, coordinator.slide)
        }

    @Test
    fun `start over from the main menu reads the kept session back and plays it from the top`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            val coordinator = rig.restarted()
            rig.music.calls.clear()

            coordinator.startOver()
            runCurrent()

            assertEquals(SessionPhase.Playing, coordinator.phase)
            assertEquals(0, coordinator.slide)
            assertEquals(listOf("restart"), rig.music.calls)
            assertEquals(SessionStatus.Playing, rig.stored?.status)
        }

    @Test
    fun `a kept session comes back with the seconds the host chose since`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            rig.preferences.value = rig.preferences.value.copy(secondsPerSlide = 60)
            val coordinator = rig.restarted()

            coordinator.restoreIfNeeded()
            runCurrent()

            assertEquals(List(6) { 60_000L }, coordinator.slideDurationsMs())
            assertEquals(3_000, slideElapsedMs(coordinator.state.value.slideshow, rig.now))
        }

    @Test
    fun `a kept session whose pack changed on the disk is dropped, folder and all`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            File(rig.folderOf("session-1"), PACK_FILE).writeText(NIGHT_PACK.replace("Movie night", "Another night"))
            val coordinator = rig.restarted()

            coordinator.restoreIfNeeded()
            runCurrent()

            assertEquals(SessionPhase.None, coordinator.phase)
            assertNull(rig.stored)
            assertFalse(rig.folderOf("session-1").exists())
        }

    @Test
    fun `stopping a kept session that was never read back deletes it`() =
        runTest {
            val rig = rig()
            keptAtThirdSlide(rig)
            val coordinator = rig.restarted()

            coordinator.stop()
            runCurrent()

            assertNull(rig.stored)
            assertFalse(rig.folderOf("session-1").exists())
            assertEquals(SessionPhase.None, coordinator.phase)
        }

    @Test
    fun `with nothing kept there is nothing to read back`() =
        runTest {
            val rig = rig()
            val coordinator = rig.coordinator()

            coordinator.restoreIfNeeded()
            runCurrent()

            assertEquals(SessionPhase.None, coordinator.phase)
        }

    // ── Replacing a session ─────────────────────────────────────────────────

    @Test
    fun `a replacement keeps the old session until the new snapshot is on the disk`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            val gate = CompletableDeferred<Unit>()
            rig.preparations.behaviour = { request ->
                gate.await()
                rig.preparations.prepareNight(request)
            }
            // What the store says, and whether the old folder is still there, each time the snapshot changes.
            val seen = mutableListOf<Pair<String?, Boolean>>()
            val snapshots = rig.store.state
            snapshots
                .onEach { seen += it?.sessionId to rig.folderOf("session-1").exists() }
                .launchIn(backgroundScope)

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()
            assertEquals(SessionPhase.Preparing, coordinator.phase)
            assertEquals("session-1", rig.storedId)
            gate.complete(Unit)
            runCurrent()

            assertEquals(SessionPhase.Ready, coordinator.phase)
            assertEquals("session-2", rig.storedId)
            assertEquals(listOf("session-1" to true, "session-2" to true), seen)
            assertFalse(rig.folderOf("session-1").exists())
            assertTrue(rig.folderOf("session-2").isDirectory)
        }

    @Test
    fun `cancellation after IO finishes discards the folder before the caller adopts it`() =
        runTest {
            val rig = rig()
            val io = StandardTestDispatcher(testScheduler)
            val caller = StandardTestDispatcher(testScheduler)
            var adopted = false
            val job =
                backgroundScope.launch(caller) {
                    handOverPreparedFolder(io, rig.files::delete) {
                        val prepared = rig.preparations.prepareNight(PreparationRequest(NIGHT_ENTRY, NIGHT_CATALOG))
                        // This dispatcher task runs before the return continuation queued by withContext.
                        caller.dispatch(coroutineContext) { coroutineContext[Job]?.cancel() }
                        prepared
                    }
                    adopted = true
                }
            runCurrent()
            assertTrue(job.isCancelled)
            assertFalse(adopted)
            assertFalse(rig.folderOf("session-1").exists())
        }

    @Test
    fun `when the new snapshot cannot reach the disk, the old session's files stay`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.failDiskWrites {
                rig.files.sweep(rig.store::keptSessionIds)
                assertTrue(rig.folderOf("session-1").isDirectory)
                assertTrue(rig.folderOf("session-2").isDirectory)
            }

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals("session-2", rig.storedId)
            rig.files.sweep(rig.store::keptSessionIds)
            assertTrue(rig.folderOf("session-1").isDirectory)
        }

    @Test
    fun `once its snapshot is kept, the new session's folder is the sweep's to judge like any other`() =
        runTest {
            val rig = rig()
            rig.ready()

            rig.files.sweep { setOf("session-1") }
            assertTrue(rig.folderOf("session-1").isDirectory)
            rig.files.sweep { emptySet() }
            assertFalse(rig.folderOf("session-1").exists())
        }

    @Test
    fun `a failure that arrives after the host gave up is not shown`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.preparations.behaviour = {
                coordinator.cancelPreparation()
                PreparationResult.Failed(PreparationFailure.Unreachable)
            }

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals(SessionPhase.Ready, coordinator.phase)
            assertNull(coordinator.state.value.failure)
        }

    @Test
    fun `a playing session waits, paused, while its replacement is prepared`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()
            rig.preparations.behaviour = { awaitCancellation() }

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals(SessionStatus.Paused, rig.stored?.status)
            assertEquals(listOf("play", "pause"), rig.music.calls)
        }

    @Test
    fun `a replacement that fails leaves the old session, which is back when the host gives up`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.preparations.behaviour = { PreparationResult.Failed(PreparationFailure.Unreachable) }

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals(SessionPhase.Failed, coordinator.phase)
            assertEquals(PreparationFailure.Unreachable, coordinator.state.value.failure)
            assertEquals("session-1", rig.storedId)
            assertTrue(rig.folderOf("session-1").isDirectory)
            coordinator.cancelPreparation()
            assertEquals(SessionPhase.Ready, coordinator.phase)
            assertEquals("session-1", coordinator.sessionId)
            assertNull(coordinator.state.value.failure)
        }

    @Test
    fun `retrying prepares the same pack again`() =
        runTest {
            val rig = rig()
            val coordinator = rig.coordinator()
            rig.preparations.behaviour = { PreparationResult.Failed(PreparationFailure.Unreachable) }
            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()
            rig.preparations.behaviour = { rig.preparations.prepareNight(it) }

            coordinator.retry()
            runCurrent()

            assertEquals(SessionPhase.Ready, coordinator.phase)
            assertEquals(2, rig.preparations.requests.size)
            assertEquals(rig.preparations.requests[0], rig.preparations.requests[1])
        }

    @Test
    fun `cancelling the first preparation leaves no session`() =
        runTest {
            val rig = rig()
            val coordinator = rig.coordinator()
            rig.preparations.behaviour = { awaitCancellation() }
            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            coordinator.cancelPreparation()
            runCurrent()

            assertEquals(SessionPhase.None, coordinator.phase)
            assertEquals(1, rig.preparations.cancelled)
            assertNull(rig.stored)
        }

    @Test
    fun `stopping while a replacement is prepared cancels it and ends the old session`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.preparations.behaviour = { awaitCancellation() }
            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            coordinator.stop()
            runCurrent()

            assertEquals(SessionPhase.None, coordinator.phase)
            assertEquals(1, rig.preparations.cancelled)
            assertNull(rig.stored)
            assertFalse(rig.folderOf("session-1").exists())
        }

    @Test
    fun `a session cancelled as its preparation finished is deleted, and the old one stays`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.preparations.behaviour = { request ->
                val made = rig.preparations.prepareNight(request)
                coordinator.cancelPreparation()
                made
            }

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals(SessionPhase.Ready, coordinator.phase)
            assertEquals("session-1", rig.storedId)
            assertFalse(rig.folderOf("session-2").exists())
            assertTrue(rig.folderOf("session-1").isDirectory)
        }
}
