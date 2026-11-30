// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.content.Context
import android.util.Log
import com.tinkernorth.trivia.core.net.FREE_SPACE_MARGIN_BYTES
import com.tinkernorth.trivia.core.net.PARTIAL_FILE_SUFFIX
import com.tinkernorth.trivia.core.session.mediaBaseName
import com.tinkernorth.trivia.core.session.mediaFileName
import com.tinkernorth.trivia.core.slideshow.isValidSessionId
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The files of every trivia session, each session in its own folder under the root (in the app, the
 * no-backup files folder's `sessions`): `pack.json` exactly as downloaded, `assets.json`, and the media,
 * each named by the SHA-256 of its URL and the extension its first bytes show. A file is written whole
 * or not at all: the bytes go to a partial file, are synced to the disk, and the partial file is renamed
 * over the old one. A folder being prepared is kept from the sweep until [release], so the sweep never
 * takes a download in progress. Plain java.io, so the JVM tests run it on a temporary folder. Every
 * method BLOCKS: call it on the IO dispatcher.
 */
@Singleton
class SessionFilesGateway internal constructor(
    root: () -> File,
    // The space left where a folder lives; File::getUsableSpace in the app.
    private val usableSpace: (File) -> Long,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this({ File(context.noBackupFilesDir, SESSIONS_FOLDER) }, File::getUsableSpace)

    // Resolved on first use: asking the platform for the no-backup folder touches the disk.
    private val root: File by lazy(root)
    private val lock = Any()
    private val inUse = mutableSetOf<String>()

    /** Session [sessionId]'s folder. Only a valid session id names one, so no id can reach outside the root. */
    fun folderOf(sessionId: String): File {
        require(isValidSessionId(sessionId)) { "not a session id" }
        return File(root, sessionId)
    }

    /** Makes session [sessionId]'s folder and keeps the sweep away from it until [release]. */
    fun create(sessionId: String): File {
        val folder = folderOf(sessionId)
        synchronized(lock) {
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("could not make the session folder")
            inUse += sessionId
        }
        return folder
    }

    /** Lets the sweep judge session [sessionId]'s folder like any other again: kept if active, else deleted. */
    fun release(sessionId: String) {
        synchronized(lock) { inUse -= sessionId }
    }

    fun exists(sessionId: String): Boolean = folderOf(sessionId).isDirectory

    /** Writes [bytes] as the file [name] of session [sessionId], whole or not at all; the folder must exist. */
    fun write(
        sessionId: String,
        name: String,
        bytes: ByteArray,
    ) {
        val target = fileOf(sessionId, name)
        val partial = File(target.path + PARTIAL_FILE_SUFFIX)
        try {
            FileOutputStream(partial).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!partial.renameTo(target)) throw IOException("could not rename ${partial.name}")
        } catch (e: IOException) {
            partial.delete()
            throw e
        }
    }

    /** The file [name] of session [sessionId], or null when there is none or it cannot be read. */
    fun read(
        sessionId: String,
        name: String,
    ): ByteArray? {
        val file = fileOf(sessionId, name)
        if (!file.isFile) return null
        return try {
            file.readBytes()
        } catch (e: IOException) {
            Log.w(TAG, "session file $name unreadable", e)
            null
        }
    }

    /** The file [name] in session [sessionId]'s folder. Names are plain file names, never paths. */
    fun fileOf(
        sessionId: String,
        name: String,
    ): File {
        require(FILE_NAME.matches(name)) { "not a session file name" }
        return File(folderOf(sessionId), name)
    }

    /** Where the media at [url] downloads to, before its first bytes say what it is. */
    fun downloadTarget(
        sessionId: String,
        url: String,
    ): File = File(folderOf(sessionId), mediaBaseName(url))

    /**
     * Gives the download of [url] its final name, with the [extension] its first bytes showed, and
     * returns that name.
     */
    fun keepDownload(
        sessionId: String,
        url: String,
        extension: String,
    ): String {
        val name = mediaFileName(url, extension)
        if (!downloadTarget(sessionId, url).renameTo(fileOf(sessionId, name))) throw IOException("could not name a download")
        return name
    }

    /** Deletes the download of [url], which turned out to be no use. */
    fun discardDownload(
        sessionId: String,
        url: String,
    ) {
        downloadTarget(sessionId, url).delete()
    }

    /** Deletes session [sessionId]'s folder and everything in it. */
    fun delete(sessionId: String) {
        val folder = folderOf(sessionId)
        synchronized(lock) {
            if (root.isRealDirectory()) folder.deleteTree()
            inUse -= sessionId
        }
    }

    /**
     * Deletes what no session needs: every folder but the active session's and those being prepared, the
     * partial files in the active folder (a write or a download a crash cut short), and anything else in
     * the root. [keptIds] is asked once the sweep holds the folders, so a session that takes over while
     * the sweep waits is never taken for a leftover.
     */
    fun sweep(keptIds: () -> Set<String>) {
        synchronized(lock) {
            if (!root.isRealDirectory()) return
            val active = keptIds()
            root.listFiles().orEmpty().forEach { entry ->
                when {
                    entry.isRealDirectory() && entry.name in inUse -> Unit
                    entry.isRealDirectory() && entry.name in active -> deletePartialFiles(entry)
                    else -> entry.deleteTree()
                }
            }
        }
    }

    /** The space left for sessions, measured where the root is, or would be once made. */
    fun usableBytes(): Long {
        val existing = generateSequence(root) { it.parentFile }.firstOrNull(File::exists) ?: return 0
        return usableSpace(existing)
    }

    /** Whether a preparation that may write [estimateBytes] fits with 50 MB to spare. */
    fun hasRoomFor(estimateBytes: Long): Boolean = usableBytes() > estimateBytes + FREE_SPACE_MARGIN_BYTES

    private fun deletePartialFiles(folder: File) {
        folder.listFiles { file -> file.name.endsWith(PARTIAL_FILE_SUFFIX) }.orEmpty().forEach(File::deleteTree)
    }
}

// Resolve the parent separately so a normal platform alias above noBackupFilesDir does not turn
// every child into a link. An unresolvable entry is always treated as a leaf.
private fun File.isRealDirectory(): Boolean =
    try {
        isDirectory && canonicalFile == File(parentFile?.canonicalFile, name)
    } catch (_: IOException) {
        false
    }

private fun File.deleteTree() {
    if (isRealDirectory()) listFiles()?.forEach(File::deleteTree)
    delete()
}

/** The first [maxBytes] of [file], or fewer when it is shorter; null when it cannot be read. */
internal fun readHead(
    file: File,
    maxBytes: Int,
): ByteArray? =
    try {
        FileInputStream(file).use { input -> readUpTo(input, maxBytes) }
    } catch (e: IOException) {
        Log.w(TAG, "download unreadable", e)
        null
    }

private fun readUpTo(
    input: InputStream,
    maxBytes: Int,
): ByteArray {
    val buffer = ByteArray(maxBytes)
    var filled = 0
    while (filled < maxBytes) {
        val read = input.read(buffer, filled, maxBytes - filled)
        if (read < 0) break
        filled += read
    }
    return buffer.copyOf(filled)
}

private const val TAG = "SessionFilesGateway"

// In the app's no-backup files folder: downloads the app can fetch again have no place in a backup.
private const val SESSIONS_FOLDER = "sessions"

// pack.json, assets.json and the media names: letters, digits, dots, '-' and '_', never a path.
private val FILE_NAME = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}")
