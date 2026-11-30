// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import app.cash.turbine.test
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.source.store.DEFAULT_SERVER
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The source's states and server switches, over a gateway the test answers by hand. What each fetch
// holds is the gateway's test; this one pins when loads start, which may publish, and what they show.
class CatalogSourceTest {
    private val gateway = FakeCatalogGateway()
    private val serverStore = ServerStore(mapBackedPrefs().first, allowCleartext = false)

    private fun TestScope.source(): CatalogSource = CatalogSource(serverStore, gateway, backgroundScope)

    @Test
    fun `a saved catalog is shown before a cold network request answers`() =
        runTest {
            gateway.cached = NIGHT.copy(sourceUrl = DEFAULT_URL, fromDisk = true)
            val source = source()
            source.refresh()
            gateway.awaitRequested(DEFAULT_URL)
            assertEquals(CatalogState.Ready(checkNotNull(gateway.cached), refreshing = true), source.state.value)
            gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(SPACE))
            source.state.first { it.isSettled }
            assertEquals(CatalogState.Ready(SPACE), source.state.value)
        }

    @Test
    fun `nothing loads until someone asks`() =
        runTest {
            val source = source()

            source.state.test {
                assertEquals(CatalogState.Idle, awaitItem())
                expectNoEvents()
            }
            assertEquals(emptyList<String>(), gateway.requested)
        }

    @Test
    fun `a refresh loads the current server's catalog`() =
        runTest {
            val source = source()

            source.state.test {
                assertEquals(CatalogState.Idle, awaitItem())
                source.refresh()
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                assertEquals(CatalogState.Ready(NIGHT), awaitItem())
            }
            assertEquals(listOf(DEFAULT_URL), gateway.requested)
        }

    @Test
    fun `a failure with nothing saved is failed, with why`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Failed(CatalogProblem.NoTriviaFound))
                assertEquals(CatalogState.Failed(CatalogProblem.NoTriviaFound), awaitItem())
            }
        }

    @Test
    fun `the last good copy is ready but stale, with why`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Stale(NIGHT, CatalogProblem.Unreachable))
                val ready = awaitItem() as CatalogState.Ready
                assertEquals(NIGHT, ready.catalog)
                assertEquals(CatalogProblem.Unreachable, ready.staleBecause)
                assertTrue(ready.stale)
            }
        }

    @Test
    fun `a fresh catalog is not stale`() {
        assertFalse(CatalogState.Ready(NIGHT).stale)
    }

    @Test
    fun `a refresh while a load runs starts no second load`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                source.refresh()
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.awaitRequested(DEFAULT_URL)
                source.refresh()
                // Room for a second load to start, if a refresh had begun one.
                repeat(MAX_YIELDS) { yield() }
                expectNoEvents()
            }
            assertEquals(listOf(DEFAULT_URL), gateway.requested)
            assertFalse(gateway.wasCancelled(DEFAULT_URL))
        }

    @Test
    fun `a failed catalog can be loaded again`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Failed(CatalogProblem.Unreachable))
                skipItems(1)
                source.refresh()
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                assertEquals(CatalogState.Ready(NIGHT), awaitItem())
            }
            assertEquals(listOf(DEFAULT_URL, DEFAULT_URL), gateway.requested)
        }

    @Test
    fun `a refresh keeps the catalog on show, marked refreshing, until the new one arrives`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                assertEquals(CatalogState.Ready(NIGHT), awaitItem())
                source.refresh()
                assertEquals(CatalogState.Ready(NIGHT, refreshing = true), awaitItem())
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
            assertEquals(listOf(DEFAULT_URL, DEFAULT_URL), gateway.requested)
        }

    @Test
    fun `a refresh that finds the same catalog ends by showing it as no longer refreshing`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                skipItems(1)
                source.refresh()
                assertEquals(CatalogState.Ready(NIGHT, refreshing = true), awaitItem())
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                assertEquals(CatalogState.Ready(NIGHT), awaitItem())
            }
        }

    @Test
    fun `switching servers while a catalog refreshes drops it for the new server's`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                skipItems(1)
                source.refresh()
                assertEquals(CatalogState.Ready(NIGHT, refreshing = true), awaitItem())
                gateway.awaitRequested(DEFAULT_URL)
                serverStore.setAddress(OTHER_ADDRESS)
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.answer(OTHER_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
            assertTrue(gateway.wasCancelled(DEFAULT_URL))
        }

    @Test
    fun `switching servers drops the old catalog and loads the new server's`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                assertEquals(CatalogState.Ready(NIGHT), awaitItem())
                serverStore.setAddress(OTHER_ADDRESS)
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.answer(OTHER_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
            assertEquals(listOf(DEFAULT_URL, OTHER_URL), gateway.requested)
        }

    @Test
    fun `switching servers before anything loaded loads the new server's catalog`() =
        runTest {
            val source = source()

            source.state.test {
                assertEquals(CatalogState.Idle, awaitItem())
                serverStore.setAddress(OTHER_ADDRESS)
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.answer(OTHER_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
        }

    @Test
    fun `switching servers mid-load cancels the old load`() =
        runTest {
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                skipItems(1)
                gateway.awaitRequested(DEFAULT_URL)
                serverStore.setAddress(OTHER_ADDRESS)
                gateway.answer(OTHER_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
            assertTrue(gateway.wasCancelled(DEFAULT_URL))
        }

    @Test
    fun `an old server's answer that arrives anyway is never shown`() =
        runTest {
            gateway.finishesEvenWhenCancelled = true
            val source = source()

            source.state.test {
                skipItems(1)
                source.refresh()
                assertEquals(CatalogState.Loading, awaitItem())
                gateway.awaitRequested(DEFAULT_URL)
                serverStore.setAddress(OTHER_ADDRESS)
                gateway.answer(DEFAULT_URL, CatalogFetch.Fresh(NIGHT))
                gateway.awaitRequested(OTHER_URL)
                expectNoEvents()
                gateway.answer(OTHER_URL, CatalogFetch.Fresh(SPACE))
                assertEquals(CatalogState.Ready(SPACE), awaitItem())
            }
        }

    @Test
    fun `saving the server already in use loads nothing`() =
        runTest {
            val source = source()

            source.state.test {
                assertEquals(CatalogState.Idle, awaitItem())
                serverStore.setAddress(DEFAULT_SERVER.address)
                expectNoEvents()
            }
            assertEquals(emptyList<String>(), gateway.requested)
        }

    // A gateway that answers each request only when the test says so. Loads run on the test's
    // dispatcher, so the helpers yield until the request they act on has been made.
    private class FakeCatalogGateway : CatalogGateway {
        val requested = mutableListOf<String>()
        var cached: Catalog? = null

        override suspend fun savedCatalog(catalogUrl: String): Catalog? = cached

        var finishesEvenWhenCancelled = false
        private val waiting = mutableListOf<Pair<String, CompletableDeferred<CatalogFetch>>>()
        private val cancelled = mutableListOf<String>()

        override suspend fun fetchCatalog(catalogUrl: String): CatalogFetch {
            requested += catalogUrl
            val answer = CompletableDeferred<CatalogFetch>()
            waiting += catalogUrl to answer
            if (finishesEvenWhenCancelled) return withContext(NonCancellable) { answer.await() }
            try {
                return answer.await()
            } catch (cancellation: CancellationException) {
                cancelled += catalogUrl
                throw cancellation
            }
        }

        // Answers the oldest request for [catalogUrl] that is still waiting.
        suspend fun answer(
            catalogUrl: String,
            fetch: CatalogFetch,
        ) {
            awaitRequest(catalogUrl).complete(fetch)
        }

        suspend fun awaitRequested(catalogUrl: String) {
            awaitRequest(catalogUrl)
        }

        fun wasCancelled(catalogUrl: String): Boolean = catalogUrl in cancelled

        private suspend fun awaitRequest(catalogUrl: String): CompletableDeferred<CatalogFetch> {
            repeat(MAX_YIELDS) {
                val request = waiting.firstOrNull { (url, answer) -> url == catalogUrl && !answer.isCompleted }
                if (request != null) return request.second
                yield()
            }
            throw AssertionError("nothing requested $catalogUrl")
        }
    }

    private companion object {
        val DEFAULT_URL = DEFAULT_SERVER.catalogUrl
        const val OTHER_ADDRESS = "https://trivia.example.com"
        const val OTHER_URL = "https://trivia.example.com/v1/catalog.json"
        val NIGHT = catalogOf("night")
        const val MAX_YIELDS = 100
        val SPACE = catalogOf("space")

        fun catalogOf(id: String): Catalog =
            Catalog(
                packs = listOf(PackEntry(id = id, title = "Pack $id", url = "https://example.com/v1/packs/$id.json")),
                themes = emptyMap(),
                audio = emptyMap(),
                defaultTheme = null,
                defaultAudio = null,
            )
    }
}
