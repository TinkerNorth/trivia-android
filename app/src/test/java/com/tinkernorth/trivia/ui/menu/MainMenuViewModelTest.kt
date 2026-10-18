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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// The main menu over a real session store and coordinator, on virtual time.
@OptIn(ExperimentalCoroutinesApi::class)
class MainMenuViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val english = EnglishStrings()

    private class Menu(
        val viewModel: MainMenuViewModel,
        val rig: CoordinatorRig,
        val coordinator: SessionCoordinator,
    )

    private val Menu.line: String? get() =
        viewModel.uiState.value.resume
            ?.line
            ?.resolve(english)

    // The menu as the app opens it: with [setUp] having left a trivia kept for later, or not, and the
    // process then started again, so the kept session has to be read back from its folder.
    private fun TestScope.menu(setUp: CoordinatorRig.(SessionCoordinator) -> Unit = {}): Menu {
        val rig = CoordinatorRig(this, folder.newFolder())
        rig.setUp(rig.coordinator())
        runCurrent()
        val coordinator = rig.restarted()
        val viewModel = MainMenuViewModel(MainMenuComposer(rig.store.state, backgroundScope), coordinator)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return Menu(viewModel, rig, coordinator)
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

            assertEquals("Movie night · Question${NBSP}2${NBSP}of${NBSP}3 · Paused", menu.line)
            assertEquals(SessionPhase.None, menu.coordinator.phase)
        }

    @Test
    fun `a trivia still on its ready card is ready to start`() =
        runTest {
            val menu =
                menu {
                    it.start(NIGHT_ENTRY, NIGHT_CATALOG)
                    advance(0)
                }

            assertEquals("Movie night · Ready${NBSP}to${NBSP}start", menu.line)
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
}

// The position's words are joined by non-breaking spaces (MainMenuUiStateTest pins why).
private val NBSP = Char(0xA0)
