// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.slideshow.EndBehaviour
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import com.tinkernorth.trivia.core.slideshow.musicVolume
import com.tinkernorth.trivia.core.slideshow.slideElapsedMs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// The coordinator running the night pack on virtual time: what each command and each tick does to the
// show, the snapshot and the music. Every transition rule is the machine's and is pinned by its tests;
// this pins that the coordinator runs the effects, on schedule, with the right collaborators.
@OptIn(ExperimentalCoroutinesApi::class)
class SessionCoordinatorTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.rig() = CoordinatorRig(this, File(folder.root, "sessions"))

    @Test
    fun `optional media can arrive during a show without moving the slide or restarting playback`() =
        runTest {
            val rig = rig()
            val mediaReady = CompletableDeferred<Unit>()
            rig.preparations.behaviour = {
                val complete = rig.preparations.prepareNight(it).session
                val questions = complete.session.copy(music = null, assets = complete.session.assets.copy(music = null, files = emptyMap()))
                PreparationResult.Prepared(
                    complete.copy(session = questions, loadMedia = {
                        mediaReady.await()
                        complete
                    }),
                )
            }
            val coordinator = rig.ready()
            coordinator.startPrepared()
            coordinator.next()
            val slide = coordinator.slide
            val snapshot = rig.stored
            assertNull(rig.music.currentTrack)
            mediaReady.complete(Unit)
            runCurrent()

            assertEquals(SessionPhase.Playing, coordinator.phase)
            assertEquals(slide, coordinator.slide)
            assertEquals(snapshot, rig.stored)
            assertEquals(CHIME_FILE, rig.music.currentTrack?.name)
        }

    @Test
    fun `replacing a show cancels its outstanding media`() =
        runTest {
            val rig = rig()
            val mediaReady = CompletableDeferred<PreparedSession>()
            val mediaStopped = CompletableDeferred<Unit>()
            rig.preparations.behaviour = {
                val complete = rig.preparations.prepareNight(it).session
                PreparationResult.Prepared(
                    complete.copy(loadMedia = {
                        try {
                            mediaReady.await()
                        } finally {
                            mediaStopped.complete(Unit)
                        }
                    }),
                )
            }
            val coordinator = rig.ready()
            rig.preparations.behaviour = rig.preparations::prepareNight
            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            assertEquals(true, mediaStopped.isCompleted)
            assertEquals("session-2", coordinator.sessionId)
        }

    @Test
    fun `starting prepares the pack and waits on the ready card, its snapshot saved`() =
        runTest {
            val rig = rig()
            val coordinator = rig.coordinator()

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            val ui = coordinator.state.value
            assertEquals(SessionPhase.Ready, ui.phase)
            assertEquals("session-1", ui.session?.metadata?.sessionId)
            assertEquals(NIGHT_SLIDE_MS, ui.slideshow.slides.map { it.durationMs })
            assertEquals(SessionStatus.Ready, rig.stored?.status)
            assertEquals(listOf(PreparationRequest(NIGHT_ENTRY, NIGHT_CATALOG)), rig.preparations.requests)
        }

    @Test
    fun `ready and playback use the timing selected while preparation was suspended`() =
        runTest {
            val rig = rig()
            val resume = CompletableDeferred<Unit>()
            rig.preparations.behaviour = {
                resume.await()
                rig.preparations.prepareNight(it)
            }
            val coordinator = rig.coordinator()
            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()
            rig.preferences.value = rig.preferences.value.copy(secondsPerSlide = 15)
            runCurrent()
            resume.complete(Unit)
            runCurrent()

            val slides = coordinator.state.value.slideshow.slides
            assertEquals(90_000L, slides.sumOf { it.durationMs })
            assertEquals(15_000L, slides.first().durationMs)
            assertEquals(15, rig.stored?.questionSeconds)
            coordinator.startPrepared()
            rig.advance(15_000)
            assertEquals(1, coordinator.slide)
        }

    @Test
    fun `a ready session has its own track at its level, silent until it plays, and its first pictures decoded`() =
        runTest {
            val rig = rig()
            rig.ready()

            assertEquals(File(rig.folderOf("session-1"), CHIME_FILE), rig.music.currentTrack)
            assertEquals(musicVolume(MusicLevel.Medium, CHIME.gainDb), rig.music.currentVolume)
            assertEquals(emptyList<String>(), rig.music.calls)
            assertEquals(listOf(listOf(File(rig.folderOf("session-1"), FISH_FILE))), rig.prefetched)
        }

    @Test
    fun `a failed pack track switches to bundled music and its credit`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            val track = requireNotNull(rig.music.currentTrack)
            coordinator.startPrepared()
            rig.music.failTrack(track)
            rig.music.failTrack(track)
            runCurrent()

            assertNull(rig.music.currentTrack)
            assertNull(
                coordinator.state.value.session
                    ?.music,
            )
            assertEquals(
                true,
                coordinator.state.value.session
                    ?.assets
                    ?.report
                    ?.musicFailed,
            )
            assertEquals(SessionPhase.Playing, coordinator.phase)
        }

    @Test
    fun `the host's choices go into the preparation`() =
        runTest {
            val rig = rig()
            rig.preferences.value = rig.preferences.value.copy(secondsPerSlide = 20, slideTheme = SlideThemeChoice.TinkerNorthLight)
            val coordinator = rig.coordinator()

            coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
            runCurrent()

            val request = PreparationRequest(NIGHT_ENTRY, NIGHT_CATALOG, SlideThemeChoice.TinkerNorthLight, 20)
            assertEquals(listOf(request), rig.preparations.requests)
        }

    @Test
    fun `a playing show moves to each next slide exactly when the last one ends`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()

            coordinator.startPrepared()

            assertEquals(SessionPhase.Playing, coordinator.phase)
            assertEquals(listOf("play"), rig.music.calls)
            for ((index, durationMs) in NIGHT_SLIDE_MS.dropLast(1).withIndex()) {
                rig.advance(durationMs - 1)
                assertEquals("slide $index before its end", index, coordinator.slide)
                rig.advance(1)
                assertEquals("at the end of slide $index", index + 1, coordinator.slide)
                assertEquals(index + 1, rig.stored?.slideIndex)
            }
        }

    @Test
    fun `each slide decodes its own pictures and the next slide's ahead`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()

            rig.advance(NIGHT_SLIDE_MS[0])

            val folder = rig.folderOf("session-1")
            assertEquals(listOf(File(folder, ROCKET_FILE)), rig.prefetched.last())
        }

    @Test
    fun `the show ends on the end screen after its last slide, and the session is kept as finished`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()

            rig.advance(NIGHT_SLIDE_MS.sum())

            assertEquals(SessionPhase.Finished, coordinator.phase)
            assertNull(coordinator.slide)
            assertEquals(SessionStatus.Finished, rig.stored?.status)
            assertEquals(listOf("play", "stop"), rig.music.calls)
        }

    @Test
    fun `pausing stops the clock and the music, and resuming carries on from the same moment`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()
            rig.advance(4_000)

            coordinator.pause()
            rig.advance(60_000)

            assertEquals(SessionPhase.Paused, coordinator.phase)
            assertEquals(0, coordinator.slide)
            assertEquals(4_000, slideElapsedMs(coordinator.state.value.slideshow, rig.now))
            assertEquals(SessionStatus.Paused, rig.stored?.status)
            coordinator.resume()
            rig.advance(5_999)
            assertEquals(0, coordinator.slide)
            rig.advance(1)
            assertEquals(1, coordinator.slide)
            assertEquals(listOf("play", "pause", "play"), rig.music.calls)
        }

    @Test
    fun `losing the audio to another app pauses the show`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()

            rig.music.loseFocus()

            assertEquals(SessionPhase.Paused, coordinator.phase)
            assertEquals(listOf("play", "pause"), rig.music.calls)
        }

    @Test
    fun `the player going out of sight pauses the show and saves the exact moment`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()
            rig.advance(7_500)

            coordinator.onHostStopped()

            val snapshot = rig.stored
            assertEquals(SessionStatus.Paused, snapshot?.status)
            assertEquals(0, snapshot?.slideIndex)
            assertEquals(7_500L, snapshot?.slideElapsedMs)
        }

    @Test
    fun `next and previous step through the slides and keep playing`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()
            rig.advance(3_000)

            coordinator.next()
            assertEquals(1, coordinator.slide)
            rig.advance(4_999)
            assertEquals(1, coordinator.slide)
            coordinator.previous()
            rig.advance(9_999)

            assertEquals(0, coordinator.slide)
            assertEquals(SessionPhase.Playing, coordinator.phase)
            rig.advance(1)
            assertEquals(1, coordinator.slide)
        }

    @Test
    fun `stopping deletes the session's folder and snapshot and stops the music`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()

            coordinator.stop()
            runCurrent()

            assertEquals(SessionPhase.None, coordinator.phase)
            assertNull(coordinator.state.value.session)
            assertNull(rig.stored)
            assertFalse(rig.folderOf("session-1").exists())
            assertEquals(listOf("play", "stop"), rig.music.calls)
            rig.advance(60_000)
            assertEquals(SessionPhase.None, coordinator.phase)
        }

    // ── Settings during a show ──────────────────────────────────────────────

    @Test
    fun `new seconds per slide apply to the slide on screen and every slide after it`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            coordinator.startPrepared()
            rig.advance(4_000)

            rig.preferences.value = rig.preferences.value.copy(secondsPerSlide = 15)
            runCurrent()

            assertEquals(List(6) { 15_000L }, coordinator.slideDurationsMs())
            rig.advance(10_999)
            assertEquals(0, coordinator.slide)
            rig.advance(1)
            assertEquals(1, coordinator.slide)
            assertEquals(15, rig.stored?.answerSeconds)
        }

    @Test
    fun `when the host chose to start over, the end of the show plays it again from the top`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()
            rig.preferences.value = rig.preferences.value.copy(endBehaviour = EndBehaviour.StartOver)
            runCurrent()
            coordinator.startPrepared()

            rig.advance(NIGHT_SLIDE_MS.sum())

            assertEquals(SessionPhase.Playing, coordinator.phase)
            assertEquals(0, coordinator.slide)
            assertEquals(listOf("play", "restart"), rig.music.calls)
        }

    @Test
    fun `the music level and the track's gain set the volume`() =
        runTest {
            val rig = rig()
            rig.ready()

            rig.preferences.value = rig.preferences.value.copy(musicLevel = MusicLevel.High)
            runCurrent()

            assertEquals(musicVolume(MusicLevel.High, CHIME.gainDb), rig.music.currentVolume)
        }

    @Test
    fun `the host's slide theme replaces the pack's on screen`() =
        runTest {
            val rig = rig()
            val coordinator = rig.ready()

            rig.preferences.value = rig.preferences.value.copy(slideTheme = SlideThemeChoice.TinkerNorthLight)
            runCurrent()

            assertEquals(builtInTheme("tinkernorth-light"), coordinator.state.value.theme)
            rig.preferences.value = rig.preferences.value.copy(slideTheme = SlideThemeChoice.PackDefault)
            runCurrent()
            val ui = coordinator.state.value
            assertEquals(ui.session?.packTheme, ui.theme)
        }
}
