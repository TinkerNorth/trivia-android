// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

// The one automatic retry documents get (docs/api.md, "Responses"), through the real client against an
// in-process server. The pause is recorded instead of waited for.
class DocumentGatewayTest {
    private val server = MockWebServer()
    private val pauses = mutableListOf<Long>()
    private val gateway = DocumentGateway(testClient(), Dispatchers.IO) { pauses += it }

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun `408, 429 and server errors are tried once more after two seconds`() =
        runTest {
            for (code in listOf(408, 429, 500, 502, 503, 504)) {
                pauses.clear()
                server.enqueue(statusResponse(code))
                server.enqueue(okResponse(BODY))

                val reply = gateway.fetch(server.urlOf(PATH))

                assertNull("$code", reply.failure)
                assertEquals("$code", BODY, reply.bytes?.decodeToString())
                assertEquals("$code", listOf(DOCUMENT_RETRY_DELAY_MS), pauses)
            }
            assertEquals(12, server.requestCount)
        }

    @Test
    fun `the second reply stands, even when it fails too`() =
        runTest {
            repeat(3) { server.enqueue(statusResponse(503)) }

            val reply = gateway.fetch(server.urlOf(PATH))

            assertEquals(FetchFailure.Http(503), reply.failure)
            assertEquals(2, server.requestCount)
            assertEquals(listOf(DOCUMENT_RETRY_DELAY_MS), pauses)
        }

    @Test
    fun `a failure a retry cannot change is not retried`() =
        runTest {
            for (code in listOf(400, 401, 403, 404, 410)) {
                server.enqueue(statusResponse(code))

                assertEquals("$code", FetchFailure.Http(code), gateway.fetch(server.urlOf(PATH)).failure)
            }
            assertEquals(5, server.requestCount)
            assertEquals(emptyList<Long>(), pauses)
        }

    @Test
    fun `a timeout is tried once more`() =
        runTest {
            server.enqueue(unheardResponse())
            server.enqueue(okResponse(BODY))

            val reply = gateway.fetch(server.urlOf(PATH))

            assertNull(reply.failure)
            assertEquals(listOf(DOCUMENT_RETRY_DELAY_MS), pauses)
        }

    @Test
    fun `a refused connection is tried once more`() =
        runTest {
            val reply = gateway.fetch(refusedUrl(PATH))

            assertEquals(FetchFailure.Io, reply.failure)
            assertEquals(listOf(DOCUMENT_RETRY_DELAY_MS), pauses)
        }

    @Test
    fun `the etag goes out with both tries`() =
        runTest {
            server.enqueue(statusResponse(503))
            server.enqueue(statusResponse(304))

            val reply = gateway.fetch(server.urlOf(PATH), DocumentValidator(server.urlOf(PATH), ETAG))

            assertEquals(ETAG, server.takeRequest().headers["If-None-Match"])
            assertEquals(ETAG, server.takeRequest().headers["If-None-Match"])
            assertEquals(true, reply.notModified)
        }

    @Test
    fun `documents are limited to 2 MB`() =
        runTest {
            server.enqueue(okResponse(patternBytes(MAX_DOCUMENT_BYTES)))
            server.enqueue(okResponse(patternBytes(MAX_DOCUMENT_BYTES + 1)))

            assertNull(gateway.fetch(server.urlOf(PATH)).failure)
            assertEquals(FetchFailure.TooLarge, gateway.fetch(server.urlOf(PATH)).failure)
            assertEquals(emptyList<Long>(), pauses)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the app's own pause waits two seconds of coroutine time`() =
        runTest {
            server.enqueue(statusResponse(503))
            server.enqueue(okResponse(BODY))
            val appGateway = DocumentGateway(testClient(), StandardTestDispatcher(testScheduler))

            val started = testScheduler.currentTime
            appGateway.fetch(server.urlOf(PATH))

            assertEquals(DOCUMENT_RETRY_DELAY_MS, testScheduler.currentTime - started)
        }

    private companion object {
        const val PATH = "/v1/packs/sample.json"
        const val BODY = """{"schemaVersion": 1, "questions": []}"""
        const val ETAG = "\"abc\""
    }
}
