// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

// Redirects through the real client (contract test suite D): followed by hand, each target checked
// like the first URL, at most 5, and the final URL reported as the base for relative URLs.
class TriviaHttpClientRedirectTest {
    private val server = MockWebServer()
    private val client = testClient()

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun `a relative location resolves against the url that sent it`() {
        server.enqueue(redirectResponse("../moved/catalog.json"))
        server.enqueue(okResponse(BODY))

        val reply = client.fetchDocument(server.urlOf("/v1/old/catalog.json"), MAX_DOCUMENT_BYTES)

        assertEquals(BODY, reply.bytes?.decodeToString())
        assertEquals("/v1/old/catalog.json", server.takeRequest().target)
        assertEquals("/v1/moved/catalog.json", server.takeRequest().target)
    }

    @Test
    fun `the final url is the one the document came from`() {
        server.enqueue(redirectResponse("/elsewhere/catalog.json"))
        server.enqueue(okResponse(BODY))

        val reply = client.fetchDocument(server.urlOf("/v1/catalog.json"), MAX_DOCUMENT_BYTES)

        assertEquals(server.urlOf("/elsewhere/catalog.json"), reply.finalUrl)
        assertEquals(200, reply.status)
    }

    @Test
    fun `every redirect status is followed`() {
        for (code in listOf(301, 302, 303, 307, 308)) {
            server.enqueue(redirectResponse("/after-$code.json", code))
            server.enqueue(okResponse(BODY))

            val reply = client.fetchDocument(server.urlOf("/before.json"), MAX_DOCUMENT_BYTES)

            assertNull("$code", reply.failure)
            assertEquals("$code", server.urlOf("/after-$code.json"), reply.finalUrl)
        }
    }

    @Test
    fun `a chain of five redirects is followed to the end`() {
        enqueueChain(redirects = 5)
        server.enqueue(okResponse(BODY))

        val reply = client.fetchDocument(server.urlOf("/hop-0.json"), MAX_DOCUMENT_BYTES)

        assertNull(reply.failure)
        assertEquals(server.urlOf("/hop-5.json"), reply.finalUrl)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `a sixth redirect is too many`() {
        enqueueChain(redirects = 6)
        server.enqueue(okResponse(BODY))

        val reply = client.fetchDocument(server.urlOf("/hop-0.json"), MAX_DOCUMENT_BYTES)

        assertEquals(FetchFailure.TooManyRedirects, reply.failure)
        assertEquals(6, server.requestCount)
        assertNull(reply.bytes)
    }

    @Test
    fun `a redirect without a location is an http failure`() {
        server.enqueue(statusResponse(HTTP_FOUND))

        assertEquals(FetchFailure.Http(HTTP_FOUND), client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES).failure)
    }

    @Test
    fun `a redirect to a url with a user name is refused`() {
        server.enqueue(redirectResponse("http://reader@localhost:${server.port}/b.json"))

        val reply = client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES)

        assertEquals(FetchFailure.InvalidUrl, reply.failure)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a redirect to a file url is refused`() {
        server.enqueue(redirectResponse("file:///etc/hosts"))

        assertEquals(FetchFailure.SchemeNotAllowed, client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES).failure)
    }

    @Test
    fun `http redirects to http only where cleartext is allowed`() {
        server.enqueue(redirectResponse(server.urlOf("/b.json")))
        server.enqueue(okResponse(BODY))

        val reply = client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES)

        assertNull(reply.failure)
        assertEquals(server.urlOf("/b.json"), reply.finalUrl)
    }

    @Test
    fun `a failure after a redirect reports the url that failed`() {
        server.enqueue(redirectResponse("/gone.json"))
        server.enqueue(statusResponse(404))

        val reply = client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES)

        assertEquals(FetchFailure.Http(404), reply.failure)
        assertEquals(server.urlOf("/gone.json"), reply.finalUrl)
    }

    @Test
    fun `a redirect to a server that refuses the connection reports that url and no status`() {
        val refused = refusedUrl("/b.json")
        server.enqueue(redirectResponse(refused))

        val reply = client.fetchDocument(server.urlOf("/a.json"), MAX_DOCUMENT_BYTES)

        assertEquals(FetchFailure.Io, reply.failure)
        assertEquals(0, reply.status)
        assertEquals(refused, reply.finalUrl)
    }

    // Hop n redirects to hop n + 1.
    private fun enqueueChain(redirects: Int) {
        repeat(redirects) { hop -> server.enqueue(redirectResponse("/hop-${hop + 1}.json")) }
    }

    private companion object {
        const val BODY = """{"schemaVersion": 1, "packs": []}"""
    }
}
