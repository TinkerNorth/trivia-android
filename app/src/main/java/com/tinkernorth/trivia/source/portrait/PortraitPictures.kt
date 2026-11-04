// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.net.PARTIAL_FILE_SUFFIX
import com.tinkernorth.trivia.core.portrait.maskSampleSizeFor
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

// Reading the pictures a portrait's own files are made from, and writing those files, for masks and for
// cut-outs made on the device alike: decoded no larger than a mask is kept, written as PNG whole or not
// at all. Every function BLOCKS on the disk.

/** [picture]'s size as its decoder reads it, or null when it is not a picture within the pixel limits. */
internal fun portraitPictureSizeOf(picture: File): PictureSize? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(picture.path, bounds)
    return PictureSize(bounds.outWidth, bounds.outHeight).takeIf { isWithinPixelLimits(it.widthPx, it.heightPx) }
}

/**
 * [picture] decoded in ARGB_8888 at most 1024 pixels a side (maskSampleSizeFor), [mutable] when its
 * pixels are to be overwritten; null when it is not a picture within the pixel limits, does not decode
 * or does not fit in memory. [tag] names the caller in the log.
 */
internal fun decodePortraitPicture(
    picture: File,
    mutable: Boolean,
    tag: String,
): Bitmap? {
    val size = portraitPictureSizeOf(picture) ?: return null
    val options =
        BitmapFactory.Options().apply {
            inSampleSize = maskSampleSizeFor(size.widthPx, size.heightPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = mutable
        }
    return try {
        BitmapFactory.decodeFile(picture.path, options)
    } catch (e: OutOfMemoryError) {
        Log.w(tag, "${picture.name} did not fit in memory", e)
        null
    }
}

/**
 * Writes [bitmap] to [target] as a PNG, by way of a partial file renamed at the end so the file is never
 * read half written. False, with nothing left behind, when it could not. [tag] names the caller in the log.
 */
internal fun writePortraitPng(
    bitmap: Bitmap,
    target: File,
    tag: String,
): Boolean {
    val partial = File(target.path + PARTIAL_FILE_SUFFIX)
    try {
        val written =
            FileOutputStream(partial).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output).also { output.fd.sync() }
            }
        if (written && partial.renameTo(target)) return true
        Log.w(tag, "${target.name} could not be written")
    } catch (e: IOException) {
        Log.w(tag, "${target.name} could not be written", e)
    }
    partial.delete()
    return false
}

// PNG is lossless: the platform ignores the quality, which it still asks for.
private const val PNG_QUALITY = 100
