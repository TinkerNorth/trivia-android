// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.PACK_FILE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SavedPackStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val directory by lazy { folder.newFolder("saved") }
    private val source by lazy {
        folder.newFolder("session").apply {
            File(this, PACK_FILE).writeText("1")
            File(this, ASSETS_FILE).writeText("2")
        }
    }
    private var failCopy = false

    private fun store(
        maxBytes: Long = 100L,
        maxPacks: Int = 6,
    ): SavedPackStore =
        SavedPackStore({ directory }, APP_JSON, { src, dest ->
            if (failCopy) throw IOException("No more storage")
            src.copyTo(dest)
        }, maxBytes, maxPacks)

    private fun pack(origin: String): SavedPack {
        val entry = PackEntry("same", "Host's pack", "https://shared.example/pack")
        return SavedPack(
            key = SavedPackStore.key(origin, entry),
            catalogUrl = origin,
            id = entry.id,
            url = entry.url,
            language = null,
            questionCount = 1,
            hash = "first version",
            finalUrl = "https://media.example/redirect",
            updated = null,
            etag = null,
            title = entry.title,
            checkedAt = 10,
            quality = SavedPackQuality.Prepared,
        )
    }

    @Test
    fun `a failed update keeps the earlier copy and a restart retains only valid generations`() {
        val first = pack("https://one.example/catalog")
        val second = pack("https://two.example/catalog")
        val store = store()
        store.save(first, source)
        assertNull(store.find(second.key))
        assertEquals(setOf(first.catalogUrl), store.savedEntries.value.keys)
        assertEquals(
            first.url,
            store.savedEntries.value
                .getValue(first.catalogUrl)
                .single()
                .url,
        )
        File(source, PACK_FILE).writeText("new")
        failCopy = true
        store.save(first.copy(hash = "next version"), source)
        failCopy = false
        val pending = File(directory, ".pending-interrupted").apply { mkdir() }
        val reopened = store()
        val saved = requireNotNull(reopened.find(first.key))
        val session = folder.newFolder("another-session")
        assertTrue(reopened.restore(saved, session))
        assertEquals("1", File(session, PACK_FILE).readText())
        assertFalse(pending.exists())

        val published = directory.listFiles()!!.single()
        File(published, PACK_FILE).delete()
        assertFalse(reopened.restore(saved, folder.newFolder("third-session")))
        assertTrue(reopened.available.value.isEmpty())
        assertTrue(reopened.savedEntries.value.isEmpty())
    }

    @Test
    fun `recently used packs survive count and byte eviction and an oversize update keeps its predecessor`() {
        val store = store(maxBytes = 4, maxPacks = 2)
        val first = pack("https://one.example")
        val second = pack("https://two.example")
        val third = pack("https://three.example")
        store.save(first, source)
        val oldFolder = directory.listFiles()!!.single()
        store.save(second, source)
        oldFolder.setLastModified(1)
        store.save(third, source)
        assertEquals(setOf(second.key, third.key), store.available.value.keys)

        File(source, "large.png").writeBytes(ByteArray(10))
        store.save(second.copy(hash = "too large"), source)
        assertEquals(second.hash, store.find(second.key)?.hash)
        val onlyOne = store(maxBytes = 2)
        onlyOne.find(third.key)
        assertEquals(1, onlyOne.available.value.size)
    }
}
