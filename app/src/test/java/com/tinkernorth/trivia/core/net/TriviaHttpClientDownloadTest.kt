// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// Media downloads through the real client (contract test suite D): the file appears whole or not at
// all, and no partial file outlives a failed download.
class TriviaHttpClientDownloadTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val client = testClient()

    private val target: File get() = File(folder.root, "cover.png")
    private val partial: File get() = File(folder.root, "cover.png.tmp")

    @Before
    fun startServer() {
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    private fun download(
        path: String = MEDIA_PATH,
        maxBytes: Long = MAX_IMAGE_BYTES.toLong(),
    ): DownloadReply = client.download(server.urlOf(path), target, maxBytes)

    @Test
    fun `a download lands whole in the target file and leaves no partial file`() {
        val bytes = patternBytes(MEDIA_BYTES)
        server.enqueue(okResponse(bytes))

        val reply = download()

        assertNull(reply.failure)
        assertEquals(MEDIA_BYTES.toLong(), reply.bytesWritten)
        assertArrayEquals(bytes, target.readBytes())
        assertFalse(partial.exists())
    }

    @Test
    fun `a download asks for the body uncompressed and never sends an etag`() {
        server.enqueue(okResponse(patternBytes(MEDIA_BYTES)))

        download()

        val request = server.takeRequest()
        assertEquals("identity", request.headers["Accept-Encoding"])
        assertNull(request.headers["If-None-Match"])
    }

    @Test
    fun `a download follows redirects and reports the final url`() {
        server.enqueue(redirectResponse("/cdn$MEDIA_PATH"))
        server.enqueue(okResponse(patternBytes(MEDIA_BYTES)))

        val reply = download()

        assertNull(reply.failure)
        assertEquals(server.urlOf("/cdn$MEDIA_PATH"), reply.finalUrl)
    }

    @Test
    fun `a download replaces an earlier copy of the file`() {
        target.writeText("old")
        val bytes = patternBytes(MEDIA_BYTES)
        server.enqueue(okResponse(bytes))

        download()

        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun `a missing file is an http failure that writes nothing`() {
        server.enqueue(statusResponse(404))

        val reply = download()

        assertEquals(FetchFailure.Http(404), reply.failure)
        assertEquals(0L, reply.bytesWritten)
        assertFalse(target.exists())
        assertFalse(partial.exists())
    }

    @Test
    fun `a failed download keeps the file it would have replaced`() {
        target.writeText("old")
        server.enqueue(statusResponse(503))

        download()

        assertEquals("old", target.readText())
    }

    @Test
    fun `a content length over the limit writes nothing`() {
        server.enqueue(lateBodyResponse(patternBytes(MEDIA_BYTES)))

        val reply = download(maxBytes = MEDIA_BYTES - 1L)

        assertEquals(FetchFailure.TooLarge, reply.failure)
        assertFalse(target.exists())
        assertFalse(partial.exists())
    }

    @Test
    fun `a body without a length that runs past the limit leaves no partial file`() {
        server.enqueue(MockResponse.Builder().chunkedBody("z".repeat(MEDIA_BYTES), maxChunkSize = CHUNK_BYTES).build())

        val reply = download(maxBytes = MEDIA_BYTES / 2L)

        assertEquals(FetchFailure.TooLarge, reply.failure)
        assertFalse(target.exists())
        assertFalse(partial.exists())
    }

    @Test
    fun `a download cut off halfway leaves no partial file`() {
        server.enqueue(cutOffResponse(patternBytes(MEDIA_BYTES)))

        val reply = download()

        assertEquals(FetchFailure.Io, reply.failure)
        assertFalse(target.exists())
        assertFalse(partial.exists())
    }

    @Test
    fun `a download that stalls halfway times out and leaves no partial file`() {
        server.enqueue(stalledResponse(patternBytes(MEDIA_BYTES)))

        val reply = download()

        assertEquals(FetchFailure.Timeout, reply.failure)
        assertFalse(target.exists())
        assertFalse(partial.exists())
    }

    @Test
    fun `a download into a folder that does not exist is an io failure`() {
        server.enqueue(okResponse(patternBytes(MEDIA_BYTES)))

        val reply = client.download(server.urlOf(MEDIA_PATH), File(folder.root, "missing/cover.png"), MAX_IMAGE_BYTES.toLong())

        assertEquals(FetchFailure.Io, reply.failure)
    }

    @Test
    fun `a file url is never downloaded`() {
        val reply = client.download("file:///etc/hosts", target, MAX_IMAGE_BYTES.toLong())

        assertEquals(FetchFailure.SchemeNotAllowed, reply.failure)
        assertFalse(target.exists())
    }

    private companion object {
        const val MEDIA_PATH = "/v1/media/cover.png"

        // Several copy buffers long, so a cut or stall halfway happens mid-stream.
        const val MEDIA_BYTES = 100_000
        const val CHUNK_BYTES = 1024
    }
}
