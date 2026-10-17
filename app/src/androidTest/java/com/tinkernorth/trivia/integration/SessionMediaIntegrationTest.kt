// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.integration

import android.graphics.Bitmap
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.source.media.BitmapLoader
import com.tinkernorth.trivia.source.music.ExoMusicGateway
import com.tinkernorth.trivia.source.music.bundledTrackUri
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
 * the loader, and the device's fonts answering for glyphs.
 */
@RunWith(AndroidJUnit4::class)
class SessionMediaIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val folder = File(context.cacheDir, "session-media").apply { mkdirs() }
    private val loader = BitmapLoader(context, CoroutineScope(SupervisorJob() + Dispatchers.Default), Dispatchers.IO)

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
    fun the_device_fonts_draw_letters_and_common_emoji_but_not_unassigned_characters() {
        val glyphs = PaintGlyphChecker()

        assertTrue(glyphs.canDraw("Nemo🐠"))
        assertFalse(glyphs.canDraw("͸"))
    }

    private fun pngOf(
        name: String,
        width: Int,
        height: Int,
    ): File {
        val file = File(folder, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private companion object {
        const val WAIT_SECONDS = 10L

        // The bundled loop runs 129 seconds.
        val LOOP_MS = 128_000L..130_000L
    }
}
