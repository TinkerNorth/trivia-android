// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.integration

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.source.portrait.LiteRtSegmentationGateway
import com.tinkernorth.trivia.source.portrait.MODEL_ASSET
import com.tinkernorth.trivia.source.portrait.PortraitFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.Executors

/**
 * On-device segmentation as the platform runs it, which the JVM tests cannot reach: LiteRT's native
 * runtime loading on this device's processor, the model mapped straight from the APK, and a real photo,
 * the space sample's Sally Ride (public domain, in the test APK's assets), cut out around her face and
 * through the quality gate.
 */
@RunWith(AndroidJUnit4::class)
class OnDeviceSegmentationIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val folder = File(context.cacheDir, "segmentation").apply { mkdirs() }
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val gateway = LiteRtSegmentationGateway(context, thread, Dispatchers.IO)

    @After
    fun release() {
        gateway.release()
        thread.close()
    }

    @Test
    fun the_model_is_stored_uncompressed_so_it_maps_straight_from_the_apk() {
        context.assets.openFd(MODEL_ASSET).use { descriptor -> assertEquals(MODEL_BYTES, descriptor.declaredLength) }
    }

    @Test
    fun the_sample_photo_is_cut_out_square_around_the_face_with_a_black_mask_of_its_shape() {
        val target = targetFor("star-ride")

        assertTrue(runBlocking { gateway.cutOut(samplePhoto(), RIDE_FOCUS, target) })

        val cutout = BitmapFactory.decodeFile(target.cutout.path)
        val mask = BitmapFactory.decodeFile(target.mask.path)
        // The photo is 768 by 960, so the square around the face is 768 a side.
        assertEquals(SIDE, cutout.width)
        assertEquals(SIDE, cutout.height)
        assertEquals(SIDE, mask.width)
        assertEquals(SIDE, mask.height)
        // Her face, in the middle of the square, is solid; the flag on the left, the wall on the right and
        // the padding above the photo are clear.
        assertEquals(OPAQUE, Color.alpha(cutout.getPixel(SIDE / 2, SIDE / 2)))
        assertEquals(0, Color.alpha(cutout.getPixel(40, 300)))
        assertEquals(0, Color.alpha(cutout.getPixel(720, 300)))
        assertEquals(0, Color.alpha(cutout.getPixel(SIDE / 2, 20)))
        // The mask is the cut-out's own shape, in black.
        assertEquals(Color.BLACK, mask.getPixel(SIDE / 2, SIDE / 2))
        assertArrayEquals(alphasOf(cutout), alphasOf(mask))
        val solid = alphasOf(cutout).count { it >= HALF_OPAQUE }.toDouble() / (SIDE * SIDE)
        assertTrue("$solid of the square is solid", solid in 0.2..0.8)
    }

    @Test
    fun a_picture_with_no_one_in_it_misses_the_quality_gate_and_leaves_no_files() {
        val target = targetFor("wall")
        val wall = File(folder, "wall.png")
        val grey = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(0x80, 0x80, 0x80)) }
        wall.outputStream().use { grey.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertFalse(runBlocking { gateway.cutOut(wall, Focus(0.5f, 0.4f), target) })

        assertFalse(target.cutout.exists())
        assertFalse(target.mask.exists())
    }

    @Test
    fun a_file_that_is_not_a_picture_is_refused() {
        val notAPicture = File(folder, "not-a-picture.jpg").apply { writeText("{}") }

        assertFalse(runBlocking { gateway.cutOut(notAPicture, Focus(0.5f, 0.4f), targetFor("broken")) })
    }

    @Test
    fun the_model_loads_again_for_the_next_preparation() {
        assertTrue(runBlocking { gateway.cutOut(samplePhoto(), RIDE_FOCUS, targetFor("first")) })
        gateway.release()

        assertTrue(runBlocking { gateway.cutOut(samplePhoto(), RIDE_FOCUS, targetFor("second")) })
    }

    private fun targetFor(id: String): PortraitFiles {
        val target = PortraitFiles(File(folder, "$id.mask.png"), File(folder, "$id.cutout.png"))
        target.mask.delete()
        target.cutout.delete()
        return target
    }

    private fun samplePhoto(): File {
        val file = File(folder, SAMPLE_PHOTO)
        val testAssets = instrumentation.context.assets
        testAssets.open(SAMPLE_PHOTO).use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private fun alphasOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return IntArray(pixels.size) { Color.alpha(pixels[it]) }
    }

    private companion object {
        const val SAMPLE_PHOTO = "sally-ride-original.jpg"

        // Where the space sample puts her face.
        val RIDE_FOCUS = Focus(0.51f, 0.35f)

        const val SIDE = 768
        const val OPAQUE = 255
        const val HALF_OPAQUE = 0x80
        const val MODEL_BYTES = 249_537L
    }
}
