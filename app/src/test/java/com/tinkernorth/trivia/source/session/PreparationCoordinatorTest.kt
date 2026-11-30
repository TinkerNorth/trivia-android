// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.content.APP_VERSION
import com.tinkernorth.trivia.core.content.parseCatalog
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import com.tinkernorth.trivia.core.net.DocumentGateway
import com.tinkernorth.trivia.core.net.urlOf
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.DegradeReport
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.session.ReadyLinePart
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.core.session.decodeSessionAssets
import com.tinkernorth.trivia.core.session.mediaFileName
import com.tinkernorth.trivia.core.session.readyLineParts
import com.tinkernorth.trivia.core.session.sha256Hex
import com.tinkernorth.trivia.core.slideshow.MovieSlides
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import com.tinkernorth.trivia.source.catalog.BundledPack
import com.tinkernorth.trivia.source.portrait.FakeSegmentation
import com.tinkernorth.trivia.source.portrait.HeaderMasks
import com.tinkernorth.trivia.source.portrait.PortraitMaker
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// The api/sample server through the real HTTP client, preparing into a temporary folder; only
// segmentation, the device's glyphs and the decoder behind the masks (read from the pictures' headers
// here) are fakes. What each rule decides is pinned by the core tests; this one pins that preparation
// applies them to a whole pack, end to end.
class PreparationCoordinatorTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val sample = SampleDispatcher()
    private val root: File get() = File(folder.root, "sessions")
    private var usable = 10_000L * BYTES_PER_MB
    private var spaceCheck: () -> Long = { usable }
    private val files = SessionFilesGateway({ root }) { spaceCheck() }
    private var segmentation = FakeSegmentation()
    private val glyphs = FakeGlyphs(missing = setOf("🐻🍯🎈"))
    private var localNetworkAllowed = true
    private var now = WALL_CLOCK_MS
    private val saved by lazy { SavedPackStore({ File(folder.root, "saved") }, APP_JSON, { a, b -> a.copyTo(b) }) }
    private var sessions = 0
    private var mediaPlayable = true

    private val coordinator: PreparationCoordinator by lazy {
        PreparationCoordinator(
            documents = DocumentGateway(patientClient(), Dispatchers.IO) {},
            client = patientClient(),
            files = files,
            portraits = PortraitMaker(HeaderMasks(), segmentation),
            glyphs = glyphs,
            json = APP_JSON,
            io = Dispatchers.IO,
            environment =
                PreparationEnvironment(
                    allowCleartext = true,
                    localNetworkAllowed = { localNetworkAllowed },
                    builtInTheme = ::builtInTheme,
                    canPlay = { _, _ -> mediaPlayable },
                    newSessionId = { "session-${++sessions}" },
                    wallClockMs = { now },
                    bundledPack = { File(appModuleDir(), "src/main/res/raw/movie_night_mix.json").readBytes() },
                ),
            savedPacks = saved,
        )
    }

    private val catalog: Catalog by lazy {
        val bytes = File(sampleDir(), "v1/catalog.json").readBytes()
        (parseCatalog(bytes, server.urlOf("/v1/catalog.json"), APP_VERSION, APP_JSON, allowCleartext = true) as Parsed.Ok).model
    }

    private fun entry(id: String): PackEntry = catalog.packs.single { it.id == id }

    private fun url(path: String): String = server.urlOf("/v1/$path")

    private fun request(
        id: String,
        themeChoice: SlideThemeChoice = SlideThemeChoice.PackDefault,
        secondsPerSlide: Int? = null,
    ) = PreparationRequest(entry(id), catalog, themeChoice, secondsPerSlide)

    private suspend fun prepared(request: PreparationRequest): LoadedSession = preparedWithSlides(request).session

    private suspend fun preparedWithSlides(request: PreparationRequest): PreparedSession {
        val result = coordinator.prepare(request)
        return (result as? PreparationResult.Prepared)?.session ?: throw AssertionError("expected a prepared session, got $result")
    }

    @Before
    fun startServer() {
        server.dispatcher = sample
        server.start()
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun `the shipped mix can be played and restored without contacting a server`() =
        runTest {
            val request = PreparationRequest(BundledPack.entry, BundledPack.catalog, movieStartsAtMs = now + 60_000)
            val result = preparedWithSlides(request)
            val session = result.session
            assertEquals(BundledPack.entry.questionCount, session.pack.questions.size)
            assertEquals(BundledPack.entry.title, session.metadata.packTitle)
            assertEquals(request.movieStartsAtMs, session.metadata.movieStartsAtMs)
            assertTrue(result.slides is MovieSlides)
            assertNull(result.loadMedia)
            assertTrue(sample.requested.isEmpty())
            assertEquals(
                session,
                com.tinkernorth.trivia.core.session.keptSessionOf(
                    session.metadata,
                    File(session.folder, PACK_FILE).readBytes(),
                    File(session.folder, ASSETS_FILE).readBytes(),
                    session.folder,
                    APP_JSON,
                    allowCleartext = true,
                ),
            )
        }

    @Test
    fun `timed questions survive before media arrives and the next launch repairs only missing files`() =
        runTest {
            val origin = url("catalog.json")
            val request = request(MOVIE_NIGHT).copy(catalog = catalog.copy(sourceUrl = origin), movieStartsAtMs = now + 60_000)
            val key = SavedPackStore.key(origin, request.entry)
            val first = preparedWithSlides(request)
            assertTrue(
                first.session.assets.files
                    .isEmpty(),
            )
            assertEquals(listOf("/v1/packs/sample-movie-night.json"), sample.requested)
            assertEquals(SavedPackQuality.Questions, saved.available.value[key])

            val offline = preparedWithSlides(request.copy(catalog = request.catalog.copy(fromDisk = true)))
            assertEquals(first.session.pack, offline.session.pack)
            assertEquals(1, sample.requested.size)
            assertNull(offline.loadMedia)

            val partial = checkNotNull(first.loadMedia).invoke()
            assertTrue(
                partial.session.assets.files
                    .isNotEmpty(),
            )
            assertEquals(SavedPackQuality.Questions, saved.available.value[key])
            sample.requested.clear()
            val missing = "/v1/media/movie-night/missing-castle.png"
            val replacement = File(sampleDir(), "v1/media/movie-night/fish.png").readBytes()
            sample.extra[missing] = MockResponse.Builder().body(okio.Buffer().write(replacement)).build()
            val retry = preparedWithSlides(request)
            val repaired = checkNotNull(retry.loadMedia).invoke()
            val expected = partial.session.assets.files.keys + url("media/movie-night/missing-castle.png")
            assertEquals(expected, repaired.session.assets.files.keys)
            assertEquals(SavedPackQuality.Prepared, saved.available.value[key])
            assertEquals(2, sample.requested.size)
            assertTrue(sample.requested.first().endsWith("sample-movie-night.json"))
        }

    @Test
    fun `a full pack survives another show and expires into a single conditional fetch`() =
        runTest {
            val origin = url("catalog.json")
            val raw = """{"schemaVersion":1,"questions":[{"id":"one","type":"true_false","statement":"A?","answer":true}]}"""
            val path = "/v1/packs/sample-movie-night.json"
            val etag = "last-good"
            sample.extra[path] =
                MockResponse
                    .Builder()
                    .body(raw)
                    .addHeader("ETag", etag)
                    .build()
            val request = request(MOVIE_NIGHT).copy(catalog = catalog.copy(sourceUrl = origin))
            val key = SavedPackStore.key(origin, request.entry)
            val first = prepared(request)
            assertEquals(SavedPackQuality.Prepared, saved.available.value[key])
            prepared(PreparationRequest(BundledPack.entry, BundledPack.catalog))
            files.delete(first.metadata.sessionId)
            assertEquals(first.pack, prepared(request).pack)
            assertEquals(1, sample.requested.size)

            now += TimeUnit.DAYS.toMillis(2)
            sample.extra[path] = MockResponse.Builder().code(304).build()
            assertEquals(first.pack, prepared(request).pack)
            assertEquals(first.pack, prepared(request).pack)
            assertEquals(2, sample.requested.size)
            server.takeRequest(1, TimeUnit.SECONDS)
            assertEquals(etag, server.takeRequest(1, TimeUnit.SECONDS)?.headers["If-None-Match"])
        }

    // ── The movie night sample ──────────────────────────────────────────────

    @Test
    fun `a timed show can play its saved questions before the first media request`() =
        runTest {
            val prepared = preparedWithSlides(request(MOVIE_NIGHT).copy(movieStartsAtMs = WALL_CLOCK_MS + 60_000))
            val session = prepared.session
            assertEquals(11, session.pack.questions.size)
            assertTrue(prepared.slides is MovieSlides)
            assertTrue(session.assets.files.isEmpty())
            assertEquals(session.assets, decodeSessionAssets(File(session.folder, ASSETS_FILE).readBytes(), APP_JSON))
            assertEquals(listOf("/v1/packs/sample-movie-night.json"), sample.requested.toList())

            val enhanced = requireNotNull(prepared.loadMedia).invoke().session
            assertEquals(session.metadata.sessionId, enhanced.metadata.sessionId)
            assertTrue(enhanced.assets.files.isNotEmpty())
            assertEquals(enhanced.assets, decodeSessionAssets(File(session.folder, ASSETS_FILE).readBytes(), APP_JSON))
        }

    @Test
    fun `the movie night sample is prepared with its questions, its skip and its one missing picture`() =
        runTest {
            val prepared = preparedWithSlides(request(MOVIE_NIGHT))
            val session = prepared.session

            assertEquals(11, session.pack.questions.size)
            assertEquals(22, prepared.slides.size)
            val expectedReport = DegradeReport(unknownTypeQuestions = 1, failedPictures = 1, emojiWithoutGlyphs = 1)
            assertEquals(expectedReport, session.assets.report)
            assertEquals(listOf(ReadyLinePart.NeedNewerApp(1), ReadyLinePart.PicturesMissing(1)), readyLineParts(session.assets.report))
            assertEquals(PreparationProgress(PreparationStage.Done, summary = expectedReport), coordinator.progress.value)
        }

    @Test
    fun `the session is named, dated and fingerprinted from its own pack`() =
        runTest {
            val session = prepared(request(MOVIE_NIGHT))

            val packBytes = File(sampleDir(), "v1/packs/sample-movie-night.json").readBytes()
            with(session.metadata) {
                assertEquals("session-1", sessionId)
                assertEquals(MOVIE_NIGHT, packId)
                assertEquals("Sample: movie night", packTitle)
                assertEquals(sha256Hex(packBytes), packVersionHash)
                assertEquals(WALL_CLOCK_MS, createdAtMs)
                assertEquals("pack", themeChoice)
            }
        }

    @Test
    fun `the folder holds the pack as downloaded, the assets and every picture that arrived`() =
        runTest {
            val session = prepared(request(MOVIE_NIGHT))

            val folder = File(root, "session-1")
            assertEquals(folder, session.folder)
            assertArrayEquals(File(sampleDir(), "v1/packs/sample-movie-night.json").readBytes(), File(folder, PACK_FILE).readBytes())
            assertEquals(session.assets, decodeSessionAssets(File(folder, ASSETS_FILE).readBytes(), APP_JSON))
            val expectedFiles = MOVIE_NIGHT_PICTURES.associate { url(it) to mediaFileName(url(it), "png") }
            assertEquals(expectedFiles, session.assets.files)
            assertEquals(expectedFiles.values.toSet() + PACK_FILE + ASSETS_FILE, folder.list().orEmpty().toSet())
            val fish = File(folder, expectedFiles.getValue(url(FISH)))
            assertArrayEquals(File(sampleDir(), "v1/media/movie-night/fish.png").readBytes(), fish.readBytes())
        }

    @Test
    fun `the movie night sample plays in the built-in theme with the bundled track`() =
        runTest {
            val session = prepared(request(MOVIE_NIGHT))

            assertEquals(TINKERNORTH_SLIDE_THEME, session.packTheme)
            assertNull(session.music)
            assertNull(session.assets.music)
        }

    @Test
    fun `only emoji shown as text are checked for glyphs`() =
        runTest {
            val session = prepared(request(MOVIE_NIGHT))

            assertEquals(listOf("🐻🍯🎈"), glyphs.asked)
            assertEquals(listOf("pooh-emoji"), session.assets.emojiWithoutGlyphs)
        }

    // ── The space explorers sample ──────────────────────────────────────────

    @Test
    fun `the space sample plays in its own theme with its own track, fonts and backgrounds`() =
        runTest {
            val session = prepared(request(SPACE))

            assertEquals("sample-space", session.packTheme.id)
            assertEquals(catalog.themes.getValue("sample-space"), session.packTheme)
            assertEquals(catalog.audio.getValue("sample-chime"), session.music)
            // Every file arrived; only Sally Ride's photo is left uncut, as the fake device cuts nothing out.
            assertEquals(DegradeReport(portraitsNotCutOut = 1), session.assets.report)
            val kept = session.assets.files
            assertEquals(mediaFileName(url(FONT), "ttf"), kept[url(FONT)])
            assertEquals(mediaFileName(url(CHIME), "ogg"), kept[url(CHIME)])
            assertEquals(mediaFileName(url(STARFIELD), "png"), kept[url(STARFIELD)])
            assertEquals(mediaFileName(url(STAR), "png"), kept[url(STAR)])
        }

    @Test
    fun `every portrait mode is decided from the pictures that arrived`() =
        runTest {
            val session = prepared(request(SPACE))

            val portraits = session.assets.portraits
            val armstrong = StoredPortrait(PortraitMode.Prepared, "star-armstrong.mask.png", mediaFileName(url(CUTOUT), "png"))
            assertEquals(armstrong, portraits["star-armstrong"])
            val jemison = StoredPortrait(PortraitMode.Derived, "star-jemison.mask.png", mediaFileName(url(WEBP_CUTOUT), "webp"))
            assertEquals(jemison, portraits["star-jemison"])
            assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = mediaFileName(url(ORIGINAL), "jpg")), portraits["star-ride"])
            assertEquals(StoredPortrait(PortraitMode.Placeholder), portraits["star-glenn"])
        }

    @Test
    fun `the masks are made in the session folder, from the silhouette and from the cutout`() =
        runTest {
            val session = prepared(request(SPACE))

            val silhouette = File(session.folder, mediaFileName(url(SILHOUETTE), "png"))
            val cutout = File(session.folder, mediaFileName(url(WEBP_CUTOUT), "webp"))
            assertArrayEquals(silhouette.readBytes(), File(session.folder, "star-armstrong.mask.png").readBytes())
            assertArrayEquals(cutout.readBytes(), File(session.folder, "star-jemison.mask.png").readBytes())
        }

    @Test
    fun `only the original photo is offered for cutting out, around its focus, and segmentation is released`() =
        runTest {
            prepared(request(SPACE))

            val folder = File(root, "session-1")
            assertEquals(listOf(File(folder, mediaFileName(url(ORIGINAL), "jpg")) to Focus(0.51f, 0.35f)), segmentation.asked)
            assertEquals(1, segmentation.released)
        }

    @Test
    fun `a portrait cut out on the device keeps the files it was written to`() =
        runTest {
            segmentation = FakeSegmentation(succeeds = true)

            val session = prepared(request(SPACE))

            val ride = StoredPortrait(PortraitMode.OnDevice, mask = "star-ride.mask.png", reveal = "star-ride.cutout.png")
            assertEquals(ride, session.assets.portraits["star-ride"])
            assertTrue(File(session.folder, "star-ride.mask.png").isFile)
            assertEquals(DegradeReport(), session.assets.report)
        }

    @Test
    fun `a portrait the device cannot cut out shows its photo, and the report counts it outside the Ready line`() =
        runTest {
            val session = prepared(request(SPACE))

            val ride = StoredPortrait(PortraitMode.Placeholder, reveal = mediaFileName(url(ORIGINAL), "jpg"))
            assertEquals(ride, session.assets.portraits["star-ride"])
            assertEquals(1, session.assets.report.portraitsNotCutOut)
            assertEquals(emptyList<ReadyLinePart>(), readyLineParts(session.assets.report))
            assertFalse(File(session.folder, "star-ride.mask.png").exists())
        }

    @Test
    fun `the pack's own seconds shape its slides unless the host chose others`() =
        runTest {
            val own = preparedWithSlides(request(SPACE))
            val chosen = preparedWithSlides(request(SPACE, secondsPerSlide = 15))

            assertEquals(listOf(40_000L, 25_000L, 30_000L, 25_000L), own.slides.take(4).map { it.durationMs })
            assertEquals(List(14) { 15_000L }, chosen.slides.map { it.durationMs })
        }

    @Test
    fun `the host's slide theme is recorded while the pack keeps its own theme`() =
        runTest {
            val session = prepared(request(SPACE, themeChoice = SlideThemeChoice.TinkerNorthLight))

            assertEquals("tinkernorth-light", session.metadata.themeChoice)
            assertEquals("sample-space", session.packTheme.id)
        }

    @Test
    fun `a track that does not arrive leaves the bundled one playing, and says so`() =
        runTest {
            sample.extra["/v1/$CHIME"] = statusOf(404)

            val session = prepared(request(SPACE))

            assertNull(session.music)
            assertNull(session.assets.music)
            // Sally Ride's photo is left uncut as well: the fake device cuts nothing out.
            assertEquals(DegradeReport(musicFailed = true, portraitsNotCutOut = 1), session.assets.report)
        }

    @Test
    fun `the session is called by the pack's own title, else by its entry's`() =
        runTest {
            sample.extra["/v1/packs/titled.json"] = okJson(packWith(fields = """"title": "The pack's own name","""))
            sample.extra["/v1/packs/untitled.json"] = okJson(packWith())

            val titled = prepared(PreparationRequest(oddEntry(path = "packs/titled.json"), catalog))
            val untitled = prepared(PreparationRequest(oddEntry(path = "packs/untitled.json"), catalog))

            assertEquals("The pack's own name", titled.metadata.packTitle)
            assertEquals("Odd files", untitled.metadata.packTitle)
            assertEquals("odd", titled.metadata.packId)
        }

    @Test
    fun `media download three at a time, never more`() =
        runTest {
            val gate = CountDownLatch(1)
            sample.mediaGate = gate

            val preparation = async(Dispatchers.IO) { coordinator.prepare(request(SPACE)) }
            val allArrived = withContext(Dispatchers.IO) { sample.firstThree.await(WAIT_SECONDS, TimeUnit.SECONDS) }
            gate.countDown()

            assertTrue("three downloads reached the server", allArrived)
            assertTrue(preparation.await() is PreparationResult.Prepared)
            assertEquals(3, sample.peakMedia.get())
        }

    // ── Files that are not what they claim ──────────────────────────────────

    @Test
    fun `a picture that is not an image, or a cutout without transparency, counts as missing`() =
        runTest {
            sample.extra["/v1/packs/odd.json"] = okJson(ODD_PACK)
            sample.extra["/v1/media/not-a-picture.png"] = okJson("""{"surprise": true}""")

            val session = prepared(PreparationRequest(oddEntry(), catalog))

            assertEquals(2, session.assets.report.failedPictures)
            assertFalse(url("not-a-picture.png") in session.assets.files)
            assertEquals(StoredPortrait(PortraitMode.Placeholder), session.assets.portraits["opaque"])
            assertFalse(File(session.folder, mediaFileName(url("not-a-picture.png"), "png")).exists())
        }

    @Test
    fun `a shared picture is downloaded once and cannot become a soundtrack`() =
        runTest {
            val shared = url(FISH)
            val json =
                """{"schemaVersion":1,"audio":"sample-chime","questions":[""" +
                    """{"id":"q1","type":"true_false","statement":"Fish?","answer":true,"image":"$shared"},""" +
                    """{"id":"q2","type":"true_false","statement":"Again?","answer":true,"image":"$shared"}]}"""
            sample.extra["/v1/packs/odd.json"] = okJson(json)
            val track = catalog.audio.getValue("sample-chime").copy(url = shared)
            val session = prepared(PreparationRequest(oddEntry(), catalog.copy(audio = mapOf(track.id to track))))

            assertEquals(1, sample.requested.count { it == "/v1/$FISH" })
            assertEquals(0, session.assets.report.failedPictures)
            assertTrue(session.assets.report.musicFailed)
            assertTrue(session.fileFor(shared)?.isFile == true)
            assertNull(session.music)
        }

    @Test
    fun `files the device cannot decode are counted as missing before Ready`() =
        runTest {
            mediaPlayable = false
            val session = prepared(request(SPACE))
            assertTrue(session.assets.report.failedPictures > 0)
            assertTrue(session.assets.report.fontsFailed)
            assertTrue(session.assets.report.musicFailed)
            assertTrue(session.assets.files.isEmpty())
            assertNull(session.music)
        }

    @Test
    fun `a replacement waits until the old portrait resources have been released`() =
        runTest {
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            segmentation =
                FakeSegmentation {
                    entered.countDown()
                    release.await(WAIT_SECONDS, TimeUnit.SECONDS)
                }
            val first = async(Dispatchers.IO) { coordinator.prepare(request(MOVIE_NIGHT)) }
            try {
                assertTrue(withContext(Dispatchers.IO) { entered.await(WAIT_SECONDS, TimeUnit.SECONDS) })
                first.cancel()
                val next = async(start = CoroutineStart.UNDISPATCHED) { coordinator.prepare(request(SPACE)) }
                assertFalse(sample.requested.contains("/v1/packs/$SPACE.json"))
                release.countDown()
                assertTrue(next.await() is PreparationResult.Prepared)
                assertEquals(PreparationStage.Done, coordinator.progress.value.stage)
            } finally {
                release.countDown()
            }
        }

    // ── Hard errors ─────────────────────────────────────────────────────────

    @Test
    fun `a pack the server does not have is an unexpected response, and nothing is written`() =
        runTest {
            assertFailure(PreparationFailure.UnexpectedResponse, oddEntry(path = "packs/missing.json"))
        }

    @Test
    fun `a pack the server refuses is access refused`() =
        runTest {
            sample.extra["/v1/packs/locked.json"] = statusOf(403)

            assertFailure(PreparationFailure.AccessRefused, oddEntry(path = "packs/locked.json"))
        }

    @Test
    fun `a server that keeps failing is unreachable after the one retry`() =
        runTest {
            sample.extra["/v1/packs/busy.json"] = statusOf(503)

            assertFailure(PreparationFailure.Unreachable, oddEntry(path = "packs/busy.json"))
            assertEquals(2, sample.requested.count { it == "/v1/packs/busy.json" })
        }

    @Test
    fun `a pack that is not one the app can read says why`() =
        runTest {
            sample.extra["/v1/packs/text.json"] = okJson("questions?")
            sample.extra["/v1/packs/empty.json"] = okJson("""{"schemaVersion": 1, "questions": []}""")

            assertFailure(PreparationFailure.Unreadable(RejectReason.NotJson), oddEntry(path = "packs/text.json"))
            assertFailure(PreparationFailure.Unreadable(RejectReason.NoValidQuestions), oddEntry(path = "packs/empty.json"))
        }

    @Test
    fun `a pack from a newer contract asks for a newer app`() =
        runTest {
            sample.extra["/v1/packs/future.json"] = okJson("""{"schemaVersion": 2, "questions": []}""")

            assertFailure(PreparationFailure.NeedsNewerApp, oddEntry(path = "packs/future.json"))
        }

    @Test
    fun `a pack on the local network waits for the permission without a request`() =
        runTest {
            localNetworkAllowed = false
            val lanEntry = PackEntry(id = "lan", title = "LAN", url = "http://192.168.1.20:8787/v1/packs/lan.json")

            val result = coordinator.prepare(PreparationRequest(lanEntry, catalog))

            assertEquals(PreparationResult.Failed(PreparationFailure.LocalNetworkPermissionNeeded), result)
            assertEquals(0, server.requestCount)
        }

    @Test
    fun `a pack that may need more room than the device has is refused before anything is written`() =
        runTest {
            usable = 60L * BYTES_PER_MB

            val result = coordinator.prepare(request(MOVIE_NIGHT))

            val packBytes = File(sampleDir(), "v1/packs/sample-movie-night.json").length()
            val needed = packBytes + 9 * 8L * BYTES_PER_MB + 50L * BYTES_PER_MB
            assertEquals(PreparationResult.Failed(PreparationFailure.NotEnoughSpace(needed)), result)
            assertFalse(root.exists())
            assertEquals(listOf("/v1/packs/sample-movie-night.json"), sample.requested.toList())
        }

    @Test
    fun `repeated portraits share one mask and a falling reserve prevents writing the next file`() =
        runTest {
            val pack =
                """{"schemaVersion":1,"questions":[""" +
                    listOf("first", "second").joinToString(",") {
                        """{"id":"$it","type":"mystery_star","name":"Star","clues":["Clue"],"portrait":{"cutout":"${url(CUTOUT)}"}}"""
                    } + "]}"
            sample.extra["/v1/packs/odd.json"] = okJson(pack)
            val request = PreparationRequest(oddEntry(), catalog)
            val kept = prepared(request)
            assertEquals(
                kept.assets.portraits
                    .getValue("first")
                    .mask,
                kept.assets.portraits
                    .getValue("second")
                    .mask,
            )
            assertEquals(
                1,
                kept.folder
                    .listFiles()
                    .orEmpty()
                    .count { it.name.endsWith(".mask.png") },
            )

            var checks = 0
            spaceCheck = { if (++checks == 1) Long.MAX_VALUE else 50L * BYTES_PER_MB }
            val failed = coordinator.prepare(request) as PreparationResult.Failed
            assertTrue(failed.failure is PreparationFailure.NotEnoughSpace)
            assertFalse(files.folderOf("session-2").exists())
        }

    // ── Cancelling, and other sessions ──────────────────────────────────────

    @Test
    fun `cancelling deletes the new folder, mid-download, and leaves every other session alone`() =
        runTest {
            keepOtherSession()
            val arrival = CountDownLatch(1)
            val gate = sample.hold("/v1/media/themes/sample-space/starfield.png", arrival)

            val preparation = async(Dispatchers.IO) { coordinator.prepare(request(SPACE)) }
            withContext(Dispatchers.IO) { assertTrue(arrival.await(WAIT_SECONDS, TimeUnit.SECONDS)) }
            assertTrue(File(root, "session-1").isDirectory)
            preparation.cancel()
            gate.countDown()
            withContext(Dispatchers.IO) { runCatching { preparation.await() } }

            assertFalse(File(root, "session-1").exists())
            assertEquals(setOf(OTHER_SESSION), root.list().orEmpty().toSet())
            assertEquals(PreparationProgress(), coordinator.progress.value)
            assertEquals(1, segmentation.released)
        }

    @Test
    fun `preparing a new session never touches another session's folder`() =
        runTest {
            val other = keepOtherSession()

            prepared(request(MOVIE_NIGHT))

            assertEquals(setOf(PACK_FILE), other.list().orEmpty().toSet())
            assertEquals(setOf(OTHER_SESSION, "session-1"), root.list().orEmpty().toSet())
        }

    private suspend fun assertFailure(
        expected: PreparationFailure,
        entry: PackEntry,
    ) {
        assertEquals(PreparationResult.Failed(expected), coordinator.prepare(PreparationRequest(entry, catalog)))
        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
        assertEquals(PreparationProgress(), coordinator.progress.value)
    }

    private fun keepOtherSession(): File {
        files.create(OTHER_SESSION)
        files.write(OTHER_SESSION, PACK_FILE, "{}".toByteArray())
        files.release(OTHER_SESSION)
        return File(root, OTHER_SESSION)
    }

    private fun oddEntry(path: String = "packs/odd.json"): PackEntry = PackEntry(id = "odd", title = "Odd files", url = url(path))

    private fun packWith(fields: String = ""): String =
        """{"schemaVersion": 1, $fields "questions": [""" +
            """{"id": "q1", "type": "true_false", "statement": "Up has balloons.", "answer": true}]}"""

    private fun okJson(text: String): MockResponse = MockResponse.Builder().body(text).build()

    private fun statusOf(code: Int): MockResponse = MockResponse.Builder().code(code).build()

    private companion object {
        const val MOVIE_NIGHT = "sample-movie-night"
        const val SPACE = "sample-space-explorers"
        const val OTHER_SESSION = "older-session"
        const val WALL_CLOCK_MS = 1_760_000_000_000L
        const val WAIT_SECONDS = 10L
        const val FISH = "media/movie-night/fish.png"
        const val FONT = "media/fonts/space-display.ttf"
        const val CHIME = "media/audio/sample-chime.ogg"
        const val STARFIELD = "media/themes/sample-space/starfield.png"
        const val STAR = "media/themes/sample-space/star.png"
        const val SILHOUETTE = "media/space/neil-armstrong-silhouette.png"
        const val CUTOUT = "media/space/neil-armstrong-cutout.png"
        const val WEBP_CUTOUT = "media/space/mae-jemison-cutout.webp"
        const val ORIGINAL = "media/space/sally-ride-original.jpg"

        // Every picture the movie night sample names that the sample server has.
        val MOVIE_NIGHT_PICTURES =
            listOf(
                FISH,
                "media/movie-night/globe.png",
                "media/movie-night/rocket.png",
                "media/movie-night/crown.png",
                "media/movie-night/balloons.png",
                "media/movie-night/snowflake.png",
                "media/movie-night/emoji/1f3ce.png",
                "media/movie-night/emoji/26a1.png",
            )

        // A pictogram that is not a picture, and a cutout that is a picture without transparency.
        const val ODD_PACK =
            """{"schemaVersion": 1, "questions": [""" +
                """{"id": "q1", "type": "true_false", "statement": "Up has balloons.", "answer": true,""" +
                """ "image": "../media/not-a-picture.png"},""" +
                """{"id": "opaque", "type": "mystery_star", "name": "Neil Armstrong", "clues": ["Moon."],""" +
                """ "portrait": {"cutout": "../media/movie-night/cover.png"}}]}"""
    }
}
