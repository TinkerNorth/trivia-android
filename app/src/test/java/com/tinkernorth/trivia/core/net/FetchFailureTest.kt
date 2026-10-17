// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class FetchFailureTest {
    @Test
    fun `timeouts and dropped connections are worth another try`() {
        assertTrue(FetchFailure.Timeout.isTransient)
        assertTrue(FetchFailure.Io.isTransient)
    }

    @Test
    fun `408, 429 and every 5xx are worth another try`() {
        for (status in listOf(408, 429, 500, 503, 599)) {
            assertTrue("$status", FetchFailure.Http(status).isTransient)
        }
    }

    @Test
    fun `other statuses are not worth another try`() {
        for (status in listOf(304, 400, 401, 403, 404, 410, 418, 600)) {
            assertFalse("$status", FetchFailure.Http(status).isTransient)
        }
    }

    @Test
    fun `what a retry cannot change is not worth one`() {
        val lasting =
            listOf(
                FetchFailure.Tls,
                FetchFailure.TooLarge,
                FetchFailure.SchemeNotAllowed,
                FetchFailure.TooManyRedirects,
                FetchFailure.InvalidUrl,
            )
        for (failure in lasting) {
            assertFalse("$failure", failure.isTransient)
        }
    }

    @Test
    fun `a socket timeout is a timeout`() {
        assertEquals(FetchFailure.Timeout, failureOf(SocketTimeoutException("Read timed out")))
    }

    @Test
    fun `tls trouble is a tls failure, wherever it sits in the chain of causes`() {
        assertEquals(FetchFailure.Tls, failureOf(SSLHandshakeException("handshake")))
        assertEquals(FetchFailure.Tls, failureOf(SSLPeerUnverifiedException("Hostname example.com not verified")))
        assertEquals(FetchFailure.Tls, failureOf(IOException("wrapped", CertificateException("untrusted"))))
    }

    @Test
    fun `cleartext refused by the network security config is a scheme the app may not use`() {
        val refused = UnknownServiceException("CLEARTEXT communication to example.com not permitted by network security policy")

        assertEquals(FetchFailure.SchemeNotAllowed, failureOf(refused))
    }

    @Test
    fun `every other failure is a broken connection`() {
        val others =
            listOf(
                ConnectException("Connection refused"),
                UnknownHostException("example.invalid"),
                EOFException("the body ended early"),
                IOException("reset"),
                IllegalArgumentException("Unexpected char in header value"),
                IllegalStateException("Already connected"),
            )
        for (error in others) {
            assertEquals("$error", FetchFailure.Io, failureOf(error))
        }
    }

    @Test
    fun `a chain of causes that loops still ends`() {
        val first = IOException("first")
        val second = IOException("second", first)
        first.initCause(second)

        assertEquals(FetchFailure.Io, failureOf(first))
    }
}
