// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import com.tinkernorth.trivia.core.media.bitmapCacheBytes
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.media.sampleSizeFor
import com.tinkernorth.trivia.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Every picture a slide draws is decoded here, within what a TV with 1 or 2 GB can afford: the size is
 * read first and a picture over 4096 pixels a side or 16 million pixels is refused before a pixel is
 * decoded, the rest is decoded no larger than needed (by default the screen), and decoded pictures stay
 * in a cache sized in bytes. Only the current slide and the next are decoded ahead.
 */
@Singleton
class BitmapLoader
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val scope: CoroutineScope,
        @param:IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val cache = DecodedCache(bitmapCacheBytes(memoryClassOf(context)))
        private val screenWidthPx: Int
        private val screenHeightPx: Int
        private val lock = Any()
        private var prefetching: Job? = null

        init {
            // Slides are landscape whichever way the device is held, so the long side is the width.
            val metrics = context.resources.displayMetrics
            screenWidthPx = maxOf(metrics.widthPixels, metrics.heightPixels)
            screenHeightPx = minOf(metrics.widthPixels, metrics.heightPixels)
        }

        /**
         * The picture in [file], decoded to cover [widthPx] by [heightPx], or null when it is missing, does
         * not decode or breaks the pixel limits. A decoded copy that is at least that detailed is reused.
         * BLOCKS: call it on the IO dispatcher.
         */
        fun load(
            file: File,
            widthPx: Int = screenWidthPx,
            heightPx: Int = screenHeightPx,
        ): Bitmap? {
            val cached = cache.get(file.path)
            if (cached != null && cached.sampleSize <= sampleSizeFor(cached.sourceWidth, cached.sourceHeight, widthPx, heightPx)) {
                return cached.bitmap
            }
            val decoded = decode(file, widthPx, heightPx) ?: return null
            cache.put(file.path, decoded)
            return decoded.bitmap
        }

        /** The picture in [file] if it is decoded already, without touching the disk: safe on the main thread. */
        fun peek(file: File): Bitmap? = cache.get(file.path)?.bitmap

        /** Decodes [files] ahead, at the screen's size, dropping whatever an earlier prefetch has not reached. */
        fun prefetch(files: List<File>) {
            synchronized(lock) {
                prefetching?.cancel()
                prefetching =
                    scope.launch(io) {
                        for (file in files) {
                            ensureActive()
                            load(file)
                        }
                    }
            }
        }

        private fun decode(
            file: File,
            widthPx: Int,
            heightPx: Int,
        ): Decoded? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val sourceWidth = bounds.outWidth
            val sourceHeight = bounds.outHeight
            if (!isWithinPixelLimits(sourceWidth, sourceHeight)) {
                Log.w(TAG, "picture ${file.name} refused: ${sourceWidth}x$sourceHeight")
                return null
            }
            val sampleSize = sampleSizeFor(sourceWidth, sourceHeight, widthPx, heightPx)
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap =
                try {
                    BitmapFactory.decodeFile(file.path, options)
                } catch (e: OutOfMemoryError) {
                    // Within the limits but still too much for this heap right now: make room and skip it.
                    Log.w(TAG, "picture ${file.name} did not fit in memory", e)
                    cache.evictAll()
                    null
                }
            if (bitmap == null) Log.w(TAG, "picture ${file.name} did not decode")
            return bitmap?.let { Decoded(it, sourceWidth, sourceHeight, sampleSize) }
        }
    }

private class Decoded(
    val bitmap: Bitmap,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sampleSize: Int,
)

private class DecodedCache(
    maxBytes: Int,
) : LruCache<String, Decoded>(maxBytes.coerceAtLeast(1)) {
    override fun sizeOf(
        key: String,
        value: Decoded,
    ): Int = value.bitmap.allocationByteCount
}

private fun memoryClassOf(context: Context): Int = context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 0

private const val TAG = "BitmapLoader"
