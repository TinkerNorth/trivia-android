// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.media

import android.graphics.Bitmap
import com.tinkernorth.trivia.core.session.mediaBaseName
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

// The pack list's covers over a stand-in for the network and the decoder: what is downloaded, kept,
// refused, remembered as failed and cleared away.
@OptIn(ExperimentalCoroutinesApi::class)
class CoverLoaderTest {
    @get:Rule val temporary = TemporaryFolder()

    private val folder by lazy { File(temporary.root, "covers") }
    private val fetched = mutableListOf<String>()
    private val decoded = mutableListOf<Triple<File, Int, Int>>()
    private val bitmap = mockk<Bitmap>()
    private var served: (String) -> ByteArray? = { pngHeader(1280, 720) }
    private var reachable = true
    private var readsOfCacheDirectory = 0
    private var now = System.currentTimeMillis()
    private val remembered = mutableMapOf<File, Bitmap>()
    private val replacement = mockk<Bitmap>()
    private var canDecode = true

    private fun TestScope.loader(): CoverLoader =
        CoverLoader(
            folder = {
                readsOfCacheDirectory++
                folder
            },
            fetch = { url, target ->
                fetched += url
                served(url)?.let(target::writeBytes) != null
            },
            decode = { file, width, height ->
                decoded += Triple(file, width, height)
                remembered.getOrPut(file) { bitmap }
            },
            peekDecoded = remembered::get,
            replace = { candidate, file, width, height ->
                if (canDecode && candidate.renameTo(file)) {
                    decoded += Triple(file, width, height)
                    val current = if (file.readBytes().contentEquals(newArtwork)) replacement else bitmap
                    remembered[file] = current
                    current
                } else {
                    null
                }
            },
            nowMs = { now },
            mayReach = { reachable },
            io = StandardTestDispatcher(testScheduler),
        )

    @Test
    fun `a cover downloads once into the cache folder, then is decoded at the size asked`() =
        runTest {
            val covers = loader()

            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertSame(bitmap, covers.load(NIGHT, 384, 216))

            val file = File(folder, mediaBaseName(NIGHT))
            assertEquals(listOf(NIGHT), fetched)
            assertTrue(file.isFile)
            assertEquals(listOf(Triple(file, 384, 216), Triple(file, 384, 216)), decoded)
        }

    @Test
    fun `a decoded cover is found without the disk, and only its own`() =
        runTest {
            val covers = loader()

            assertNull(covers.peek(NIGHT))
            assertEquals(0, readsOfCacheDirectory)
            covers.load(NIGHT, 384, 216)
            val reads = readsOfCacheDirectory
            assertSame(bitmap, covers.peek(NIGHT))
            assertNull(covers.peek(SPACE))
            assertEquals(reads, readsOfCacheDirectory)
        }

    @Test
    fun `a changed cover at the same URL replaces both the disk image and the visible bitmap after expiry`() =
        runTest {
            val covers = loader()
            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            val destination = File(folder, mediaBaseName(NIGHT))
            now = destination.lastModified() + TWO_HOURS_MS
            served = { newArtwork }

            assertSame(bitmap, covers.peek(NIGHT))
            assertSame(replacement, covers.load(NIGHT, 384, 216))
            assertSame(replacement, covers.peek(NIGHT))
            assertSame(replacement, covers.load(NIGHT, 384, 216))
            assertArrayEquals(newArtwork, destination.readBytes())
            assertEquals(listOf(NIGHT, NIGHT), fetched)
        }

    @Test
    fun `after a process restart failure to revalidate including undecodable bytes leaves the good image usable`() =
        runTest {
            val original = checkNotNull(served(NIGHT))
            loader().load(NIGHT, 384, 216)
            remembered.clear()
            val covers = loader()
            val destination = File(folder, mediaBaseName(NIGHT))
            now = destination.lastModified() + TWO_HOURS_MS
            served = { null }

            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertArrayEquals(original, destination.readBytes())
            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertEquals(2, fetched.size)
            covers.retain(listOf(NIGHT))
            served = { newArtwork }
            canDecode = false
            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertArrayEquals(original, destination.readBytes())
            assertEquals(listOf(destination), folder.listFiles().orEmpty().toList())

            now += TWO_HOURS_MS
            canDecode = true
            assertSame(replacement, covers.load(NIGHT, 384, 216))
            assertEquals(4, fetched.size)
        }

    @Test
    fun `a download that is not a picture is deleted and not asked for again`() =
        runTest {
            served = { "<html>not found</html>".toByteArray() }
            val covers = loader()

            assertNull(covers.load(NIGHT, 384, 216))
            assertNull(covers.load(NIGHT, 384, 216))

            assertEquals(listOf(NIGHT), fetched)
            assertFalse(File(folder, mediaBaseName(NIGHT)).exists())
            assertEquals(emptyList<Any>(), decoded)
        }

    @Test
    fun `a picture over the pixel limits is refused like a missing one`() =
        runTest {
            served = { pngHeader(5000, 100) }
            val covers = loader()

            assertNull(covers.load(NIGHT, 384, 216))

            assertFalse(File(folder, mediaBaseName(NIGHT)).exists())
        }

    @Test
    fun `a failed download is not asked for again`() =
        runTest {
            served = { null }
            val covers = loader()

            assertNull(covers.load(NIGHT, 384, 216))
            assertNull(covers.load(NIGHT, 384, 216))

            assertEquals(listOf(NIGHT), fetched)
        }

    @Test
    fun `covers that failed are tried again once the list comes back`() =
        runTest {
            served = { null }
            val covers = loader()
            covers.load(NIGHT, 384, 216)
            served = { pngHeader(1280, 720) }

            covers.retain(listOf(NIGHT))

            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertEquals(listOf(NIGHT, NIGHT), fetched)
        }

    @Test
    fun `a cover on a server the app may not reach yet is not fetched, and is fetched once it may`() =
        runTest {
            reachable = false
            val covers = loader()

            assertNull(covers.load(NIGHT, 384, 216))
            assertEquals(emptyList<String>(), fetched)

            reachable = true
            assertSame(bitmap, covers.load(NIGHT, 384, 216))
            assertEquals(listOf(NIGHT), fetched)
        }

    @Test
    fun `only the covers of the list on screen are kept`() =
        runTest {
            val covers = loader()
            covers.load(NIGHT, 384, 216)
            covers.load(SPACE, 384, 216)
            File(folder, mediaBaseName(SPACE) + ".tmp").writeBytes(byteArrayOf(1))

            covers.retain(listOf(NIGHT))

            assertEquals(listOf(mediaBaseName(NIGHT)), folder.list().orEmpty().toList())
        }

    @Test
    fun `nothing is kept or deleted before the first cover arrives`() =
        runTest {
            loader().retain(listOf(NIGHT))

            assertFalse(folder.exists())
        }
}

private const val NIGHT = "https://example.com/v1/covers/night.png"
private const val SPACE = "https://example.com/v1/covers/space.png"

// The start of a PNG: its signature and an IHDR chunk with the size, 8-bit RGB.
private fun pngHeader(
    width: Int,
    height: Int,
): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    out.write(int32(IHDR_LENGTH))
    out.write("IHDR".toByteArray())
    out.write(int32(width))
    out.write(int32(height))
    out.write(byteArrayOf(8, 2, 0, 0, 0))
    out.write(ByteArray(CRC_LENGTH))
    return out.toByteArray()
}

private fun int32(value: Int): ByteArray = ByteArray(4) { index -> (value shr (8 * (3 - index))).toByte() }

private val newArtwork = pngHeader(640, 480)
private const val TWO_HOURS_MS = 2L * 60 * 60 * 1000
private const val IHDR_LENGTH = 13
private const val CRC_LENGTH = 4
