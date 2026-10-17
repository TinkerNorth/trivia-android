// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.content.APP_VERSION
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.net.DOCUMENT_RETRY_DELAY_MS
import com.tinkernorth.trivia.core.net.DocumentGateway
import com.tinkernorth.trivia.core.net.MAX_DOCUMENT_BYTES
import com.tinkernorth.trivia.core.net.okResponse
import com.tinkernorth.trivia.core.net.patternBytes
import com.tinkernorth.trivia.core.net.redirectResponse
import com.tinkernorth.trivia.core.net.statusResponse
import com.tinkernorth.trivia.core.net.testClient
import com.tinkernorth.trivia.core.net.urlOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// The catalog through the real client against an in-process server: the ETag cache, stale-on-error,
// what each failure tells the host, and the local network permission.
class HttpCatalogGatewayTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val pauses = mutableListOf<Long>()
    private var localNetworkAllowed = true
    private val cache = CatalogCache { File(folder.root, "catalog_cache") }
    private val gateway =
        HttpCatalogGateway(
            documents = DocumentGateway(testClient(), Dispatchers.IO) { pauses += it },
            cache = cache,
            json = APP_JSON,
            appVersion = APP_VERSION,
            allowCleartext = true,
            io = Dispatchers.IO,
            localNetworkAllowed = { localNetworkAllowed },
        )

    private val catalogUrl: String get() = server.urlOf(CATALOG_PATH)

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    // ── Fresh and revalidated ───────────────────────────────────────────────

    @Test
    fun `a catalog the server sends is read and saved with its etag`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(listOf("night"), (fetch as CatalogFetch.Fresh).catalog.packIds())
            val saved = cache.read(catalogUrl)
            assertEquals(ETAG, saved?.etag)
            assertEquals(catalogUrl, saved?.finalUrl)
            assertArrayEquals(catalogJson("night").toByteArray(), saved?.bytes)
        }

    @Test
    fun `the next fetch revalidates with the saved etag and a 304 serves the saved copy`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(statusResponse(304))
            gateway.fetchCatalog(catalogUrl)

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertNull(server.takeRequest().headers["If-None-Match"])
            assertEquals(ETAG, server.takeRequest().headers["If-None-Match"])
            assertEquals(listOf("night"), (fetch as CatalogFetch.Fresh).catalog.packIds())
        }

    @Test
    fun `a changed catalog replaces the saved one`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(okResponse(catalogJson("night", "space"), etag = NEWER_ETAG))
            gateway.fetchCatalog(catalogUrl)

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(listOf("night", "space"), (fetch as CatalogFetch.Fresh).catalog.packIds())
            assertEquals(NEWER_ETAG, cache.read(catalogUrl)?.etag)
        }

    @Test
    fun `the saved copy's relative urls resolve against the url it came from`() =
        runTest {
            server.enqueue(redirectResponse("/moved/catalog.json"))
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(redirectResponse("/moved/catalog.json"))
            server.enqueue(statusResponse(304))
            gateway.fetchCatalog(catalogUrl)

            val pack = (gateway.fetchCatalog(catalogUrl) as CatalogFetch.Fresh).catalog.packs.single()

            assertEquals(server.urlOf("/moved/packs/night.json"), pack.url)
        }

    // A 304 means the saved copy is what a 200 from that URL would have held (RFC 9111), so the URL
    // the confirmation came from is the copy's base from then on.
    @Test
    fun `a 304 from a new address makes that address the saved copy's base`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(redirectResponse("/moved/catalog.json"))
            server.enqueue(statusResponse(304))
            gateway.fetchCatalog(catalogUrl)

            val pack = (gateway.fetchCatalog(catalogUrl) as CatalogFetch.Fresh).catalog.packs.single()

            assertEquals(server.urlOf("/moved/packs/night.json"), pack.url)
            assertEquals(server.urlOf("/moved/catalog.json"), cache.read(catalogUrl)?.finalUrl)
        }

    @Test
    fun `an etag a request cannot carry is not saved, so the catalog is fetched in full`() =
        runTest {
            val unsendable = "\"caf${Char(0xE9)}\""
            server.enqueue(
                MockResponse
                    .Builder()
                    .body(catalogJson("night"))
                    .addHeaderLenient("ETag", unsendable)
                    .build(),
            )
            server.enqueue(okResponse(catalogJson("night")))
            gateway.fetchCatalog(catalogUrl)

            gateway.fetchCatalog(catalogUrl)

            assertNull(cache.read(catalogUrl)?.etag)
            server.takeRequest()
            assertNull(server.takeRequest().headers["If-None-Match"])
        }

    @Test
    fun `a saved copy that no longer reads is dropped and the catalog fetched in full`() =
        runTest {
            cache.write(catalogUrl, CachedCatalog("not a catalog".toByteArray(), ETAG, catalogUrl))
            server.enqueue(statusResponse(304))
            server.enqueue(okResponse(catalogJson("night"), etag = NEWER_ETAG))

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(listOf("night"), (fetch as CatalogFetch.Fresh).catalog.packIds())
            assertEquals(ETAG, server.takeRequest().headers["If-None-Match"])
            assertNull(server.takeRequest().headers["If-None-Match"])
            assertEquals(NEWER_ETAG, cache.read(catalogUrl)?.etag)
        }

    // ── Stale on error ──────────────────────────────────────────────────────

    @Test
    fun `a failing server falls back to the last good copy, marked with why`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(statusResponse(404))
            gateway.fetchCatalog(catalogUrl)

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(CatalogProblem.NoTriviaFound, (fetch as CatalogFetch.Stale).problem)
            assertEquals(listOf("night"), fetch.catalog.packIds())
        }

    @Test
    fun `an unreachable server falls back after its one retry`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night")))
            repeat(2) { server.enqueue(statusResponse(503)) }
            gateway.fetchCatalog(catalogUrl)

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(CatalogProblem.Unreachable, (fetch as CatalogFetch.Stale).problem)
            assertEquals(listOf(DOCUMENT_RETRY_DELAY_MS), pauses)
            assertEquals(3, server.requestCount)
        }

    @Test
    fun `a body that is not a catalog keeps the last good copy`() =
        runTest {
            server.enqueue(okResponse(catalogJson("night"), etag = ETAG))
            server.enqueue(okResponse("<html>Moved</html>"))
            gateway.fetchCatalog(catalogUrl)

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(CatalogProblem.NotACatalog, (fetch as CatalogFetch.Stale).problem)
            assertArrayEquals(catalogJson("night").toByteArray(), cache.read(catalogUrl)?.bytes)
        }

    @Test
    fun `each server keeps its own copy`() =
        runTest {
            val otherUrl = server.urlOf("/other/v1/catalog.json")
            server.enqueue(okResponse(catalogJson("night")))
            server.enqueue(statusResponse(404))
            gateway.fetchCatalog(catalogUrl)

            val other = gateway.fetchCatalog(otherUrl)

            assertEquals(CatalogFetch.Failed(CatalogProblem.NoTriviaFound), other)
        }

    // ── What the host is told when nothing is saved ─────────────────────────

    @Test
    fun `with nothing saved, each failure says why`() =
        runTest {
            val cases =
                listOf(
                    statusResponse(404) to CatalogProblem.NoTriviaFound,
                    statusResponse(410) to CatalogProblem.NoTriviaFound,
                    statusResponse(401) to CatalogProblem.AccessRefused,
                    statusResponse(403) to CatalogProblem.AccessRefused,
                    statusResponse(400) to CatalogProblem.UnexpectedResponse,
                    okResponse("[1, 2, 3]") to CatalogProblem.NotACatalog,
                    okResponse("""{"schemaVersion": 1}""") to CatalogProblem.NotACatalog,
                    okResponse("""{"schemaVersion": 2, "packs": []}""") to CatalogProblem.NeedsNewerApp,
                    okResponse(patternBytes(MAX_DOCUMENT_BYTES + 1)) to CatalogProblem.NotACatalog,
                )
            for ((response, problem) in cases) {
                server.enqueue(response)

                assertEquals("$problem", CatalogFetch.Failed(problem), gateway.fetchCatalog(catalogUrl))
            }
        }

    @Test
    fun `a server that keeps failing for a while is unreachable`() =
        runTest {
            repeat(2) { server.enqueue(statusResponse(429)) }

            assertEquals(CatalogFetch.Failed(CatalogProblem.Unreachable), gateway.fetchCatalog(catalogUrl))
        }

    @Test
    fun `an empty catalog is still a catalog`() =
        runTest {
            server.enqueue(okResponse(catalogJson()))

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(emptyList<String>(), (fetch as CatalogFetch.Fresh).catalog.packIds())
        }

    // ── The local network ───────────────────────────────────────────────────

    // A server elsewhere on the local network is refused before any request, so its address is never
    // dialled in these tests.
    @Test
    fun `a local network server is asked nothing until the app may reach it`() =
        runTest {
            localNetworkAllowed = false

            val fetch = gateway.fetchCatalog(LAN_CATALOG_URL)

            assertEquals(CatalogFetch.Failed(CatalogProblem.LocalNetworkPermissionNeeded), fetch)
        }

    @Test
    fun `without the permission a local network server's saved copy stands in`() =
        runTest {
            cache.write(LAN_CATALOG_URL, CachedCatalog(catalogJson("night").toByteArray(), ETAG, LAN_CATALOG_URL))
            localNetworkAllowed = false

            val fetch = gateway.fetchCatalog(LAN_CATALOG_URL)

            assertEquals(CatalogProblem.LocalNetworkPermissionNeeded, (fetch as CatalogFetch.Stale).problem)
            assertEquals(listOf("night"), fetch.catalog.packIds())
        }

    @Test
    fun `a server on this device needs no permission`() =
        runTest {
            localNetworkAllowed = false
            server.enqueue(okResponse(catalogJson("night")))

            val fetch = gateway.fetchCatalog(catalogUrl)

            assertEquals(listOf("night"), (fetch as CatalogFetch.Fresh).catalog.packIds())
            assertEquals(1, server.requestCount)
        }

    private fun Catalog.packIds(): List<String> = packs.map { it.id }

    private fun catalogJson(vararg ids: String): String {
        val entries = ids.joinToString(",") { id -> """{"id": "$id", "title": "Pack $id", "url": "packs/$id.json"}""" }
        return """{"schemaVersion": 1, "packs": [$entries]}"""
    }

    private companion object {
        const val CATALOG_PATH = "/v1/catalog.json"
        const val ETAG = "\"v1\""
        const val NEWER_ETAG = "W/\"v2\""
        const val LAN_CATALOG_URL = "http://192.168.1.20:8787/v1/catalog.json"
    }
}
