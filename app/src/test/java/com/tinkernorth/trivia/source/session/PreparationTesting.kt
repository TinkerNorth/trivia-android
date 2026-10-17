// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.BuildConfig
import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.net.TriviaHttpClient
import com.tinkernorth.trivia.core.net.userAgentFor
import com.tinkernorth.trivia.source.portrait.PortraitFiles
import com.tinkernorth.trivia.source.portrait.SegmentationGateway
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** The api/sample tree, the static server the contract ships. */
internal fun sampleDir(): File = File(System.getProperty("trivia.apiDir")?.let(::File) ?: File(appModuleDir().parentFile, "api"), "sample")

/**
 * Serves api/sample as a static host would, plus [extra] documents and files by path; anything else is a
 * 404. A path in [held] is answered only once its latch is released, so a test can catch a preparation
 * mid-download.
 */
internal class SampleDispatcher : Dispatcher() {
    val extra = ConcurrentHashMap<String, MockResponse>()
    val held = ConcurrentHashMap<String, CountDownLatch>()
    val arrived = ConcurrentHashMap<String, CountDownLatch>()
    val requested: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())

    // While set, every media request waits for it, so a test can count downloads in flight.
    @Volatile var mediaGate: CountDownLatch? = null
    val mediaInFlight = AtomicInteger()

    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath
        requested += path
        arrived[path]?.countDown()
        held[path]?.await(HOLD_SECONDS, TimeUnit.SECONDS)
        mediaGate?.takeIf { path.startsWith(MEDIA_PATH) }?.let { gate ->
            mediaInFlight.incrementAndGet()
            gate.await(HOLD_SECONDS, TimeUnit.SECONDS)
        }
        extra[path]?.let { return it }
        val file = File(sampleDir(), path.removePrefix("/"))
        if (!file.isFile) return MockResponse.Builder().code(HTTP_NOT_FOUND).build()
        return MockResponse.Builder().body(Buffer().write(file.readBytes())).build()
    }

    /** Holds [path] until the returned latch is released, and counts down [arrival] when it is asked for. */
    fun hold(
        path: String,
        arrival: CountDownLatch,
    ): CountDownLatch {
        val gate = CountDownLatch(1)
        held[path] = gate
        arrived[path] = arrival
        return gate
    }

    private companion object {
        const val HOLD_SECONDS = 10L
        const val HTTP_NOT_FOUND = 404
        const val MEDIA_PATH = "/v1/media/"
    }
}

/**
 * A client like the app's but patient: a request the test holds back must not time out before the test
 * lets it go.
 */
internal fun patientClient(): TriviaHttpClient =
    TriviaHttpClient(true, userAgentFor(BuildConfig.VERSION_NAME), { true }, PATIENT_MS, PATIENT_MS)

private const val PATIENT_MS = 10_000

/** Fails every portrait, as the app does until segmentation ships, or cuts each one out when told to. */
internal class FakeSegmentation(
    private val succeeds: Boolean = false,
) : SegmentationGateway {
    val asked = mutableListOf<Pair<File, Focus>>()
    var released = 0

    override suspend fun cutOut(
        original: File,
        focus: Focus,
        target: PortraitFiles,
    ): Boolean {
        asked += original to focus
        if (succeeds) {
            target.mask.writeBytes(original.readBytes())
            target.cutout.writeBytes(original.readBytes())
        }
        return succeeds
    }

    override fun release() {
        released += 1
    }
}

/** Says the device lacks the glyphs for [missing] texts, and keeps what it was asked about. */
internal class FakeGlyphs(
    private val missing: Set<String>,
) : GlyphChecker {
    val asked = mutableListOf<String>()

    override fun canDraw(text: String): Boolean {
        asked += text
        return text !in missing
    }
}

/** The app's two themes as the bundled documents give them; the light one only needs to differ here. */
internal fun builtInTheme(id: String): SlideTheme? =
    when (id) {
        "tinkernorth" -> TINKERNORTH_SLIDE_THEME
        "tinkernorth-light" -> TINKERNORTH_SLIDE_THEME.copy(id = "tinkernorth-light", name = "TinkerNorth light")
        else -> null
    }
