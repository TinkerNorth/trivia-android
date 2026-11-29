// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.tinkernorth.trivia.core.media.SNIFF_BYTES
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.media.sniffImage
import com.tinkernorth.trivia.core.net.MAX_IMAGE_BYTES
import com.tinkernorth.trivia.core.net.TriviaHttpClient
import com.tinkernorth.trivia.core.session.mediaBaseName
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.source.session.readHead
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.source.system.needsLocalNetworkPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The covers on the pack list. A cover is kept for up to an hour before revalidation in the cache folder, which the system may
 * empty to free space, since the server can always send it again, and is decoded through BitmapLoader at
 * the size its card shows it, within the same pixel limits and byte-sized cache as the slides' pictures.
 * A cover that is missing, too large, not a PNG, JPEG or WebP image, or on a local network server the
 * app may not reach yet leaves the last usable image in place. A failed attempt is retried when the list
 * comes back from the server or after a short delay.
 */
@Singleton
class CoverLoader internal constructor(
    private val folder: () -> File,
    // Saves the file at the URL as the target, within the image size limit; true when the target holds it all.
    private val fetch: (url: String, target: File) -> Boolean,
    private val decode: (file: File, widthPx: Int, heightPx: Int) -> Bitmap?,
    private val peekDecoded: (File) -> Bitmap?,
    // Decodes and promotes the candidate only if it is usable, updating the destination's decoded entry.
    private val replace: (candidate: File, destination: File, widthPx: Int, heightPx: Int) -> Bitmap?,
    private val nowMs: () -> Long,
    // False for a server on the local network until the host lets the app reach it.
    private val mayReach: (url: String) -> Boolean,
    private val io: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        client: TriviaHttpClient,
        bitmaps: BitmapLoader,
        @IoDispatcher io: CoroutineDispatcher,
    ) : this(
        folder = { File(context.cacheDir, COVERS_FOLDER) },
        fetch = { url, target -> client.download(url, target, MAX_IMAGE_BYTES.toLong()).failure == null },
        decode = bitmaps::load,
        peekDecoded = bitmaps::peek,
        replace = bitmaps::replace,
        nowMs = System::currentTimeMillis,
        mayReach = { url -> !needsLocalNetworkPermission(url) || hasLocalNetworkPermission(context) },
        io = io,
    )

    private val locations = ConcurrentHashMap<String, File>()
    private val lastFailure = ConcurrentHashMap<String, Long>()
    private val locks = Array(LOCK_COUNT) { Mutex() }

    /** The last decoded cover, if any. Binding a card only looks in memory, even on the first call. */
    fun peek(url: String): Bitmap? = locations[url]?.let(peekDecoded)

    /** Loads a cover at card size, revalidating expired bytes and falling back to the last good image. */
    suspend fun load(
        url: String,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? =
        withContext(io) {
            val file = locations.getOrPut(url) { File(folder(), mediaBaseName(url)) }
            lockFor(file.name).withLock {
                val now = nowMs()
                val fresh = file.isFile && now - file.lastModified() in 0 until COVER_FRESH_MS
                val failedRecently = lastFailure[url]?.let { now - it in 0 until RETRY_MS } == true
                if (!fresh && !failedRecently && mayReach(url)) {
                    val replacement = refresh(url, file, widthPx, heightPx)
                    if (replacement != null) {
                        file.setLastModified(nowMs())
                        lastFailure.remove(url)
                        return@withLock replacement
                    }
                    lastFailure[url] = nowMs()
                }
                if (file.isFile) decode(file, widthPx, heightPx) else peekDecoded(file)
            }
        }

    /** Keeps the current catalog's covers and allows previously unsuccessful URLs to be retried. */
    suspend fun retain(urls: Collection<String>) {
        withContext(io) {
            val listed = urls.toSet()
            lastFailure.clear()
            locations.keys.removeAll { it !in listed }
            val kept = listed.mapTo(HashSet(), ::mediaBaseName)
            for (file in folder().listFiles().orEmpty()) {
                if (file.name !in kept) {
                    // A listed cover may still be downloading or decoding a temporary candidate.
                    lockFor(file.name.substringBefore('.')).withLock { file.delete() }
                }
            }
        }
    }

    private suspend fun refresh(
        url: String,
        file: File,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        file.parentFile?.mkdirs()
        val candidate = File(file.path + ".new")
        try {
            if (runInterruptible { fetch(url, candidate) } && isUsableImage(candidate)) {
                replace(candidate, file, widthPx, heightPx)?.let { return it }
            }
            Log.w(TAG, "a cover did not download as a usable picture")
            return null
        } finally {
            candidate.delete()
        }
    }

    // A refresh, decode and prune for one cached filename must finish in order. Unrelated covers can load in parallel.
    private fun lockFor(name: String): Mutex = locks[(name.hashCode() and Int.MAX_VALUE) % locks.size]
}

private fun isUsableImage(file: File): Boolean {
    val image = readHead(file, SNIFF_BYTES)?.let(::sniffImage) ?: return false
    return isWithinPixelLimits(image.widthPx, image.heightPx)
}

private const val COVER_FRESH_MS = 60L * 60 * 1000
private const val RETRY_MS = 60_000L
private const val LOCK_COUNT = 32
private const val COVERS_FOLDER = "covers"

private const val TAG = "CoverLoader"
