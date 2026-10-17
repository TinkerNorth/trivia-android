// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

// HTTPS through the real client (contract test suite D): a trusted server works, an untrusted one is
// a TLS failure, and a redirect from https never leads to http, even where http is allowed.
class TriviaHttpClientTlsTest {
    private val secure = MockWebServer()
    private val plain = MockWebServer()

    @Before
    fun startServers() {
        secure.useHttps(TestTls.server.sslSocketFactory())
        secure.start()
        plain.start()
    }

    @After
    fun stopServers() {
        secure.close()
        plain.close()
    }

    @Test
    fun `a server whose certificate the device trusts serves documents`() {
        secure.enqueue(okResponse(BODY))

        val reply = trustingTestServer { testClient(allowCleartext = false).fetchDocument(secure.urlOf(PATH), MAX_DOCUMENT_BYTES) }

        assertNull(reply.failure)
        assertEquals(BODY, reply.bytes?.decodeToString())
    }

    @Test
    fun `a certificate the device does not trust is a tls failure`() {
        secure.enqueue(okResponse(BODY))

        val reply = testClient(allowCleartext = false).fetchDocument(secure.urlOf(PATH), MAX_DOCUMENT_BYTES)

        assertEquals(FetchFailure.Tls, reply.failure)
        assertNull(reply.bytes)
    }

    @Test
    fun `a redirect from https to http is never followed, even where http is allowed`() {
        secure.enqueue(redirectResponse(plain.urlOf(PATH)))
        plain.enqueue(okResponse(BODY))

        val reply = trustingTestServer { testClient(allowCleartext = true).fetchDocument(secure.urlOf(PATH), MAX_DOCUMENT_BYTES) }

        assertEquals(FetchFailure.SchemeNotAllowed, reply.failure)
        assertEquals(0, plain.requestCount)
        assertEquals(secure.urlOf(PATH), reply.finalUrl)
    }

    @Test
    fun `a redirect from https to https is followed`() {
        secure.enqueue(redirectResponse("/v2$PATH"))
        secure.enqueue(okResponse(BODY))

        val reply = trustingTestServer { testClient(allowCleartext = false).fetchDocument(secure.urlOf(PATH), MAX_DOCUMENT_BYTES) }

        assertNull(reply.failure)
        assertEquals(secure.urlOf("/v2$PATH"), reply.finalUrl)
    }

    @Test
    fun `a redirect from http to https is followed`() {
        plain.enqueue(redirectResponse(secure.urlOf(PATH)))
        secure.enqueue(okResponse(BODY))

        val reply = trustingTestServer { testClient(allowCleartext = true).fetchDocument(plain.urlOf(PATH), MAX_DOCUMENT_BYTES) }

        assertNull(reply.failure)
        assertEquals(secure.urlOf(PATH), reply.finalUrl)
    }

    private companion object {
        const val PATH = "/v1/catalog.json"
        const val BODY = """{"schemaVersion": 1, "packs": []}"""
    }
}
