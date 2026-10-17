// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import com.tinkernorth.trivia.BuildConfig
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

// The app's timeouts are 10 and 15 seconds; these keep the cases that wait for one quick.
internal const val TEST_CONNECT_TIMEOUT_MS = 2_000
internal const val TEST_READ_TIMEOUT_MS = 500

// Longer than the test read timeout, so a server that waits this long is never heard from in time.
internal const val UNHEARD_DELAY_MS = 3_000L

/**
 * A client like the app's, with short timeouts and, unless told otherwise, http allowed for the plain test
 * server, with no network security config in the way.
 */
internal fun testClient(
    allowCleartext: Boolean = true,
    cleartextPermitted: (String) -> Boolean = { true },
): TriviaHttpClient =
    TriviaHttpClient(
        allowCleartext,
        userAgentFor(BuildConfig.VERSION_NAME),
        cleartextPermitted,
        TEST_CONNECT_TIMEOUT_MS,
        TEST_READ_TIMEOUT_MS,
    )

internal fun MockWebServer.urlOf(path: String): String = url(path).toString()

internal fun okResponse(
    body: String,
    etag: String? = null,
): MockResponse =
    MockResponse
        .Builder()
        .body(body)
        .apply { if (etag != null) addHeader("ETag", etag) }
        .build()

internal fun okResponse(bytes: ByteArray): MockResponse = MockResponse.Builder().body(Buffer().write(bytes)).build()

internal fun statusResponse(code: Int): MockResponse = MockResponse.Builder().code(code).build()

internal fun redirectResponse(
    location: String,
    code: Int = HTTP_FOUND,
): MockResponse =
    MockResponse
        .Builder()
        .code(code)
        .addHeader("Location", location)
        .build()

// The server waits before the status line, past the client's read timeout.
internal fun unheardResponse(): MockResponse =
    MockResponse
        .Builder()
        .body("{}")
        .headersDelay(UNHEARD_DELAY_MS, TimeUnit.MILLISECONDS)
        .build()

// The body comes only after the client's read timeout.
internal fun lateBodyResponse(bytes: ByteArray): MockResponse =
    okResponse(bytes)
        .newBuilder()
        .bodyDelay(UNHEARD_DELAY_MS, TimeUnit.MILLISECONDS)
        .build()

// The server closes the connection halfway through the body.
internal fun cutOffResponse(bytes: ByteArray): MockResponse =
    okResponse(bytes)
        .newBuilder()
        .onResponseBody(SocketEffect.CloseSocket())
        .build()

// The server goes quiet halfway through the body.
internal fun stalledResponse(bytes: ByteArray): MockResponse =
    okResponse(bytes)
        .newBuilder()
        .onResponseBody(SocketEffect.Stall)
        .build()

/** Bytes that differ from one position to the next, so a body that arrives out of order or short shows. */
internal fun patternBytes(size: Int): ByteArray = ByteArray(size) { index -> (index * PATTERN_STEP % PATTERN_MODULUS).toByte() }

/** A URL on this machine where nothing listens, so connecting to it is refused. */
internal fun refusedUrl(path: String): String {
    val port = ServerSocket(0, 1, InetAddress.getByName("localhost")).use { it.localPort }
    return "http://localhost:$port$path"
}

/**
 * Certificates for an HTTPS test server, made fresh for every run (nothing is committed): the server's
 * own, issued to localhost, and a client side that trusts it.
 */
internal object TestTls {
    private val certificate: HeldCertificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()

    val server: HandshakeCertificates = HandshakeCertificates.Builder().heldCertificate(certificate).build()

    val trustingClient: HandshakeCertificates = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
}

/**
 * Runs [block] with the JVM's default HTTPS socket factory trusting the test server, as a device trusts a
 * real server's certificate; the client itself is never told about it.
 */
internal fun <T> trustingTestServer(block: () -> T): T {
    val original: SSLSocketFactory = HttpsURLConnection.getDefaultSSLSocketFactory()
    HttpsURLConnection.setDefaultSSLSocketFactory(TestTls.trustingClient.sslSocketFactory())
    return try {
        block()
    } finally {
        HttpsURLConnection.setDefaultSSLSocketFactory(original)
    }
}

internal const val HTTP_FOUND = 302
private const val PATTERN_STEP = 31
private const val PATTERN_MODULUS = 251
