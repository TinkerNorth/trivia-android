// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.portrait.PictureFacts
import com.tinkernorth.trivia.core.portrait.PortraitAvailability
import com.tinkernorth.trivia.core.session.StoredPortrait
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

// The way each portrait is made, with the pictures' decoding and cutting out faked by file name: which
// files a portrait names, and how a way that fails on its pictures hands over to the next.
class PortraitMakerTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var folder: PortraitFolder
    private var segmentation = FakeSegmentation()

    @Before
    fun keepPictures() {
        for (name in listOf(SILHOUETTE_FILE, CUTOUT_FILE, ORIGINAL_FILE)) File(temporary.root, name).writeText(name)
        folder = PortraitFolder(KEPT) { name -> File(temporary.root, name) }
    }

    private fun maker(masks: MaskGateway): PortraitMaker = PortraitMaker(masks, segmentation)

    private fun everyPicture(): FakeMasks = FakeMasks(sizes = SAME_SIZE, shapes = setOf(SILHOUETTE_FILE, CUTOUT_FILE))

    // ── Prepared ────────────────────────────────────────────────────────────

    @Test
    fun `a prepared portrait masks the silhouette and reveals the cutout`() =
        runTest {
            val masks = everyPicture()

            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Prepared, mask = MASK, reveal = CUTOUT_FILE), portrait)
            assertEquals(listOf(SILHOUETTE_FILE to MASK), masks.written)
            assertTrue(segmentation.asked.isEmpty())
        }

    @Test
    fun `a silhouette the decoder reads at another size than the cutout leaves the cutout to make the mask`() =
        runTest {
            val sizes = mapOf(SILHOUETTE_FILE to PictureSize(480, 601), CUTOUT_FILE to PictureSize(480, 600))
            val masks = FakeMasks(sizes = sizes, shapes = setOf(SILHOUETTE_FILE, CUTOUT_FILE))

            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Derived, mask = MASK, reveal = CUTOUT_FILE), portrait)
            assertEquals(listOf(CUTOUT_FILE to MASK), masks.written)
        }

    @Test
    fun `a silhouette whose transparency outlines no shape leaves the cutout to make the mask`() =
        runTest {
            val masks = FakeMasks(sizes = SAME_SIZE, shapes = setOf(CUTOUT_FILE))

            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Derived, mask = MASK, reveal = CUTOUT_FILE), portrait)
        }

    @Test
    fun `a good silhouette with an empty reveal falls back to the original photo`() =
        runTest {
            val masks = FakeMasks(sizes = SAME_SIZE, shapes = setOf(SILHOUETTE_FILE))
            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = ORIGINAL_FILE), portrait)
            assertEquals(listOf(File(temporary.root, ORIGINAL_FILE) to FOCUS), segmentation.asked)
            assertTrue(masks.written.isEmpty())
        }

    // ── Derived ─────────────────────────────────────────────────────────────

    @Test
    fun `a derived portrait masks the cutout and reveals it`() =
        runTest {
            val masks = everyPicture()
            val star = STAR.copy(portrait = PortraitSources(cutout = CUTOUT_URL))

            val portrait = maker(masks).portraitOf(star, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Derived, mask = MASK, reveal = CUTOUT_FILE), portrait)
            assertEquals(listOf(CUTOUT_FILE to MASK), masks.written)
        }

    @Test
    fun `a cutout that makes no mask leaves the original to cut out, then its placeholder`() =
        runTest {
            val masks = FakeMasks(sizes = SAME_SIZE)

            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = ORIGINAL_FILE), portrait)
            assertEquals(listOf(File(temporary.root, ORIGINAL_FILE) to FOCUS), segmentation.asked)
            assertTrue(masks.written.isEmpty())
        }

    // ── On the device ───────────────────────────────────────────────────────

    @Test
    fun `an original cut out on the device names the files it was cut into`() =
        runTest {
            segmentation = FakeSegmentation(succeeds = true)
            val star = STAR.copy(portrait = PortraitSources(original = ORIGINAL_URL, focus = FOCUS))

            val portrait = maker(FakeMasks()).portraitOf(star, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.OnDevice, mask = MASK, reveal = "star-armstrong.cutout.png"), portrait)
            assertTrue(File(temporary.root, "star-armstrong.cutout.png").isFile)
        }

    @Test
    fun `an original that is not cut out is the placeholder's photo`() =
        runTest {
            val star = STAR.copy(portrait = PortraitSources(original = ORIGINAL_URL, focus = FOCUS))

            val portrait = maker(FakeMasks()).portraitOf(star, ALL_ARRIVED, folder)

            assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = ORIGINAL_FILE), portrait)
        }

    // ── Placeholder ─────────────────────────────────────────────────────────

    @Test
    fun `a star with no pictures is a placeholder with nothing to reveal`() =
        runTest {
            val star = STAR.copy(portrait = PortraitSources())

            assertEquals(StoredPortrait(PortraitMode.Placeholder), maker(everyPicture()).portraitOf(star, PortraitAvailability(), folder))
        }

    @Test
    fun `pictures that did not arrive are never asked for`() =
        runTest {
            val masks = everyPicture()

            val portrait = maker(masks).portraitOf(STAR, PortraitAvailability(), folder)

            assertEquals(StoredPortrait(PortraitMode.Placeholder), portrait)
            assertTrue(masks.written.isEmpty())
            assertTrue(segmentation.asked.isEmpty())
        }

    @Test
    fun `a picture the folder does not hold counts as failed, and the next way is tried`() =
        runTest {
            val masks = everyPicture()
            val withoutSilhouette = PortraitFolder(KEPT - SILHOUETTE_URL) { name -> File(temporary.root, name) }

            val portrait = maker(masks).portraitOf(STAR, ALL_ARRIVED, withoutSilhouette)

            assertEquals(StoredPortrait(PortraitMode.Derived, mask = MASK, reveal = CUTOUT_FILE), portrait)
        }

    // ── Cancelling and releasing ────────────────────────────────────────────

    @Test
    fun `a cancelled preparation makes no portrait`() {
        val masks = everyPicture()
        val cancelled = Job().apply { cancel() }

        assertThrows(CancellationException::class.java) {
            runBlocking(cancelled) { maker(masks).portraitOf(STAR, ALL_ARRIVED, folder) }
        }
        assertTrue(masks.written.isEmpty())
    }

    @Test
    fun `releasing the maker releases cutting out`() {
        maker(FakeMasks()).release()

        assertEquals(1, segmentation.released)
        assertFalse(File(temporary.root, MASK).exists())
    }

    private companion object {
        const val SILHOUETTE_URL = "https://example.com/v1/media/armstrong-silhouette.png"
        const val CUTOUT_URL = "https://example.com/v1/media/armstrong-cutout.png"
        const val ORIGINAL_URL = "https://example.com/v1/media/armstrong.jpg"
        const val SILHOUETTE_FILE = "s1.png"
        const val CUTOUT_FILE = "c1.png"
        const val ORIGINAL_FILE = "o1.jpg"
        const val MASK = "star-armstrong.mask.png"
        val FOCUS = Focus(0.45f, 0.3f)
        val KEPT = mapOf(SILHOUETTE_URL to SILHOUETTE_FILE, CUTOUT_URL to CUTOUT_FILE, ORIGINAL_URL to ORIGINAL_FILE)
        val SAME_SIZE = mapOf(SILHOUETTE_FILE to PictureSize(480, 600), CUTOUT_FILE to PictureSize(480, 600))

        val STAR =
            Question.MysteryStar(
                QuestionCommon("star-armstrong"),
                "Neil Armstrong",
                listOf("I commanded Apollo 11."),
                reveal = null,
                portrait = PortraitSources(SILHOUETTE_URL, CUTOUT_URL, ORIGINAL_URL, focus = FOCUS),
            )

        val ALL_ARRIVED =
            PortraitAvailability(
                silhouette = PictureFacts(480, 600, hasAlpha = true),
                cutout = PictureFacts(480, 600, hasAlpha = true),
                original = PictureFacts(768, 960, hasAlpha = false),
            )
    }
}
