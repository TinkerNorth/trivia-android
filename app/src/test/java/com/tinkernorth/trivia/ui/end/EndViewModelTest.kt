// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.end

import com.tinkernorth.trivia.architecture.testing.MainDispatcherRule
import com.tinkernorth.trivia.source.session.CoordinatorRig
import com.tinkernorth.trivia.source.session.NIGHT_CATALOG
import com.tinkernorth.trivia.source.session.NIGHT_ENTRY
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.source.session.phase
import com.tinkernorth.trivia.source.session.slide
import com.tinkernorth.trivia.source.store.DonatePillStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import com.tinkernorth.trivia.source.support.SupporterStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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

// The end screen over a real session store and coordinator, on virtual time.
@OptIn(ExperimentalCoroutinesApi::class)
class EndViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val supporter = MutableStateFlow(false)
    private val supporterStatus =
        object : SupporterStatus {
            override val active = supporter
        }

    private class End(
        val viewModel: EndViewModel,
        val rig: CoordinatorRig,
        val coordinator: SessionCoordinator,
        val reminder: DonatePillStore,
    )

    // A night trivia played past its last slide, with the end screen over it.
    private fun TestScope.end(): End {
        val rig = CoordinatorRig(this, folder.newFolder())
        val coordinator = rig.coordinator()
        coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
        rig.advance(0)
        coordinator.startPrepared()
        repeat(SLIDES) { coordinator.next() }
        runCurrent()
        val reminder = DonatePillStore(mapBackedPrefs().first)
        val viewModel = EndViewModel(coordinator, reminder, supporterStatus) { NOW_MS }
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return End(viewModel, rig, coordinator, reminder)
    }

    @Test
    fun `a finished trivia's end shows its pack and the reminder`() =
        runTest {
            val end = end()

            assertEquals(SessionPhase.Finished, end.viewModel.uiState.value.phase)
            assertTrue(end.viewModel.uiState.value.title != null)
            assertTrue(end.viewModel.uiState.value.supportReminder)
        }

    @Test
    fun `play again plays the trivia from its first question`() =
        runTest {
            val end = end()

            end.viewModel.playAgain()
            runCurrent()

            assertEquals(SessionPhase.Playing, end.coordinator.phase)
            assertEquals(0, end.coordinator.slide)
        }

    @Test
    fun `main menu ends the trivia and its session goes`() =
        runTest {
            val end = end()
            val sessionId = end.rig.storedId!!

            end.viewModel.mainMenu()
            runCurrent()

            assertEquals(SessionPhase.None, end.viewModel.uiState.value.phase)
            assertNull(end.rig.stored)
            assertFalse(end.rig.folderOf(sessionId).exists())
        }

    @Test
    fun `not now puts the reminder away, and a monthly plan keeps it away`() =
        runTest {
            val end = end()

            end.viewModel.putOffSupportReminder()
            runCurrent()
            assertFalse(end.viewModel.uiState.value.supportReminder)
            assertEquals(NOW_MS, end.reminder.state.value)

            val other = end()
            supporter.value = true
            runCurrent()
            assertFalse(other.viewModel.uiState.value.supportReminder)
        }

    private companion object {
        const val NOW_MS = 1_790_000_000_000L

        // The night pack's three questions, each a question slide and an answer slide.
        const val SLIDES = 6
    }
}
