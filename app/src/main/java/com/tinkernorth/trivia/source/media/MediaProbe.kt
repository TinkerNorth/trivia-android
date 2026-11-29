// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.session.MediaKind
import java.io.File
import java.io.IOException

/** Tests a downloaded file with the same device that will play it, without allocating a full-size picture. */
@Suppress("TooGenericExceptionCaught")
internal fun canPlayMedia(
    file: File,
    kind: MediaKind,
): Boolean =
    try {
        when (kind) {
            MediaKind.Image -> canDecodePicture(file)
            MediaKind.Audio -> hasPlayableAudio(file)
            // Some platform versions return the system default when a downloaded font cannot be loaded.
            MediaKind.Font -> Typeface.createFromFile(file) !== Typeface.DEFAULT
        }
    } catch (_: IOException) {
        false
    } catch (_: RuntimeException) {
        // Typeface.createFromFile throws an unqualified RuntimeException for unreadable fonts.
        false
    } catch (_: OutOfMemoryError) {
        false
    }

private fun canDecodePicture(file: File): Boolean {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (!isWithinPixelLimits(options.outWidth, options.outHeight)) return false
    options.inJustDecodeBounds = false
    val longest = maxOf(options.outWidth, options.outHeight)
    while (longest / options.inSampleSize.coerceAtLeast(1) > PROBE_SIDE) {
        options.inSampleSize = 2 * options.inSampleSize.coerceAtLeast(1)
    }
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return false
    bitmap.recycle()
    return true
}

private fun hasPlayableAudio(file: File): Boolean {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.path)
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        (0 until extractor.trackCount).any { index ->
            val format = extractor.getTrackFormat(index)
            format.getString(MediaFormat.KEY_MIME) in PLAYABLE_AUDIO && codecs.findDecoderForFormat(format) != null
        }
    } finally {
        extractor.release()
    }
}

private const val PROBE_SIDE = 64
private val PLAYABLE_AUDIO = setOf("audio/vorbis", "audio/opus", "audio/mpeg", "audio/mp4a-latm")
