// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import android.util.Log
import com.tinkernorth.trivia.core.net.MAX_DOCUMENT_BYTES
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * The last catalog a server sent that the app could read: its bytes as they came, the ETag to revalidate
 * them with, and [finalUrl], the URL they came from, which their relative URLs resolve against.
 */
internal class CachedCatalog(
    val bytes: ByteArray,
    val etag: String?,
    val finalUrl: String,
)

/**
 * The last good catalog of each server, one file per catalog URL in [directory], so the pack list has
 * something to show when a server cannot be reached and an unchanged catalog costs a 304. A file is
 * replaced in one rename, and read back only when it is whole and was written for the URL asked about;
 * any other file reads as nothing and is deleted. Only the [MAX_CACHED_CATALOGS] servers saved most
 * recently are kept. Never throws; every method BLOCKS: call it on the IO dispatcher.
 */
internal class CatalogCache(
    private val directory: () -> File,
) {
    fun read(catalogUrl: String): CachedCatalog? {
        val file = fileFor(catalogUrl)
        if (!file.exists()) return null
        val entry = readFile(file, catalogUrl)
        if (entry == null) file.delete()
        return entry
    }

    fun write(
        catalogUrl: String,
        catalog: CachedCatalog,
    ) {
        val file = fileFor(catalogUrl)
        val partial = File(file.path + PARTIAL_SUFFIX)
        try {
            file.parentFile?.mkdirs()
            FileOutputStream(partial).use { stream ->
                DataOutputStream(BufferedOutputStream(stream)).let { output ->
                    writeEntry(output, catalogUrl, catalog)
                    output.flush()
                }
                stream.fd.sync()
            }
            if (!partial.renameTo(file)) throw IOException("could not rename ${partial.name}")
            keepNewest(except = file)
        } catch (e: IOException) {
            Log.w(TAG, "catalog not saved", e)
            partial.delete()
        }
    }

    fun forget(catalogUrl: String) {
        fileFor(catalogUrl).delete()
    }

    private fun readFile(
        file: File,
        catalogUrl: String,
    ): CachedCatalog? =
        try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input -> readEntry(input, catalogUrl) }
        } catch (e: IOException) {
            Log.w(TAG, "saved catalog unreadable, dropped", e)
            null
        }

    private fun fileFor(catalogUrl: String): File = File(directory(), sha256Hex(catalogUrl) + ENTRY_SUFFIX)

    // The other entries beyond the newest ones are deleted, the oldest first.
    private fun keepNewest(except: File) {
        val others = directory().listFiles { file -> file.name.endsWith(ENTRY_SUFFIX) && file != except }.orEmpty()
        others
            .sortedByDescending(File::lastModified)
            .drop(MAX_CACHED_CATALOGS - 1)
            .forEach(File::delete)
    }
}

// Null for an entry that is not whole or was written for another URL.
private fun readEntry(
    input: DataInputStream,
    catalogUrl: String,
): CachedCatalog? {
    if (input.readInt() != FORMAT_MARK) return null
    val savedFor = input.readUTF()
    val finalUrl = input.readUTF()
    val etag = if (input.readBoolean()) input.readUTF() else null
    val size = input.readInt()
    if (savedFor != catalogUrl || size !in 0..MAX_DOCUMENT_BYTES) return null
    val bytes = ByteArray(size)
    input.readFully(bytes)
    val endsThere = input.read() == END_OF_STREAM
    return if (endsThere) CachedCatalog(bytes, etag, finalUrl) else null
}

private fun writeEntry(
    output: DataOutputStream,
    catalogUrl: String,
    catalog: CachedCatalog,
) {
    output.writeInt(FORMAT_MARK)
    output.writeUTF(catalogUrl)
    output.writeUTF(catalog.finalUrl)
    output.writeBoolean(catalog.etag != null)
    catalog.etag?.let(output::writeUTF)
    output.writeInt(catalog.bytes.size)
    output.write(catalog.bytes)
}

private fun sha256Hex(text: String): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(text.toByteArray())
        .joinToString("") { byte -> "%02x".format(byte) }

/** How many servers' catalogs are kept: the current one, and a few the host may switch back to. */
internal const val MAX_CACHED_CATALOGS = 4

private const val TAG = "CatalogCache"
private const val ENTRY_SUFFIX = ".catalog"
private const val PARTIAL_SUFFIX = ".tmp"
private const val END_OF_STREAM = -1

// "TRC1": the first four bytes of every entry, naming this layout, so a file in any other layout is
// read as nothing rather than misread.
private const val FORMAT_MARK = 0x54524331
