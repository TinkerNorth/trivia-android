// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.PACK_FILE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class SessionFilesGatewayTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root: File get() = File(folder.root, "sessions")
    private var usable = 0L
    private val measuredAt = mutableListOf<File>()
    private val files =
        SessionFilesGateway({ root }) { place ->
            measuredAt += place
            usable
        }

    private fun namesIn(directory: File): Set<String> = directory.list().orEmpty().toSet()

    // ── Folders and files ───────────────────────────────────────────────────

    @Test
    fun `a session's folder is made under the root and named by its id`() {
        val made = files.create(ACTIVE)

        assertEquals(File(root, ACTIVE), made)
        assertTrue(made.isDirectory)
        assertTrue(files.exists(ACTIVE))
    }

    @Test
    fun `a written file holds exactly its bytes and leaves no partial file`() {
        files.create(ACTIVE)

        files.write(ACTIVE, PACK_FILE, PACK_BYTES)

        assertArrayEquals(PACK_BYTES, File(root, "$ACTIVE/$PACK_FILE").readBytes())
        assertEquals(setOf(PACK_FILE), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `a second write replaces the first whole`() {
        files.create(ACTIVE)
        files.write(ACTIVE, ASSETS_FILE, PACK_BYTES)

        files.write(ACTIVE, ASSETS_FILE, OTHER_BYTES)

        assertArrayEquals(OTHER_BYTES, files.read(ACTIVE, ASSETS_FILE))
        assertEquals(setOf(ASSETS_FILE), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `a write that cannot land fails and leaves what was there, without a partial file`() {
        files.create(ACTIVE)
        // A folder in the file's place: the bytes are written, but the rename over it fails.
        val blocker = File(root, "$ACTIVE/$PACK_FILE").apply { mkdirs() }

        assertThrows(IOException::class.java) { files.write(ACTIVE, PACK_FILE, PACK_BYTES) }

        assertTrue(blocker.isDirectory)
        assertEquals(setOf(PACK_FILE), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `writing into a session without a folder fails and makes nothing`() {
        assertThrows(IOException::class.java) { files.write(ACTIVE, PACK_FILE, PACK_BYTES) }

        assertFalse(File(root, ACTIVE).exists())
    }

    @Test
    fun `a file that is not there reads as nothing`() {
        files.create(ACTIVE)

        assertNull(files.read(ACTIVE, ASSETS_FILE))
        assertNull(files.read(OTHER, ASSETS_FILE))
    }

    @Test
    fun `only a session id names a folder and only a plain name names a file`() {
        for (id in listOf("", "../escape", "a/b", ".", "x".repeat(65))) {
            assertThrows(id, IllegalArgumentException::class.java) { files.folderOf(id) }
        }
        for (name in listOf("", "../$PACK_FILE", "nested/$PACK_FILE", ".hidden")) {
            assertThrows(name, IllegalArgumentException::class.java) { files.fileOf(ACTIVE, name) }
        }
    }

    @Test
    fun `a session is deleted with everything in it`() {
        files.create(ACTIVE)
        files.write(ACTIVE, PACK_FILE, PACK_BYTES)
        File(root, "$ACTIVE/$PARTIAL").writeBytes(PACK_BYTES)

        files.delete(ACTIVE)

        assertFalse(File(root, ACTIVE).exists())
        assertFalse(files.exists(ACTIVE))
    }

    @Test
    fun `deleting a session that has no folder does nothing`() {
        files.delete(ACTIVE)

        assertFalse(root.exists())
    }

    // ── Media names ─────────────────────────────────────────────────────────

    @Test
    fun `media download under the sha256 of their url and keep the extension their bytes show`() {
        files.create(ACTIVE)
        files.downloadTarget(ACTIVE, MEDIA_URL).writeBytes(PACK_BYTES)

        val name = files.keepDownload(ACTIVE, MEDIA_URL, "png")

        assertEquals("$MEDIA_URL_SHA256.png", name)
        assertEquals(File(root, "$ACTIVE/$MEDIA_URL_SHA256"), files.downloadTarget(ACTIVE, MEDIA_URL))
        assertEquals(setOf("$MEDIA_URL_SHA256.png"), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `a discarded download is gone`() {
        files.create(ACTIVE)
        files.downloadTarget(ACTIVE, MEDIA_URL).writeBytes(PACK_BYTES)

        files.discardDownload(ACTIVE, MEDIA_URL)

        assertEquals(emptySet<String>(), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `keeping a download that is not there fails`() {
        files.create(ACTIVE)

        assertThrows(IOException::class.java) { files.keepDownload(ACTIVE, MEDIA_URL, "png") }
    }

    @Test
    fun `the head of a file is its first bytes, or all of a shorter file`() {
        val file = File(folder.root, "media").apply { writeBytes(PACK_BYTES) }

        assertArrayEquals(PACK_BYTES.copyOf(4), readHead(file, 4))
        assertArrayEquals(PACK_BYTES, readHead(file, PACK_BYTES.size + 10))
        assertNull(readHead(File(folder.root, "missing"), 4))
    }

    // ── The sweep ───────────────────────────────────────────────────────────

    @Test
    fun `the sweep keeps the active session and deletes every other folder`() {
        keptSession(ACTIVE)
        keptSession(OTHER)

        files.sweep { setOf(ACTIVE) }

        assertEquals(setOf(ACTIVE), namesIn(root))
        assertArrayEquals(PACK_BYTES, files.read(ACTIVE, PACK_FILE))
    }

    @Test
    fun `the sweep deletes the partial files in the active folder and nothing else there`() {
        keptSession(ACTIVE)
        File(root, "$ACTIVE/$PARTIAL").writeBytes(PACK_BYTES)
        File(root, "$ACTIVE/$PACK_FILE$TMP").writeBytes(PACK_BYTES)

        files.sweep { setOf(ACTIVE) }

        assertEquals(setOf(PACK_FILE), namesIn(File(root, ACTIVE)))
    }

    @Test
    fun `without an active session the sweep deletes every folder`() {
        keptSession(ACTIVE)
        keptSession(OTHER)

        files.sweep { emptySet() }

        assertEquals(emptySet<String>(), namesIn(root))
    }

    @Test
    fun `the sweep spares a folder being prepared, partial downloads and all`() {
        preparingSession(PREPARING)
        File(root, "$PREPARING/$PARTIAL").writeBytes(PACK_BYTES)

        files.sweep { setOf(ACTIVE) }

        assertEquals(setOf(PACK_FILE, PARTIAL), namesIn(File(root, PREPARING)))
    }

    @Test
    fun `the active show keeps its in-flight optional media until preparation releases it`() {
        preparingSession(ACTIVE)
        File(root, "$ACTIVE/$PARTIAL").writeBytes(PACK_BYTES)
        files.sweep { setOf(ACTIVE) }
        assertTrue(File(root, "$ACTIVE/$PARTIAL").exists())
        files.release(ACTIVE)
        files.sweep { setOf(ACTIVE) }
        assertFalse(File(root, "$ACTIVE/$PARTIAL").exists())
    }

    @Test
    fun `a released folder is swept like any other`() {
        keptSession(PREPARING)

        files.sweep { setOf(ACTIVE) }

        assertFalse(File(root, PREPARING).exists())
    }

    @Test
    fun `a deleted session no longer holds the sweep off a new folder of the same name`() {
        preparingSession(PREPARING)
        files.delete(PREPARING)
        File(root, PREPARING).mkdirs()

        files.sweep { setOf(ACTIVE) }

        assertFalse(File(root, PREPARING).exists())
    }

    @Test
    fun `anything else in the root goes too`() {
        keptSession(ACTIVE)
        File(root, "stray$TMP").writeBytes(PACK_BYTES)
        File(root, "notes").writeBytes(PACK_BYTES)

        files.sweep { setOf(ACTIVE) }

        assertEquals(setOf(ACTIVE), namesIn(root))
    }

    @Test
    fun `a session that takes over just as the sweep asks is the one kept`() {
        keptSession(ACTIVE)

        files.sweep {
            // A new session is adopted at the very moment the sweep asks which one is active.
            keptSession(OTHER)
            setOf(OTHER)
        }

        assertEquals(setOf(OTHER), namesIn(root))
    }

    @Test
    fun `the active session is asked while the sweep holds the folders, so no session can take over in between`() {
        keptSession(ACTIVE)
        val released = CountDownLatch(1)

        files.sweep {
            thread {
                files.release(OTHER)
                released.countDown()
            }
            assertFalse(released.await(HELD_MS, TimeUnit.MILLISECONDS))
            setOf(ACTIVE)
        }

        assertTrue(released.await(WAIT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun `cleanup unlinks directory entries without visiting their targets`() {
        val outside = File(folder.root, "outside").apply { mkdir() }
        val sentinel = File(outside, "keep.tmp").apply { writeText("keep") }
        keptSession(ACTIVE)
        val nested = File(files.folderOf(ACTIVE), "linked.tmp")
        Files.createSymbolicLink(nested.toPath(), outside.toPath())
        files.sweep { setOf(ACTIVE) }
        assertTrue(sentinel.isFile)
        assertFalse(Files.isSymbolicLink(nested.toPath()))

        keptSession(OTHER)
        Files.createSymbolicLink(File(files.folderOf(OTHER), "linked").toPath(), outside.toPath())
        files.delete(OTHER)
        assertTrue(sentinel.isFile)

        val activeLink = File(root, OTHER)
        Files.createSymbolicLink(activeLink.toPath(), outside.toPath())
        files.sweep { setOf(OTHER) }
        assertTrue(sentinel.isFile)
        assertFalse(Files.isSymbolicLink(activeLink.toPath()))
    }

    @Test
    fun `sweeping before any session exists does nothing`() {
        files.sweep { setOf(ACTIVE) }

        assertFalse(root.exists())
    }

    // ── Space ───────────────────────────────────────────────────────────────

    @Test
    fun `there is room when the usable space beats the estimate by more than 50 MB`() {
        files.create(ACTIVE)
        usable = ESTIMATE + MARGIN + 1

        assertTrue(files.hasRoomFor(ESTIMATE))
    }

    @Test
    fun `exactly 50 MB to spare is not enough`() {
        files.create(ACTIVE)
        usable = ESTIMATE + MARGIN

        assertFalse(files.hasRoomFor(ESTIMATE))
    }

    @Test
    fun `usable space is measured on the root, or the nearest folder above it that exists`() {
        usable = ESTIMATE

        assertEquals(ESTIMATE, files.usableBytes())
        files.create(ACTIVE)
        files.usableBytes()

        assertEquals(listOf(folder.root, root), measuredAt)
    }

    // A session as preparation leaves it: its folder with a pack, released to the sweep's judgement.
    private fun keptSession(id: String) {
        preparingSession(id)
        files.release(id)
    }

    // A session still being prepared: the sweep keeps away from it.
    private fun preparingSession(id: String) {
        files.create(id)
        files.write(id, PACK_FILE, PACK_BYTES)
    }

    private companion object {
        const val ACTIVE = "4b0c6a62-1d0e-4f3a-9c55-7a1e2d3f4b5c"
        const val OTHER = "8e2f1c3d-5a6b-4c7d-8e9f-0a1b2c3d4e5f"
        const val PREPARING = "c1d2e3f4-a5b6-4c7d-8e9f-a0b1c2d3e4f5"
        const val TMP = ".tmp"
        const val PARTIAL = "9c3ee0c823415f821b3bb872570df29c8c5175b180d7f3ee79d5590ab0be89ff.tmp"
        const val MEDIA_URL = "https://example.com/v1/media/fish.png"

        // sha256 of MEDIA_URL, worked out apart from the app (Python's hashlib).
        const val MEDIA_URL_SHA256 = "9c3ee0c823415f821b3bb872570df29c8c5175b180d7f3ee79d5590ab0be89ff"
        const val HELD_MS = 200L
        const val WAIT_SECONDS = 5L
        const val ESTIMATE = 100L * BYTES_PER_MB
        const val MARGIN = 50L * BYTES_PER_MB
        val PACK_BYTES = """{"schemaVersion": 1}""".toByteArray()
        val OTHER_BYTES = """{"formatVersion": 1}""".toByteArray()
    }
}
