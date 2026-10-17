// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CatalogCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val directory: File get() = File(folder.root, "catalog_cache")
    private val cache = CatalogCache { directory }

    private fun entryFiles(): List<File> = directory.listFiles().orEmpty().filter { it.name.endsWith(".catalog") }

    // An entry holds the URL it was saved for, as text.
    private fun fileHolding(url: String): File = entryFiles().single { it.readBytes().decodeToString().contains(url) }

    @Test
    fun `a saved catalog reads back with its etag and the url it came from`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, FINAL_URL))

        val read = cache.read(SERVER_A)

        assertArrayEquals(BODY, read?.bytes)
        assertEquals(ETAG, read?.etag)
        assertEquals(FINAL_URL, read?.finalUrl)
    }

    @Test
    fun `a catalog saved without an etag reads back without one`() {
        cache.write(SERVER_A, CachedCatalog(BODY, null, SERVER_A))

        assertNull(cache.read(SERVER_A)?.etag)
        assertNotNull(cache.read(SERVER_A))
    }

    @Test
    fun `nothing saved reads as nothing`() {
        assertNull(cache.read(SERVER_A))
    }

    @Test
    fun `each server has its own copy`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        cache.write(SERVER_B, CachedCatalog(OTHER_BODY, null, SERVER_B))

        assertArrayEquals(BODY, cache.read(SERVER_A)?.bytes)
        assertArrayEquals(OTHER_BODY, cache.read(SERVER_B)?.bytes)
    }

    @Test
    fun `a newer copy replaces the older one and leaves no partial file`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        cache.write(SERVER_A, CachedCatalog(OTHER_BODY, null, SERVER_A))

        assertArrayEquals(OTHER_BODY, cache.read(SERVER_A)?.bytes)
        assertEquals(1, entryFiles().size)
        assertEquals(emptyList<String>(), directory.list().orEmpty().filter { it.endsWith(".tmp") })
    }

    @Test
    fun `a damaged file reads as nothing and is deleted`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        val file = entryFiles().single()
        file.writeBytes(file.readBytes().copyOf(file.length().toInt() - 3))

        assertNull(cache.read(SERVER_A))
        assertFalse(file.exists())
    }

    @Test
    fun `a file with bytes after its entry reads as nothing`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        entryFiles().single().appendBytes(byteArrayOf(1))

        assertNull(cache.read(SERVER_A))
    }

    @Test
    fun `a file in another layout reads as nothing`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        entryFiles().single().writeText("""{"schemaVersion": 1, "packs": []}""")

        assertNull(cache.read(SERVER_A))
    }

    @Test
    fun `a file written for another url is never served for this one`() {
        cache.write(SERVER_B, CachedCatalog(OTHER_BODY, null, SERVER_B))
        val fileForB = entryFiles().single()
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))
        val fileForA = entryFiles().single { it != fileForB }
        fileForB.copyTo(fileForA, overwrite = true)

        assertNull(cache.read(SERVER_A))
    }

    @Test
    fun `only the servers saved most recently are kept`() {
        val servers = (1..MAX_CACHED_CATALOGS + 1).map { "https://server-$it.example.com/v1/catalog.json" }
        servers.forEachIndexed { index, url ->
            cache.write(url, CachedCatalog(BODY, null, url))
            // Rising modification times a second apart, whatever the file system's clock resolution.
            fileHolding(url).setLastModified(SECOND_MS * (index + 1))
        }

        assertNull(cache.read(servers.first()))
        servers.drop(1).forEach { url -> assertNotNull(url, cache.read(url)) }
        assertEquals(MAX_CACHED_CATALOGS, entryFiles().size)
    }

    @Test
    fun `forgetting a server deletes its copy`() {
        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))

        cache.forget(SERVER_A)

        assertNull(cache.read(SERVER_A))
        assertEquals(emptyList<File>(), entryFiles())
    }

    @Test
    fun `a folder that cannot be written to saves nothing and throws nothing`() {
        folder.root.resolve("catalog_cache").writeText("a file where the folder should be")

        cache.write(SERVER_A, CachedCatalog(BODY, ETAG, SERVER_A))

        assertNull(cache.read(SERVER_A))
    }

    private companion object {
        const val SERVER_A = "https://a.example.com/v1/catalog.json"
        const val SERVER_B = "https://b.example.com/v1/catalog.json"
        const val FINAL_URL = "https://cdn.example.com/a/v1/catalog.json"
        const val ETAG = "W/\"5f3c\""
        const val SECOND_MS = 1_000L
        val BODY = """{"schemaVersion": 1, "packs": []}""".toByteArray()
        val OTHER_BODY = """{"schemaVersion": 1, "packs": [], "themes": []}""".toByteArray()
    }
}
