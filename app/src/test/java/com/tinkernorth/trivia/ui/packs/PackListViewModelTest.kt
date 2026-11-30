// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import com.tinkernorth.trivia.architecture.testing.MainDispatcherRule
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.source.catalog.CatalogFetch
import com.tinkernorth.trivia.source.catalog.CatalogGateway
import com.tinkernorth.trivia.source.catalog.CatalogProblem
import com.tinkernorth.trivia.source.catalog.CatalogSource
import com.tinkernorth.trivia.source.session.CoordinatorRig
import com.tinkernorth.trivia.source.session.NIGHT_ENTRY
import com.tinkernorth.trivia.source.session.SavedPackQuality
import com.tinkernorth.trivia.source.session.SavedPackStore
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.source.session.phase
import com.tinkernorth.trivia.source.store.DEFAULT_SERVER
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    // A screen whose state is watched, as the Activity watches it while it is started. With [kept], the
    // night pack's trivia waits on its ready card, kept for later.
    private fun TestScope.screen(
        language: Locale = Locale.ENGLISH,
        kept: Boolean = false,
        saved: Map<String, SavedPackQuality> = emptyMap(),
        entries: List<PackEntry> = emptyList(),
    ): Screen {
        val rig = CoordinatorRig(this, folder.newFolder())
        val coordinator = if (kept) rig.ready() else rig.coordinator()
        val catalog = CatalogSource(servers, gateway, backgroundScope)
        val viewModel =
            PackListViewModel(
                catalog,
                servers,
                rig.store,
                coordinator,
                { language },
                MutableStateFlow(saved),
                MutableStateFlow(mapOf(servers.state.value.catalogUrl to entries)),
                { rig.now },
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return Screen(viewModel, rig, coordinator)
    }

    private fun Screen.show(id: String) = ShowRequest(id, servers.state.value.catalogUrl, rig.now + 60_000)

    private fun Screen.start(id: String) = viewModel.start(show(id))

    @Test
    fun `bundled questions are immediately playable before any catalog request`() =
        runTest {
            val screen = screen()
            assertEquals(
                listOf(STARTER_ID),
                screen.viewModel.uiState.value.cards
                    .map(PackCard::id),
            )
            assertEquals(StartResult.Started, screen.start(STARTER_ID))
            assertTrue(gateway.requested.isEmpty())
        }

    @Test
    fun `a local copy survives a missing server list and is scoped to that server`() =
        runTest {
            val pack = entry("local")
            val key = SavedPackStore.key(DEFAULT_SERVER.catalogUrl, pack)
            val screen = screen(saved = mapOf(key to SavedPackQuality.Prepared), entries = listOf(pack))
            val savedRow =
                screen.viewModel.uiState.value.savedOnly
                    .single()
            assertEquals(StartResult.Started, screen.start(savedRow.id))
            runCurrent()
            assertEquals(
                pack,
                screen.rig.preparations.requests
                    .single()
                    .entry,
            )
            assertTrue(
                screen.rig.preparations.requests
                    .single()
                    .catalog.fromDisk,
            )
            servers.setAddress("https://other.example")
            runCurrent()
            assertTrue(
                screen.viewModel.uiState.value.savedOnly
                    .isEmpty(),
            )
            assertEquals(
                StartResult.Unavailable,
                screen.viewModel.start(
                    ShowRequest(
                        savedRow.id,
                        DEFAULT_SERVER.catalogUrl,
                        screen.rig.now + 1,
                    ),
                ),
            )
        }

    @Test
    fun `an expired movie time cannot replace a saved show`() =
        runTest {
            val screen = screen(kept = true)
            val old = screen.rig.storedId
            val request = screen.show(STARTER_ID).copy(movieStartsAtMs = screen.rig.now + 1)
            assertEquals(StartResult.Confirm, screen.viewModel.start(request))
            screen.rig.advance(1)
            assertEquals(StartResult.Expired, screen.viewModel.confirmReplace())
            assertEquals(StartResult.Expired, screen.viewModel.start(request))
            assertEquals(old, screen.rig.storedId)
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

            assertEquals(StartResult.Started, screen.start("space"))
            runCurrent()

            val request =
                screen.rig.preparations.requests
                    .single()
            assertEquals("space", request.entry.id)
            assertEquals(catalog, request.catalog)
            assertFalse(screen.coordinator.onHostStarted())
            assertEquals(SessionPhase.Playing, screen.coordinator.phase)
            assertEquals(screen.show("space").movieStartsAtMs, screen.rig.stored?.movieStartsAtMs)
        }

    @Test
    fun `a pack that cannot be played, or is not in the list, is not started`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("night"), entry("new", disabled = true)))
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()

            assertEquals(StartResult.Unavailable, screen.start("new"))
            assertEquals(StartResult.Unavailable, screen.start("elsewhere"))
            runCurrent()

            assertEquals(emptyList<Any>(), screen.rig.preparations.requests)
        }

    @Test
    fun `nothing starts while the list is not there`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Failed(CatalogProblem.Unreachable)
            val screen = screen()
            assertEquals(StartResult.Unavailable, screen.start("night"))

            screen.viewModel.refresh()
            runCurrent()

            assertTrue(screen.content is PackListContent.Failed)
            assertEquals(StartResult.Unavailable, screen.start("night"))
            assertEquals(emptyList<Any>(), screen.rig.preparations.requests)
        }

    @Test
    fun `a stale list permits locally saved questions and keeps other downloads unavailable`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] =
                CatalogFetch.Stale(catalogOf(entry("night"), entry("online")), CatalogProblem.Unreachable)
            val screen = screen(saved = mapOf(SavedPackStore.key(DEFAULT_SERVER.catalogUrl, entry("night")) to SavedPackQuality.Questions))
            screen.viewModel.refresh()
            runCurrent()

            assertTrue((screen.content as PackListContent.Ready).stale)
            assertEquals(StartResult.Unavailable, screen.start("online"))
            assertEquals(StartResult.Started, screen.start("night"))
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

    @Test
    fun `picking a pack while a trivia is kept for later asks first, naming it, and starts nothing`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("space")))
            val screen = screen(kept = true)
            screen.viewModel.refresh()
            runCurrent()

            assertEquals(StartResult.Confirm, screen.start("space"))
            runCurrent()

            assertEquals(ReplaceRequest(screen.show("space"), NIGHT_ENTRY.title), screen.viewModel.uiState.value.replace)
            assertEquals(
                listOf(NIGHT_ENTRY.id),
                screen.rig.preparations.requests
                    .map { it.entry.id },
            )
        }

    @Test
    fun `keeping it drops the question, and the kept trivia stays`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("space")))
            val screen = screen(kept = true)
            val keptId = screen.rig.storedId
            screen.viewModel.refresh()
            runCurrent()
            screen.start("space")

            screen.viewModel.keepCurrent()
            runCurrent()

            assertNull(screen.viewModel.uiState.value.replace)
            assertEquals(keptId, screen.rig.storedId)
            assertEquals(1, screen.rig.preparations.requests.size)
        }

    @Test
    fun `replacing starts the pack asked about, and it takes the kept trivia's place once ready`() =
        runTest {
            val catalog = catalogOf(entry("space"))
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalog)
            val screen = screen(kept = true)
            val keptId = screen.rig.storedId
            screen.viewModel.refresh()
            runCurrent()
            screen.start("space")

            assertEquals(StartResult.Started, screen.viewModel.confirmReplace())
            runCurrent()

            assertNull(screen.viewModel.uiState.value.replace)
            val request =
                screen.rig.preparations.requests
                    .last()
            assertEquals("space", request.entry.id)
            assertEquals(catalog, request.catalog)
            assertNotEquals(keptId, screen.rig.storedId)
        }

    @Test
    fun `a question whose pack has gone from the list starts nothing`() =
        runTest {
            servers.setAddress("https://other.example")
            val other = servers.state.value.catalogUrl
            gateway.answers[other] = CatalogFetch.Fresh(catalogOf(entry("space")))
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("night")))
            val screen = screen(kept = true)
            screen.viewModel.refresh()
            runCurrent()
            screen.start("space")
            screen.viewModel.useDefaultServer()
            runCurrent()

            assertEquals(StartResult.Unavailable, screen.viewModel.confirmReplace())
            runCurrent()

            assertNull(screen.viewModel.uiState.value.replace)
            assertEquals(1, screen.rig.preparations.requests.size)
        }

    @Test
    fun `replacing with no question asked starts nothing`() =
        runTest {
            gateway.answers[DEFAULT_SERVER.catalogUrl] = CatalogFetch.Fresh(catalogOf(entry("space")))
            val screen = screen()
            screen.viewModel.refresh()
            runCurrent()

            assertEquals(StartResult.Unavailable, screen.viewModel.confirmReplace())
            assertEquals(emptyList<Any>(), screen.rig.preparations.requests)
        }

    @Test
    fun `only a server elsewhere on the local network needs the host's permission`() =
        runTest {
            val screen = screen()
            assertFalse(screen.viewModel.serverNeedsLocalNetworkPermission)

            servers.setAddress("https://192.168.1.20")
            assertTrue(screen.viewModel.serverNeedsLocalNetworkPermission)

            servers.setAddress("https://trivia.local")
            assertTrue(screen.viewModel.serverNeedsLocalNetworkPermission)

            // This device, which is where a development server appears through adb reverse, is not gated.
            servers.setAddress("https://127.0.0.1:8787")
            assertFalse(screen.viewModel.serverNeedsLocalNetworkPermission)
        }

    // Answers every request at once with what [answers] holds for its URL, and any other as a server
    // that sent something unexpected.
    private class AnsweringGateway : CatalogGateway {
        val answers = mutableMapOf<String, CatalogFetch>()
        val requested = mutableListOf<String>()

        override suspend fun fetchCatalog(catalogUrl: String): CatalogFetch {
            requested += catalogUrl
            return answers[catalogUrl] ?: CatalogFetch.Failed(CatalogProblem.UnexpectedResponse)
        }
    }
}
