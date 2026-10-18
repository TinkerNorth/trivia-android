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
 * The covers on the pack list. A cover is downloaded once into the cache folder, which the system may
 * empty to free space, since the server can always send it again, and is decoded through BitmapLoader at
 * the size its card shows it, within the same pixel limits and byte-sized cache as the slides' pictures.
 * A cover that is missing, too large, not a PNG, JPEG or WebP image, or on a local network server the
 * app may not reach yet simply does not show; one that failed is not asked for again until the list
 * comes back from the server.
 */
@Singleton
class CoverLoader internal constructor(
    private val folder: () -> File,
    // Saves the file at the URL as the target, within the image size limit; true when the target holds it all.
    private val fetch: (url: String, target: File) -> Boolean,
    private val decode: (file: File, widthPx: Int, heightPx: Int) -> Bitmap?,
    private val peekDecoded: (File) -> Bitmap?,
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
        mayReach = { url -> !needsLocalNetworkPermission(url) || hasLocalNetworkPermission(context) },
        io = io,
    )

    private val downloads = ConcurrentHashMap<String, Mutex>()
    private val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The cover at [url] if it is decoded already, without touching the disk: safe on the main thread. */
    fun peek(url: String): Bitmap? = peekDecoded(fileFor(url))

    /** The cover at [url], downloaded first if it has to be, decoded to cover [widthPx] by [heightPx]; null when there is none. */
    suspend fun load(
        url: String,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? =
        withContext(io) {
            val file = fileFor(url)
            // Two cards can show the same cover; one download at a time keeps them from sharing a partial file.
            val present = downloads.getOrPut(url) { Mutex() }.withLock { file.isFile || download(url, file) }
            if (present) decode(file, widthPx, heightPx) else null
        }

    /**
     * Keeps the covers of [urls], the list on screen now, and deletes every other one; covers that failed
     * are tried again, as the list has just come back from the server.
     */
    suspend fun retain(urls: Collection<String>) {
        withContext(io) {
            failed.clear()
            val kept = urls.mapTo(HashSet(), ::mediaBaseName)
            folder()
                .listFiles()
                .orEmpty()
                .filterNot { it.name.substringBefore('.') in kept }
                .forEach(File::delete)
        }
    }

    private suspend fun download(
        url: String,
        file: File,
    ): Boolean {
        if (url in failed || !mayReach(url)) return false
        folder().mkdirs()
        val kept = runInterruptible { fetch(url, file) } && isUsableImage(file)
        if (!kept) {
            file.delete()
            failed += url
            Log.w(TAG, "a cover did not download as a usable picture")
        }
        return kept
    }

    private fun fileFor(url: String): File = File(folder(), mediaBaseName(url))
}

private fun isUsableImage(file: File): Boolean {
    val image = readHead(file, SNIFF_BYTES)?.let(::sniffImage) ?: return false
    return isWithinPixelLimits(image.widthPx, image.heightPx)
}

private const val COVERS_FOLDER = "covers"

private const val TAG = "CoverLoader"
