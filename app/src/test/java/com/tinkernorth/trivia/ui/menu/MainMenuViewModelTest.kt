// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import com.tinkernorth.trivia.architecture.testing.MainDispatcherRule
import com.tinkernorth.trivia.composer.MainMenuComposer
import com.tinkernorth.trivia.source.session.CoordinatorRig
import com.tinkernorth.trivia.source.session.NIGHT_CATALOG
import com.tinkernorth.trivia.source.session.NIGHT_ENTRY
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.source.session.phase
import com.tinkernorth.trivia.source.session.slide
import com.tinkernorth.trivia.source.store.DonatePillStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import com.tinkernorth.trivia.source.update.FakeUpdateNotices
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.resolve
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

// The main menu over a real session store and coordinator, on virtual time.
@OptIn(ExperimentalCoroutinesApi::class)
class MainMenuViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val english = EnglishStrings()

    // The wall clock the menu decides the support reminder by.
    private var clockMs = 1_790_000_000_000L

    private val updates = FakeUpdateNotices()

    private class Menu(
        val viewModel: MainMenuViewModel,
        val rig: CoordinatorRig,
        val coordinator: SessionCoordinator,
        val composer: MainMenuComposer,
        val reminder: DonatePillStore,
    )

    // Whether the same menu's ViewModel, made again as a screen made again makes it, shows the reminder by
    // the clock as it stands now.
    private fun Menu.remindsWhenMadeAgain(): Boolean {
        val again = MainMenuViewModel(composer, coordinator, reminder, updates) { clockMs }
        return again.uiState.value.supportReminder
    }

    // The menu as the app opens it: with [setUp] having left a trivia kept for later, or not, and the
    // process then started again, so the kept session has to be read back from its folder.
    private fun TestScope.menu(setUp: CoordinatorRig.(SessionCoordinator) -> Unit = {}): Menu {
        val rig = CoordinatorRig(this, folder.newFolder())
        rig.setUp(rig.coordinator())
        runCurrent()
        val coordinator = rig.restarted()
        val reminder = DonatePillStore(mapBackedPrefs().first)
        val composer = MainMenuComposer(rig.store.state, backgroundScope, reminder.state)
        val viewModel = MainMenuViewModel(composer, coordinator, reminder, updates) { clockMs }
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return Menu(viewModel, rig, coordinator, composer, reminder)
    }

    private fun CoordinatorRig.pausedAtSecondQuestion(coordinator: SessionCoordinator) {
        coordinator.start(NIGHT_ENTRY, NIGHT_CATALOG)
        advance(0)
        coordinator.startPrepared()
        coordinator.next()
        coordinator.next()
        coordinator.pause()
    }

    @Test
    fun `without a kept trivia the menu shows no Resume card`() =
        runTest {
            assertNull(
                menu()
                    .viewModel.uiState.value.resume,
            )
        }

    @Test
    fun `a kept trivia shows on the Resume card without being read back`() =
        runTest {
            val menu = menu { pausedAtSecondQuestion(it) }

            val card = checkNotNull(menu.viewModel.uiState.value.resume)
            assertEquals("Movie night", card.packTitle)
            assertEquals("Question${NBSP}2${NBSP}of${NBSP}3", card.position?.resolve(english))
            assertEquals("Paused", card.status.resolve(english))
            assertEquals(SessionPhase.None, menu.coordinator.phase)
        }

    @Test
    fun `a clock correction rechecks a paused movie and rearms its deadline`() =
        runTest {
            val menu = menu { pausedAtSecondQuestion(it) }
            val deadline = clockMs + 1_000L
            menu.rig.store.write(checkNotNull(menu.rig.stored).copy(movieStartsAtMs = deadline))
            runCurrent()
            assertFalse(checkNotNull(menu.viewModel.uiState.value.resume).canStartOver)

            clockMs -= 1_000L
            menu.viewModel.onClockChanged()
            menu.rig.advance(1_000L)
            assertFalse(checkNotNull(menu.viewModel.uiState.value.resume).canStartOver)

            clockMs = deadline
            menu.viewModel.onClockChanged()
            runCurrent()
            assertNull(menu.viewModel.uiState.value.resume)
        }

    @Test
    fun `a trivia still on its ready card is ready to start`() =
        runTest {
            val menu =
                menu {
                    it.start(NIGHT_ENTRY, NIGHT_CATALOG)
                    advance(0)
                }

            val card = checkNotNull(menu.viewModel.uiState.value.resume)
            assertEquals("Movie night", card.packTitle)
            assertNull(card.position)
            assertEquals("Ready${NBSP}to${NBSP}start", card.status.resolve(english))
        }

    @Test
    fun `Resume reads the kept trivia back and plays on from where it stood`() =
        runTest {
            val menu = menu { pausedAtSecondQuestion(it) }

            menu.viewModel.resume()
            runCurrent()

            assertEquals(SessionPhase.Playing, menu.coordinator.phase)
            assertEquals(2, menu.coordinator.slide)
        }

    @Test
    fun `Start over reads the kept trivia back and plays it from its first question`() =
        runTest {
            val menu = menu { pausedAtSecondQuestion(it) }

            menu.viewModel.startOver()
            runCurrent()

            assertEquals(SessionPhase.Playing, menu.coordinator.phase)
            assertEquals(0, menu.coordinator.slide)
        }

    @Test
    fun `Stop trivia deletes the kept trivia, and the Resume card goes`() =
        runTest {
            val menu = menu { pausedAtSecondQuestion(it) }
            val keptId = menu.rig.storedId!!

            menu.viewModel.stop()
            runCurrent()

            assertNull(menu.viewModel.uiState.value.resume)
            assertNull(menu.rig.stored)
            assertFalse(menu.rig.folderOf(keptId).exists())
        }

    @Test
    fun `not now takes the support reminder off the menu until a menu made a day later`() =
        runTest {
            val menu = menu()
            assertTrue(menu.viewModel.uiState.value.supportReminder)

            menu.viewModel.putOffSupportReminder()
            runCurrent()
            assertFalse(menu.viewModel.uiState.value.supportReminder)
            assertEquals(clockMs, menu.reminder.state.value)

            clockMs += 24L * 60 * 60 * 1000 - 1
            assertFalse(menu.remindsWhenMadeAgain())
            clockMs += 1
            assertTrue(menu.remindsWhenMadeAgain())
        }

    @Test
    fun `skip this version goes to the update notices`() =
        runTest {
            menu().viewModel.skipUpdate()

            assertEquals(1, updates.skips)
        }
}

// The position's words are joined by non-breaking spaces (MainMenuUiStateTest pins why).
private val NBSP = Char(0xA0)
