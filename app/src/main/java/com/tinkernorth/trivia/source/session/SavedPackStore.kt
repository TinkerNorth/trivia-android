// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import android.util.Log
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import com.tinkernorth.trivia.core.net.MAX_DOCUMENT_BYTES
import com.tinkernorth.trivia.core.net.PARTIAL_FILE_SUFFIX
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.session.decodeSessionAssets
import com.tinkernorth.trivia.core.session.mediaFileName
import com.tinkernorth.trivia.core.session.sha256Hex
import com.tinkernorth.trivia.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
enum class SavedPackQuality { Questions, Prepared }

@Serializable
internal data class SavedPack(
    val key: String,
    val catalogUrl: String,
    val id: String,
    val url: String,
    val language: String?,
    val questionCount: Int,
    val hash: String,
    val finalUrl: String,
    val updated: String?,
    val etag: String?,
    val checkedAt: Long,
    val title: String,
    val quality: SavedPackQuality,
    val files: Map<String, Long> = emptyMap(),
)

/** Each saved generation is immutable. Publishing its directory in one rename keeps an older playable copy on failure. */
@Singleton
class SavedPackStore internal constructor(
    directory: () -> File,
    private val json: Json,
    private val holdFile: (File, File) -> Unit,
    private val maxBytes: Long = 256L * BYTES_PER_MB,
    private val maxPacks: Int = 6,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        json: Json,
        scope: CoroutineScope,
        @IoDispatcher io: CoroutineDispatcher,
        files: SessionFilesGateway,
    ) : this({ File(context.noBackupFilesDir, "saved_packs") }, json, { source, target -> linkOrCopy(source, target, files) }) {
        scope.launch(io) { synchronized(this@SavedPackStore) { load() } }
    }

    private val root by lazy(directory)
    private val copies = mutableMapOf<String, Pair<File, SavedPack>>()
    private val choices = MutableStateFlow<Map<String, SavedPackQuality>>(emptyMap())
    val available: StateFlow<Map<String, SavedPackQuality>> = choices.asStateFlow()
    private val entries = MutableStateFlow<Map<String, List<PackEntry>>>(emptyMap())
    val savedEntries: StateFlow<Map<String, List<PackEntry>>> = entries.asStateFlow()
    private var loaded = false

    /** All filesystem methods block. Only the immutable availability map is read by the picker. */
    @Synchronized
    internal fun find(key: String): SavedPack? {
        load()
        return copies[key]?.second
    }

    @Synchronized
    internal fun save(
        info: SavedPack,
        source: File,
    ) {
        load()
        val prior = copies[info.key]?.second
        if (info.quality == SavedPackQuality.Questions && prior?.quality == SavedPackQuality.Prepared) return
        if (!root.isDirectory && !root.mkdirs()) return
        val generation = UUID.randomUUID().toString()
        val stage = File(root, ".pending-$generation")
        val published = File(root, generation)
        try {
            if (!stage.mkdir()) return
            val items = source.listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(PARTIAL_FILE_SUFFIX) }
            val sizes = items.associate { it.name to it.length() }
            if (sizes.values.sum() > maxBytes || PACK_FILE !in sizes || ASSETS_FILE !in sizes) return
            if (prior?.hash == info.hash && info.quality == SavedPackQuality.Questions && sizes.size <= prior.files.size) return
            items.forEach { holdFile(it, File(stage, it.name)) }
            val complete = info.copy(files = sizes)
            File(stage, INDEX).writeText(json.encodeToString(SavedPack.serializer(), complete))
            if (!stage.renameTo(published)) throw IOException("could not publish saved pack")
            copies.put(info.key, published to complete)?.first?.deleteRecursively()
            evict()
            publish()
        } catch (e: IOException) {
            Log.w(TAG, "Pack could not be saved for another show", e)
        } finally {
            stage.deleteRecursively()
        }
    }

    @Synchronized
    internal fun restore(
        info: SavedPack,
        destination: File,
    ): Boolean {
        load()
        val (source, current) = copies[info.key] ?: return false
        if (current != info) return false
        if (!hasFiles(source, info)) {
            forget(info)
            return false
        }
        return try {
            info.files.keys.forEach { name -> holdFile(File(source, name), File(destination, name)) }
            source.setLastModified(System.currentTimeMillis())
            true
        } catch (e: IOException) {
            Log.w(TAG, "Saved pack could not be opened", e)
            false
        }
    }

    /** Reuse media only while revalidating the identical document from the same server and final URL. */
    @Synchronized
    internal fun restoreMedia(
        info: SavedPack,
        urls: Set<String>,
        destination: File,
    ): Map<String, String> {
        val (folder, current) = copies[info.key] ?: return emptyMap()
        if (current != info) return emptyMap()
        return try {
            val assets = decodeSessionAssets(File(folder, ASSETS_FILE).readBytes(), json) ?: return emptyMap()
            val linked = mutableMapOf<String, String>()
            for ((url, name) in assets.files) {
                if (url !in urls || name !in info.files || name != mediaFileName(url, File(name).extension)) continue
                val source = File(folder, name)
                if (!source.isFile || source.length() != info.files[name]) continue
                holdFile(source, File(destination, name))
                linked[url] = name
            }
            linked
        } catch (e: IOException) {
            Log.w(TAG, "Cached media could not be reused", e)
            emptyMap()
        }
    }

    @Synchronized
    internal fun forget(info: SavedPack) {
        if (copies[info.key]?.second != info) return
        copies.remove(info.key)?.first?.deleteRecursively()
        publish()
    }

    private fun load() {
        if (loaded) return
        val dirs = root.listFiles().orEmpty().sortedByDescending(File::lastModified)
        for (folder in dirs) {
            val info = readIndex(folder)
            if (info == null || info.key in copies) {
                folder.deleteRecursively()
            } else {
                copies[info.key] = folder to info
            }
        }
        evict()
        loaded = true
        publish()
    }

    private fun readIndex(folder: File): SavedPack? {
        if (!folder.isDirectory || folder.name.startsWith('.')) return null
        val index = File(folder, INDEX)
        if (!index.isFile || index.length() > MAX_DOCUMENT_BYTES) return null
        val info =
            try {
                json.decodeFromString(SavedPack.serializer(), index.readText())
            } catch (e: IOException) {
                Log.w(TAG, "Saved pack index unreadable", e)
                null
            } catch (_: SerializationException) {
                null
            }
        return info?.takeIf { hasFiles(folder, it) }
    }

    private fun hasFiles(
        folder: File,
        info: SavedPack,
    ): Boolean =
        PACK_FILE in info.files &&
            ASSETS_FILE in info.files &&
            info.files.all { (name, size) ->
                SAFE_FILE.matches(name) && File(folder, name).let { it.isFile && it.length() == size }
            }

    private fun evict() {
        var bytes = copies.values.sumOf { (_, info) -> info.files.values.sum() }
        for ((key, copy) in copies.entries.sortedBy { it.value.first.lastModified() }) {
            if (copies.size <= maxPacks && bytes <= maxBytes) break
            copy.first.deleteRecursively()
            bytes -=
                copy.second.files.values
                    .sum()
            copies.remove(key)
        }
    }

    private fun publish() {
        choices.value = copies.mapValues { it.value.second.quality }
        entries.value =
            copies.values.map { it.second }.groupBy(SavedPack::catalogUrl).mapValues { (_, saved) ->
                saved.map {
                    PackEntry(
                        id = it.id,
                        title = it.title,
                        url = it.url,
                        language = it.language,
                        questionCount = it.questionCount,
                    )
                }
            }
    }

    companion object {
        fun key(
            catalogUrl: String,
            entry: PackEntry,
        ): String = sha256Hex("$catalogUrl\u0000${entry.id}\u0000${entry.url}".toByteArray())

        private const val TAG = "SavedPackStore"
        private const val INDEX = "index.json"
        private val SAFE_FILE = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}")
    }
}

// Session media is immutable; even assets.json is replaced by rename. Links avoid doubling the storage cost on a TV.
private fun linkOrCopy(
    source: File,
    target: File,
    files: SessionFilesGateway,
) {
    try {
        Os.link(source.path, target.path)
    } catch (_: ErrnoException) {
        if (!files.hasRoomFor(source.length())) throw IOException("insufficient storage for a copy")
        source.copyTo(target)
    }
}
