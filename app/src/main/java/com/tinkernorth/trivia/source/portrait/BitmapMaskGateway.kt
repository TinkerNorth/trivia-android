// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import android.graphics.Bitmap
import android.util.Log
import com.tinkernorth.trivia.core.portrait.keepOnlyAlpha
import com.tinkernorth.trivia.core.portrait.outlinesAShape
import com.tinkernorth.trivia.core.portrait.solidPixelsIn
import java.io.File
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
        override fun sizeOf(picture: File): PictureSize? = portraitPictureSizeOf(picture)

        override fun hasShape(picture: File): Boolean {
            val bitmap = decodePortraitPicture(picture, mutable = false, tag = TAG) ?: return false
            return try {
                bitmap.hasAlpha() && inspectAlpha(bitmap, makeMask = false)
            } finally {
                bitmap.recycle()
            }
        }

        override fun writeMask(
            picture: File,
            mask: File,
        ): Boolean {
            // Its pixels are overwritten with the mask's.
            val bitmap = decodePortraitPicture(picture, mutable = true, tag = TAG) ?: return false
            try {
                if (!bitmap.hasAlpha()) {
                    Log.w(TAG, "${picture.name} has no transparency to make a mask from")
                    return false
                }
                if (!inspectAlpha(bitmap, makeMask = true)) {
                    Log.w(TAG, "${picture.name}'s transparency outlines no shape")
                    return false
                }
                return writePortraitPng(bitmap, mask, TAG)
            } finally {
                bitmap.recycle()
            }
        }

        // Keeps each pixel's alpha and drops its colour, a row at a time; true when the alpha outlines a shape.
        private fun inspectAlpha(
            bitmap: Bitmap,
            makeMask: Boolean,
        ): Boolean {
            val width = bitmap.width
            val row = IntArray(width)
            var solid = 0L
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1)
                solid += solidPixelsIn(row)
                if (makeMask) {
                    keepOnlyAlpha(row)
                    bitmap.setPixels(row, 0, width, 0, y, width, 1)
                }
            }
            return outlinesAShape(solid, width.toLong() * bitmap.height)
        }
    }

private const val TAG = "BitmapMaskGateway"
