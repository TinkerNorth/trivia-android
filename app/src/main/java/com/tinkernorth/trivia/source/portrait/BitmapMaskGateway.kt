// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.net.PARTIAL_FILE_SUFFIX
import com.tinkernorth.trivia.core.portrait.keepOnlyAlpha
import com.tinkernorth.trivia.core.portrait.maskSampleSizeFor
import com.tinkernorth.trivia.core.portrait.outlinesAShape
import com.tinkernorth.trivia.core.portrait.solidPixelsIn
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Makes masks with the platform's decoder: the picture is decoded no larger than the mask needs, then
 * turned into the mask row by row in its own pixels, so making one costs a single bitmap of at most
 * 1024 pixels a side.
 */
@Singleton
class BitmapMaskGateway
    @Inject
    constructor() : MaskGateway {
        override fun sizeOf(picture: File): PictureSize? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(picture.path, bounds)
            return PictureSize(bounds.outWidth, bounds.outHeight).takeIf { isWithinPixelLimits(it.widthPx, it.heightPx) }
        }

        override fun writeMask(
            picture: File,
            mask: File,
        ): Boolean {
            val size = sizeOf(picture) ?: return false
            val bitmap = decodeForMask(picture, size) ?: return false
            try {
                if (!bitmap.hasAlpha()) {
                    Log.w(TAG, "${picture.name} has no transparency to make a mask from")
                    return false
                }
                if (!turnIntoMask(bitmap)) {
                    Log.w(TAG, "${picture.name}'s transparency outlines no shape")
                    return false
                }
                return writePng(bitmap, mask)
            } finally {
                bitmap.recycle()
            }
        }

        private fun decodeForMask(
            picture: File,
            size: PictureSize,
        ): Bitmap? {
            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = maskSampleSizeFor(size.widthPx, size.heightPx)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    // Its pixels are overwritten with the mask's.
                    inMutable = true
                }
            return try {
                BitmapFactory.decodeFile(picture.path, options)
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "${picture.name} did not fit in memory", e)
                null
            }
        }

        // Keeps each pixel's alpha and drops its colour, a row at a time; true when the alpha outlines a shape.
        private fun turnIntoMask(bitmap: Bitmap): Boolean {
            val width = bitmap.width
            val row = IntArray(width)
            var solid = 0L
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1)
                solid += solidPixelsIn(row)
                keepOnlyAlpha(row)
                bitmap.setPixels(row, 0, width, 0, y, width, 1)
            }
            return outlinesAShape(solid, width.toLong() * bitmap.height)
        }

        // Written to a partial file and renamed, so a mask is never read half written.
        private fun writePng(
            bitmap: Bitmap,
            mask: File,
        ): Boolean {
            val partial = File(mask.path + PARTIAL_FILE_SUFFIX)
            try {
                val written =
                    FileOutputStream(partial).use { output ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output).also { output.fd.sync() }
                    }
                if (written && partial.renameTo(mask)) return true
                Log.w(TAG, "mask ${mask.name} could not be written")
            } catch (e: IOException) {
                Log.w(TAG, "mask ${mask.name} could not be written", e)
            }
            partial.delete()
            return false
        }
    }

private const val TAG = "BitmapMaskGateway"

// PNG is lossless: the platform ignores the quality, which it still asks for.
private const val PNG_QUALITY = 100
