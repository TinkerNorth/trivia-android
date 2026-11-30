// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeFonts
import com.tinkernorth.trivia.core.session.DegradeReport
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.slideshow.SlideshowPhase
import com.tinkernorth.trivia.core.slideshow.SlideshowState
import com.tinkernorth.trivia.source.session.PreparationFailure
import com.tinkernorth.trivia.source.session.PreparationProgress
import com.tinkernorth.trivia.source.session.PreparationStage
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.source.session.SessionUiModel
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PlayerUiStateTest {
    private val english = EnglishStrings()
    private val session = sessionOf(credits = listOf("Questions: the Trivia sample.", "Pictures: CC0."))
    private val slides = slidesOf(session)

    private fun UiText?.english(): String? = this?.resolve(english)

    private fun show(
        phase: SlideshowPhase,
        index: Int = 0,
        elapsedBeforeMs: Long = 0,
        runningSinceMs: Long? = null,
    ): SlideshowState = SlideshowState(phase, slides, index, elapsedBeforeMs, runningSinceMs)

    private fun model(
        phase: SessionPhase,
        show: SlideshowState = SlideshowState(),
        currentSlide: Int? = null,
        loaded: LoadedSession? = session,
        failure: PreparationFailure? = null,
    ): SessionUiModel = SessionUiModel(phase, show, loaded, loaded?.packTheme, currentSlide, failure)

    private fun ui(
        model: SessionUiModel,
        progress: PreparationProgress = PreparationProgress(),
        leave: LeaveRequest? = null,
    ): PlayerUiState = playerUiStateOf(model, progress, nowMs = T0, leave = leave)

    @Test
    fun `with nothing on there is nothing to draw but the app's own background`() {
        val state = ui(SessionUiModel())
        assertEquals(PlayerUiState(), state)
        assertEquals(SlideLook(TINKERNORTH_SLIDE_THEME), state.look)
        assertFalse(state.keepScreenOn)
    }

    @Test
    fun `a kept session being read back shows nothing yet`() {
        val state = ui(model(SessionPhase.Restoring, loaded = null))
        assertEquals(PlayerOverlay.None, state.overlay)
        assertNull(state.slide)
        assertFalse(state.keepScreenOn)
    }

    @Test
    fun `preparing shows what is happening and the count, with the screen kept on`() {
        val progress = PreparationProgress(PreparationStage.Downloading, done = 12, total = 40)
        val state = ui(model(SessionPhase.Preparing, loaded = null), progress)
        val overlay = state.overlay as PlayerOverlay.Preparing
        assertEquals("Downloading pictures and music…", overlay.step.english())
        assertEquals("12 of 40", overlay.count.english())
        assertEquals(12 to 40, overlay.done to overlay.total)
        assertNull(state.slide)
        assertTrue(state.keepScreenOn)
    }

    @Test
    fun `a session already there stays behind a new preparation, which shows no slide of it`() {
        val state = ui(model(SessionPhase.Preparing, show(SlideshowPhase.Paused, index = 2), currentSlide = 2))
        assertNull(state.slide)
        assertNull(state.countdown)
        assertEquals(PlayerOverlay.Preparing(preparingStepOf(PreparationProgress())), state.overlay)
    }

    @Test
    fun `a failed preparation shows why, offers retry where it helps and lets the screen sleep`() {
        val unreachable = ui(model(SessionPhase.Failed, loaded = null, failure = PreparationFailure.Unreachable))
        assertEquals(PlayerOverlay.Failed(failureMessageOf(PreparationFailure.Unreachable), canRetry = true), unreachable.overlay)
        assertFalse(unreachable.keepScreenOn)
        val tooNew = ui(model(SessionPhase.Failed, loaded = null, failure = PreparationFailure.NeedsNewerApp))
        assertEquals(false, (tooNew.overlay as PlayerOverlay.Failed).canRetry)
    }

    @Test
    fun `the ready card sums the show up and says what it lost, and lets the screen sleep until Start`() {
        val degraded = sessionOf(report = DegradeReport(failedPictures = 2))
        val state = ui(model(SessionPhase.Ready, show(SlideshowPhase.Ready), loaded = degraded))
        val overlay = state.overlay as PlayerOverlay.Ready
        assertEquals("Movie night · 3 questions · About 3 minutes", overlay.summary.english())
        assertEquals("Ready. 2 pictures could not be downloaded.", overlay.line.english())
        assertNull("the first slide waits for Start", state.slide)
        assertFalse(state.keepScreenOn)
    }

    @Test
    fun `a playing show draws the slide on screen with its clock and nothing over it`() {
        val playing = show(SlideshowPhase.Playing, index = 3, runningSinceMs = T0)
        val state = ui(model(SessionPhase.Playing, playing, currentSlide = 3))
        assertEquals(slideModelOf(session, slides, 3, TINKERNORTH_SLIDE_THEME), state.slide)
        assertEquals(playing, state.countdown)
        assertEquals(PlayerOverlay.None, state.overlay)
        assertTrue(state.keepScreenOn)
    }

    @Test
    fun `a paused show keeps its slide under the pause overlay and lets the screen sleep`() {
        // Question 2's answer, 10 s in: 20 s of it and the 60 s of question 3 are left.
        val paused = show(SlideshowPhase.Paused, index = 3, elapsedBeforeMs = 10_000)
        val state = ui(model(SessionPhase.Paused, paused, currentSlide = 3))
        val overlay = state.overlay as PlayerOverlay.Paused
        assertEquals("Movie night", overlay.packTitle)
        assertEquals("Question 2 of 3 · Answer · About 1 minute left", overlay.status.english())
        assertEquals("Questions: the Trivia sample. Pictures: CC0.", overlay.credits)
        assertEquals(musicCreditOf(null), overlay.music)
        assertEquals(3, state.slide?.index)
        assertEquals(paused, state.countdown)
        assertFalse(state.keepScreenOn)
    }

    @Test
    fun `a timed show reports the local movie time and its current question`() {
        val deadline = 1_800_000_000_000L
        val timed = session.copy(metadata = session.metadata.copy(movieStartsAtMs = deadline))
        val time = english.clockTime(deadline)
        val ready = ui(model(SessionPhase.Ready, show(SlideshowPhase.Ready), loaded = timed)).overlay as PlayerOverlay.Ready
        assertEquals("Movie night · Movie starts at $time", ready.summary.english())
        val paused = ui(model(SessionPhase.Paused, show(SlideshowPhase.Paused, index = 3), 3, timed)).overlay as PlayerOverlay.Paused
        assertEquals("Question 2 · Answer · Movie starts at $time", paused.status.english())
    }

    @Test
    fun `a pack without credits shows none`() {
        val plain = sessionOf()
        val state = ui(model(SessionPhase.Paused, show(SlideshowPhase.Paused), currentSlide = 0, loaded = plain))
        assertNull((state.overlay as PlayerOverlay.Paused).credits)
    }

    @Test
    fun `under the leave dialog a show that was playing stays paused with the overlay down`() {
        val paused = show(SlideshowPhase.Paused, index = 3, elapsedBeforeMs = 10_000)
        val state = ui(model(SessionPhase.Paused, paused, currentSlide = 3), leave = LeaveRequest(fromPlaying = true))
        assertEquals(PlayerOverlay.None, state.overlay)
        assertEquals(LeaveRequest(fromPlaying = true), state.leave)
        assertEquals(3, state.slide?.index)
    }

    @Test
    fun `under the leave dialog a show that was already paused keeps its overlay`() {
        val paused = show(SlideshowPhase.Paused, index = 3, elapsedBeforeMs = 10_000)
        val state = ui(model(SessionPhase.Paused, paused, currentSlide = 3), leave = LeaveRequest(fromPlaying = false))
        assertTrue(state.overlay is PlayerOverlay.Paused)
        assertEquals(LeaveRequest(fromPlaying = false), state.leave)
    }

    @Test
    fun `at the end the player shows only the background, for the end screen to take over, and lets the screen sleep`() {
        val finished = show(SlideshowPhase.Finished, index = 5, elapsedBeforeMs = 30_000)
        val state = ui(model(SessionPhase.Finished, finished, currentSlide = null))
        assertEquals(PlayerOverlay.None, state.overlay)
        assertNull(state.slide)
        assertNull(state.countdown)
        assertFalse(state.keepScreenOn)
    }

    @Test
    fun `the artboard is drawn in the session's theme with its fonts`() {
        val theme = TINKERNORTH_SLIDE_THEME.copy(id = "space", fonts = ThemeFonts(display = "https://example.com/space.ttf"))
        val themed = sessionOf(theme = theme, files = mapOf("https://example.com/space.ttf" to "space-file.ttf"))
        val state = ui(model(SessionPhase.Ready, show(SlideshowPhase.Ready), loaded = themed))
        assertEquals(theme, state.look.theme)
        assertEquals(File(FOLDER, "space-file.ttf"), state.look.displayFont)
    }

    private companion object {
        const val T0 = 1_000_000L
    }
}
