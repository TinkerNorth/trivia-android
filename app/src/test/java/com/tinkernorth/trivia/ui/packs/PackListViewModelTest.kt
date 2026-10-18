// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import com.tinkernorth.trivia.architecture.testing.MainDispatcherRule
import com.tinkernorth.trivia.source.catalog.CatalogFetch
import com.tinkernorth.trivia.source.catalog.CatalogGateway
import com.tinkernorth.trivia.source.catalog.CatalogProblem
import com.tinkernorth.trivia.source.catalog.CatalogSource
import com.tinkernorth.trivia.source.session.CoordinatorRig
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.source.session.phase
import com.tinkernorth.trivia.source.store.DEFAULT_SERVER
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale

// The pack list over a real catalog source and session coordinator, with the server answered by hand.
@OptIn(ExperimentalCoroutinesApi::class)
class PackListViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @get:Rule val folder = TemporaryFolder()

    private val gateway = AnsweringGateway()
    private val servers = ServerStore(mapBackedPrefs().first, allowCleartext = false)

    private class Screen(
        val viewModel: PackListViewModel,
        val rig: CoordinatorRig,
        val coordinator: SessionCoordinator,
    ) {
        val content: PackListContent get() = viewModel.uiState.value.content
    }

    // A screen whose state is watched, as the Activity watches it while it is started.
    private fun TestScope.screen(language: Locale = Locale.ENGLISH): Screen {
        val rig = CoordinatorRig(this, folder.newFolder())
        val coordinator = rig.coordinator()
        val catalog = CatalogSource(servers, gateway, backgroundScope)
        val viewModel = PackListViewModel(catalog, servers, coordinator, { language })
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return Screen(viewModel, rig, coordinator)
    }

    @Test
    fun `the list loads once the screen asks, and shows the packs the server lists`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("night"), entry("space")))
            val screen = screen()
            assertEquals(PackListContent.Loading, screen.content)
            assertEquals(emptyList<String>(), gateway.requested)

            screen.viewModel.refresh()
            runCurrent()

            val ready = screen.content as PackListContent.Ready
            assertEquals(listOf("night", "space"), ready.cards.map(PackCard::id))
            assertEquals(listOf(DEFAULT_SERVER.catalogUrl), gateway.requested)
        }

    @Test
    fun `the list is in the order of the language the app is shown in`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] =
                CatalogFetch.Fresh(catalogOf(entry("english", language = "en"), entry("french", language = "fr")))
            val screen = screen(language = Locale.FRENCH)

            screen.viewModel.refresh()
            runCurrent()

            assertEquals(listOf("french", "english"), (screen.content as PackListContent.Ready).cards.map(PackCard::id))
        }

    @Test
    fun `picking a playable pack prepares it with the catalog it came from`() =
        runTest {
            val catalog = catalogOf(entry("night"), entry("space"))
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalog)
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()

            assertTrue(screen.viewModel.pick("space"))
            runCurrent()

            val request =
                screen.rig.preparations.requests
                    .single()
            assertEquals("space", request.entry.id)
            assertEquals(catalog, request.catalog)
            assertEquals(SessionPhase.Ready, screen.coordinator.phase)
        }

    @Test
    fun `a pack that cannot be played, or is not in the list, is not started`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("night"), entry("new", disabled = true)))
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()

            assertFalse(screen.viewModel.pick("new"))
            assertFalse(screen.viewModel.pick("elsewhere"))
            runCurrent()

            assertEquals(emptyList<Any>(), screen.rig.preparations.requests)
        }

    @Test
    fun `nothing starts while the list is not there`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Failed(CatalogProblem.Unreachable)
            val screen = screen()
            assertFalse(screen.viewModel.pick("night"))

            screen.viewModel.refresh()
            runCurrent()

            assertTrue(screen.content is PackListContent.Failed)
            assertFalse(screen.viewModel.pick("night"))
            assertEquals(emptyList<Any>(), screen.rig.preparations.requests)
        }

    @Test
    fun `a stale list can still be played from`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Stale(catalogOf(entry("night")), CatalogProblem.Unreachable)
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()

            assertTrue((screen.content as PackListContent.Ready).stale)
            assertTrue(screen.viewModel.pick("night"))
        }

    @Test
    fun `the default server replaces another one, and its packs load by themselves`() =
        runTest {
            servers.setAddress("https://other.example")
            val other = servers.state.value.catalogUrl
            gateway.answers[other] = CatalogFetch.Failed(CatalogProblem.NoTriviaFound)
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("night")))
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()
            assertTrue((screen.content as PackListContent.Failed).canUseDefault)

            screen.viewModel.useDefaultServer()
            runCurrent()

            assertTrue(servers.isDefault)
            assertEquals(listOf(other, DEFAULT_SERVER.catalogUrl), gateway.requested)
            assertEquals(listOf("night"), (screen.content as PackListContent.Ready).cards.map(PackCard::id))
        }

    // Answers every request at once with what [answers] holds for its URL.
    private class AnsweringGateway : CatalogGateway {
        val answers = mutableMapOf<String, CatalogFetch>()
        val requested = mutableListOf<String>()

        override suspend fun fetchCatalog(catalogUrl: String): CatalogFetch {
            requested += catalogUrl
            return checkNotNull(answers[catalogUrl]) { "nothing to answer for $catalogUrl" }
        }
    }
}
