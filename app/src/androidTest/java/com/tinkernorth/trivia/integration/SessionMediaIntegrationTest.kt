// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.integration

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.session.MediaKind
import com.tinkernorth.trivia.core.session.PictureSlot
import com.tinkernorth.trivia.core.session.SlidePicture
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.source.media.BitmapLoader
import com.tinkernorth.trivia.source.media.canPlayMedia
import com.tinkernorth.trivia.source.music.ExoMusicGateway
import com.tinkernorth.trivia.source.music.bundledTrackUri
import com.tinkernorth.trivia.source.portrait.BitmapMaskGateway
import com.tinkernorth.trivia.source.portrait.PictureSize
import com.tinkernorth.trivia.source.session.PaintGlyphChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * What a session's media rely on in the platform itself, which the JVM tests cannot reach: Media3
 * opening the bundled track from its raw resource, BitmapFactory measuring and sampling pictures for
 * the loader and for portrait masks, and the device's fonts answering for glyphs.
 */
@RunWith(AndroidJUnit4::class)
class SessionMediaIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val folder = File(context.cacheDir, "session-media").apply { mkdirs() }
    private val loader = BitmapLoader(context, CoroutineScope(SupervisorJob() + Dispatchers.Default), Dispatchers.IO)

    @Test
    fun media_probes_check_platform_decoding_as_well_as_the_file_header() {
        val png = pngOf("probe.png", 321, 127, Color.BLUE)
        val font = File(folder, "probe.ttf")
        val audio = File(folder, "probe.ogg")
        context.resources.openRawResource(R.font.inter_regular).use { font.writeBytes(it.readBytes()) }
        context.resources.openRawResource(R.raw.sneaky_snitch_loop).use { audio.writeBytes(it.readBytes()) }
        assertTrue(canPlayMedia(png, MediaKind.Image))
        assertTrue(canPlayMedia(font, MediaKind.Font))
        assertTrue(canPlayMedia(audio, MediaKind.Audio))

        png.writeBytes(png.readBytes().copyOf(26))
        font.writeBytes(font.readBytes().copyOf(12))
        audio.writeBytes(audio.readBytes().copyOf(4))
        assertFalse(canPlayMedia(png, MediaKind.Image))
        assertFalse(canPlayMedia(font, MediaKind.Font))
        assertFalse(canPlayMedia(audio, MediaKind.Audio))
    }

    @Test
    fun the_bundled_track_opens_from_its_raw_resource_and_is_the_whole_loop() {
        val settled = CountDownLatch(1)
        var error: PlaybackException? = null
        var durationMs = 0L
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(context).build()
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            durationMs = player.duration
                            settled.countDown()
                        }
                    }

                    override fun onPlayerError(playbackError: PlaybackException) {
                        error = playbackError
                        settled.countDown()
                    }
                },
            )
            player.setMediaItem(MediaItem.fromUri(bundledTrackUri(context)))
            player.prepare()
        }

        val ready = settled.await(WAIT_SECONDS, TimeUnit.SECONDS)
        instrumentation.runOnMainSync { player.release() }

        assertNull(error)
        assertTrue(ready)
        assertEquals("android.resource://${context.packageName}/raw/sneaky_snitch_loop", bundledTrackUri(context).toString())
        assertTrue("$durationMs ms", durationMs in LOOP_MS)
    }

    @Test
    fun the_music_gateway_makes_plays_and_releases_its_player() {
        val gateway = ExoMusicGateway()
        instrumentation.runOnMainSync {
            gateway.attach(context)
            gateway.play()
        }
        instrumentation.waitForIdleSync()
        gateway.restart()
        gateway.pause()
        instrumentation.waitForIdleSync()

        instrumentation.runOnMainSync { gateway.detach() }
        instrumentation.runOnMainSync { gateway.detach() }
    }

    @Test
    fun a_picture_is_decoded_no_larger_than_asked() {
        val file = pngOf("wide.png", 2000, 1000)

        val bitmap = loader.load(file, 500, 250)

        assertEquals(500, bitmap?.width)
        assertEquals(250, bitmap?.height)
    }

    @Test
    fun a_decoded_picture_is_reused_when_it_is_detailed_enough() {
        val file = pngOf("small.png", 800, 400)

        val first = loader.load(file)

        assertSame(first, loader.load(file, 200, 100))
        assertSame(first, loader.peek(file))
    }

    @Test
    fun an_eight_picture_emoji_row_prefetches_and_binds_only_thumbnails() {
        val template = pngOf("row-source.png", 1920, 1920, Color.CYAN)
        val files = List(8) { index -> template.copyTo(File(folder, "emoji-$index.png"), overwrite = true) }
        val slot = PictureSlot.Emoji(SlideKind.Question, files.size)
        val requests = files.map { loader.request(it, slot) }
        val screen = loader.request(template, PictureSlot.Background)
        assertTrue(requests.all { it.widthPx < screen.widthPx / files.size && it.heightPx == it.widthPx })
        loader.prefetch(folder, files.map { SlidePicture(it.name, slot) })
        val row = requests.map { checkNotNull(loader.load(it)) }
        requests.zip(row).forEach { (request, bitmap) ->
            assertSame(bitmap, loader.peek(request))
            assertTrue("decoded ${bitmap.width}px for ${request.widthPx}px", bitmap.width < 2 * request.widthPx)
        }
        val full = checkNotNull(loader.load(loader.request(files.first(), PictureSlot.Background)))
        assertTrue(full.width > row.first().width)
    }

    // Both pictures are whole and tiny, so only the limit can refuse the wider one.
    @Test
    fun a_picture_one_pixel_wider_than_the_limit_is_refused_while_one_at_the_limit_decodes() {
        val atLimit = pngOf("at-limit.png", 4096, 1)
        val overLimit = pngOf("over-limit.png", 4097, 1)

        assertEquals(4096, loader.load(atLimit, 4096, 1)?.width)
        assertNull(loader.load(overLimit, 4097, 1))
        assertNull(loader.peek(overLimit))
    }

    @Test
    fun a_cutout_becomes_a_mask_of_its_transparency_in_black() {
        val masks = BitmapMaskGateway()
        val cutout = cutoutOf("cutout.png", 200, 100, Bitmap.CompressFormat.PNG)
        val mask = File(folder, "star.mask.png")

        assertEquals(PictureSize(200, 100), masks.sizeOf(cutout))
        assertTrue(masks.writeMask(cutout, mask))

        val pixels = BitmapFactory.decodeFile(mask.path)
        assertEquals(200, pixels.width)
        assertEquals(100, pixels.height)
        assertEquals(Color.BLACK, pixels.getPixel(SOLID_X, 50))
        assertEquals(0, Color.alpha(pixels.getPixel(CLEAR_X, 50)))
        assertFalse(File(folder, "star.mask.png.tmp").exists())
    }

    @Test
    fun a_webp_cutout_makes_a_mask_too() {
        // Lossless WebP keeps the transparency exactly; the encoder only exists from API 30.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val masks = BitmapMaskGateway()
        val cutout = cutoutOf("cutout.webp", 200, 100, Bitmap.CompressFormat.WEBP_LOSSLESS)
        val mask = File(folder, "webp.mask.png")

        assertTrue(masks.writeMask(cutout, mask))
        assertEquals(Color.BLACK, BitmapFactory.decodeFile(mask.path).getPixel(SOLID_X, 50))
    }

    @Test
    fun a_big_cutout_makes_a_mask_no_larger_than_1024_pixels_a_side() {
        val masks = BitmapMaskGateway()
        val cutout = cutoutOf("big.png", 3000, 1500, Bitmap.CompressFormat.PNG)
        val mask = File(folder, "big.mask.png")

        assertTrue(masks.writeMask(cutout, mask))

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(mask.path, bounds)
        assertEquals(750, bounds.outWidth)
        assertEquals(375, bounds.outHeight)
    }

    @Test
    fun a_picture_whose_transparency_outlines_no_shape_makes_no_mask() {
        val masks = BitmapMaskGateway()
        val opaque = pngOf("opaque.png", 100, 100, Color.RED)
        val empty = pngOf("empty.png", 100, 100, Color.TRANSPARENT)
        val notAPicture = File(folder, "not-a-picture.png").apply { writeText("{}") }
        val mask = File(folder, "none.mask.png")

        assertFalse(masks.writeMask(opaque, mask))
        assertFalse(masks.writeMask(empty, mask))
        assertFalse(masks.writeMask(notAPicture, mask))
        assertNull(masks.sizeOf(notAPicture))
        assertFalse(mask.exists())
    }

    @Test
    fun the_device_fonts_draw_letters_and_common_emoji_but_not_unassigned_characters() {
        val glyphs = PaintGlyphChecker()

        assertTrue(glyphs.canDraw("Nemo🐠"))
        assertFalse(glyphs.canDraw("͸"))
    }

    @Test
    fun replacing_a_cached_cover_updates_its_file_and_bitmap_only_after_the_candidate_decodes() {
        val cover = pngOf("current-cover.png", 32, 32, Color.RED)
        val original = checkNotNull(loader.load(cover, 32, 32))
        val broken = File(folder, "broken-cover.png").apply { writeText("invalid") }

        assertNull(loader.replace(broken, cover, 32, 32))
        assertSame(original, loader.peek(cover))
        assertEquals(Color.RED, BitmapFactory.decodeFile(cover.path).getPixel(0, 0))

        val changed = pngOf("new-cover.png", 32, 32, Color.BLUE)
        val current = checkNotNull(loader.replace(changed, cover, 32, 32))
        assertSame(current, loader.load(cover, 32, 32))
        assertEquals(Color.BLUE, current.getPixel(0, 0))
        assertEquals(Color.BLUE, BitmapFactory.decodeFile(cover.path).getPixel(0, 0))
    }

    private fun pngOf(
        name: String,
        width: Int,
        height: Int,
        fill: Int = Color.TRANSPARENT,
    ): File {
        val file = File(folder, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(fill)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    // A person in orange on the left half of a clear picture, as a cutout would have them.
    private fun cutoutOf(
        name: String,
        width: Int,
        height: Int,
        format: Bitmap.CompressFormat,
    ): File {
        val file = File(folder, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = Color.rgb(0xD0, 0x87, 0x70) })
        file.outputStream().use { bitmap.compress(format, 100, it) }
        bitmap.recycle()
        return file
    }

    private companion object {
        const val WAIT_SECONDS = 10L

        // A pixel inside the cutout's person, and one in its clear half.
        const val SOLID_X = 20
        const val CLEAR_X = 180

        // The bundled loop runs 129 seconds.
        val LOOP_MS = 128_000L..130_000L
    }
}
