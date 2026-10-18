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

    private fun TestScope.loader(): CoverLoader =
        CoverLoader(
            folder = { folder },
            fetch = { url, target ->
                fetched += url
                served(url)?.let(target::writeBytes) != null
            },
            decode = { file, width, height ->
                decoded += Triple(file, width, height)
                bitmap
            },
            peekDecoded = { file -> bitmap.takeIf { file == File(folder, mediaBaseName(NIGHT)) } },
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

            assertSame(bitmap, covers.peek(NIGHT))
            assertNull(covers.peek(SPACE))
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

private const val IHDR_LENGTH = 13
private const val CRC_LENGTH = 4
