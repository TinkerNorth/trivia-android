// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.media

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class MediaSniffingTest {
    // ── PNG ─────────────────────────────────────────────────────────────────

    @Test
    fun `a png's size comes from its header and colour types 4 and 6 carry alpha`() {
        assertEquals(ImageHeader(ImageFormat.Png, 512, 384, true), sniffImage(png(512, 384, colourType = 6)))
        assertEquals(ImageHeader(ImageFormat.Png, 16, 16, true), sniffImage(png(16, 16, colourType = 4)))
        assertEquals(ImageHeader(ImageFormat.Png, 16, 16, false), sniffImage(png(16, 16, colourType = 2)))
    }

    @Test
    fun `a png without an alpha channel has alpha through a trns chunk before its image data`() {
        val palette = png(64, 64, colourType = 3, chunks = listOf("PLTE" to 9, "tRNS" to 3, "IDAT" to 20))

        assertEquals(true, sniffImage(palette)?.hasAlpha)
    }

    @Test
    fun `a trns chunk after the image data does not count`() {
        val late = png(64, 64, colourType = 2, chunks = listOf("IDAT" to 20, "tRNS" to 6))

        assertEquals(false, sniffImage(late)?.hasAlpha)
    }

    @Test
    fun `a png declaring more pixels than an int holds reads as the largest int`() {
        assertEquals(Int.MAX_VALUE, sniffImage(png(-1, 10, colourType = 6))?.widthPx)
    }

    @Test
    fun `too little of a png is not an image`() {
        assertNull(sniffImage(png(16, 16, colourType = 6).copyOf(25)))
    }

    // ── JPEG ────────────────────────────────────────────────────────────────

    @Test
    fun `a jpeg's size comes from its first frame header, past the segments before it`() {
        val photo = jpeg(segment(0xE0, 14), segment(0xDB, 65), frame(0xC0, width = 768, height = 960))

        assertEquals(ImageHeader(ImageFormat.Jpeg, 768, 960, false), sniffImage(photo))
    }

    @Test
    fun `fill bytes and markers without a length are stepped over`() {
        val photo = jpeg(bytes(0xFF, 0xFF), bytes(0xFF, 0xD0), bytes(0x00), frame(0xC2, width = 320, height = 200))

        assertEquals(ImageHeader(ImageFormat.Jpeg, 320, 200, false), sniffImage(photo))
    }

    @Test
    fun `a jpeg whose scan starts before any frame header is not an image`() {
        assertNull(sniffImage(jpeg(segment(0xE0, 14), segment(0xDA, 12), frame(0xC0, width = 8, height = 8))))
    }

    @Test
    fun `a jpeg cut off before its frame header is not an image`() {
        assertNull(sniffImage(jpeg(segment(0xE0, 14)) + bytes(0xFF, 0xC0, 0x00)))
    }

    // ── WebP ────────────────────────────────────────────────────────────────

    @Test
    fun `a lossy webp's size comes from its key frame and it has no alpha`() {
        assertEquals(ImageHeader(ImageFormat.WebP, 640, 480, false), sniffImage(webpLossy(640, 480)))
    }

    @Test
    fun `a lossy webp's scaling bits are not part of its size`() {
        assertEquals(640, sniffImage(webpLossy(640 or 0xC000, 480))?.widthPx)
    }

    @Test
    fun `a lossy webp without the key frame start code is not an image`() {
        assertNull(sniffImage(webpLossy(640, 480).also { it[24] = 0x00 }))
    }

    @Test
    fun `a lossless webp packs its size and alpha into one word`() {
        assertEquals(ImageHeader(ImageFormat.WebP, 300, 200, true), sniffImage(webpLossless(300, 200, alpha = true)))
        assertEquals(ImageHeader(ImageFormat.WebP, 300, 200, false), sniffImage(webpLossless(300, 200, alpha = false)))
    }

    @Test
    fun `an extended webp has its size in 24-bit fields and an alpha flag`() {
        assertEquals(ImageHeader(ImageFormat.WebP, 480, 600, true), sniffImage(webpExtended(480, 600, flags = 0x10)))
        assertEquals(ImageHeader(ImageFormat.WebP, 4097, 1, false), sniffImage(webpExtended(4097, 1, flags = 0x08)))
    }

    @Test
    fun `other files are not images`() {
        assertNull(sniffImage("GIF89a".toByteArray() + ByteArray(40)))
        assertNull(sniffImage(ByteArray(0)))
        assertNull(sniffImage(webpLossy(640, 480).copyOf(29)))
    }

    // ── Fonts and audio ─────────────────────────────────────────────────────

    @Test
    fun `fonts are known by their first four bytes`() {
        assertEquals(FontFormat.TrueType, sniffFont(bytes(0x00, 0x01, 0x00, 0x00, 0x00, 0x10)))
        assertEquals(FontFormat.TrueType, sniffFont("true".toByteArray()))
        assertEquals(FontFormat.OpenType, sniffFont("OTTO".toByteArray()))
        assertNull(sniffFont("wOFF".toByteArray()))
        assertNull(sniffFont(bytes(0x00, 0x01, 0x00)))
    }

    @Test
    fun `ogg is vorbis or opus by the header in its first 512 bytes`() {
        assertEquals(AudioFormat.OggVorbis, sniffAudio(ogg(bytes(0x01) + "vorbis".toByteArray(), at = 28)))
        assertEquals(AudioFormat.OggOpus, sniffAudio(ogg("OpusHead".toByteArray(), at = 28)))
        assertNull(sniffAudio(ogg("Speex   ".toByteArray(), at = 28)))
        assertNull(sniffAudio(ogg(bytes(0x01) + "vorbis".toByteArray(), at = 510)))
    }

    @Test
    fun `mp3 is known by an id3 tag or a frame sync, m4a by its ftyp box`() {
        assertEquals(AudioFormat.Mp3, sniffAudio("ID3".toByteArray() + ByteArray(10)))
        assertEquals(AudioFormat.Mp3, sniffAudio(bytes(0xFF, 0xFB, 0x90, 0x00)))
        assertEquals(AudioFormat.M4a, sniffAudio(bytes(0x00, 0x00, 0x00, 0x20) + "ftypM4A ".toByteArray()))
        assertNull(sniffAudio(bytes(0xFF, 0x1B)))
        assertNull(sniffAudio("RIFF".toByteArray() + ByteArray(8)))
    }

    @Test
    fun `each format has the extension its files are saved with`() {
        assertEquals(listOf("png", "jpg", "webp"), ImageFormat.entries.map(ImageFormat::extension))
        assertEquals(listOf("ttf", "otf"), FontFormat.entries.map(FontFormat::extension))
        assertEquals(listOf("ogg", "opus", "mp3", "m4a"), AudioFormat.entries.map(AudioFormat::extension))
    }

    // ── The sample server's files ───────────────────────────────────────────

    @Test
    fun `the sample server's media read as check_trivia_server py reads them`() {
        val media = File(apiDir(), "sample/v1/media")
        for ((path, expected) in SAMPLE_IMAGES) {
            assertEquals(path, expected, sniffImage(headOf(File(media, path))))
        }
        assertEquals(FontFormat.TrueType, sniffFont(headOf(File(media, "fonts/space-display.ttf"))))
        assertEquals(AudioFormat.OggVorbis, sniffAudio(headOf(File(media, "audio/sample-chime.ogg"))))
        assertNull(sniffImage(headOf(File(media, "audio/sample-chime.ogg"))))
    }

    private fun headOf(file: File): ByteArray = file.readBytes().let { it.copyOf(minOf(it.size, SNIFF_BYTES)) }

    private fun apiDir(): File = System.getProperty("trivia.apiDir")?.let(::File) ?: File(appModuleDir().parentFile, "api")

    private companion object {
        // What scripts/check_trivia_server.py's sniff_image printed for each file.
        val SAMPLE_IMAGES =
            mapOf(
                "movie-night/fish.png" to ImageHeader(ImageFormat.Png, 512, 512, true),
                "movie-night/cover.png" to ImageHeader(ImageFormat.Png, 960, 540, false),
                "movie-night/emoji/1f3ce.png" to ImageHeader(ImageFormat.Png, 512, 512, true),
                "space/mae-jemison-cutout.webp" to ImageHeader(ImageFormat.WebP, 480, 600, true),
                "space/neil-armstrong-cutout.png" to ImageHeader(ImageFormat.Png, 480, 600, true),
                "space/neil-armstrong-silhouette.png" to ImageHeader(ImageFormat.Png, 480, 600, true),
                "space/orbit-silhouette.png" to ImageHeader(ImageFormat.Png, 512, 512, true),
                "space/orbit-cutout.webp" to ImageHeader(ImageFormat.WebP, 512, 512, true),
                "space/sally-ride-original.jpg" to ImageHeader(ImageFormat.Jpeg, 768, 960, false),
                "themes/sample-space/starfield.png" to ImageHeader(ImageFormat.Png, 1920, 1080, false),
                "themes/sample-space/star.png" to ImageHeader(ImageFormat.Png, 128, 128, true),
            )
    }
}

private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

private fun bigEndian(
    value: Long,
    count: Int,
): ByteArray = ByteArray(count) { index -> (value shr (8 * (count - 1 - index))).toByte() }

private fun littleEndian(
    value: Long,
    count: Int,
): ByteArray = ByteArray(count) { index -> (value shr (8 * index)).toByte() }

// A PNG: signature, IHDR (width, height, bit depth 8, the colour type), then chunks of the given sizes.
private fun png(
    width: Int,
    height: Int,
    colourType: Int,
    chunks: List<Pair<String, Int>> = listOf("IDAT" to 20),
): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    val header = bigEndian(width.toLong() and 0xFFFFFFFFL, 4) + bigEndian(height.toLong(), 4) + bytes(8, colourType, 0, 0, 0)
    out.write(chunk("IHDR", header))
    for ((type, size) in chunks) out.write(chunk(type, ByteArray(size)))
    return out.toByteArray()
}

private fun chunk(
    type: String,
    data: ByteArray,
): ByteArray = bigEndian(data.size.toLong(), 4) + type.toByteArray() + data + ByteArray(4)

private fun jpeg(vararg parts: ByteArray): ByteArray = parts.fold(bytes(0xFF, 0xD8)) { all, part -> all + part }

// A marker segment of [length] bytes counting its own length field.
private fun segment(
    marker: Int,
    length: Int,
): ByteArray = bytes(0xFF, marker) + bigEndian(length.toLong(), 2) + ByteArray(length - 2)

private fun frame(
    marker: Int,
    width: Int,
    height: Int,
): ByteArray {
    val size = bigEndian(height.toLong(), 2) + bigEndian(width.toLong(), 2)
    return bytes(0xFF, marker) + bigEndian(17, 2) + bytes(8) + size + ByteArray(12)
}

private fun riff(
    chunk: String,
    body: ByteArray,
): ByteArray = "RIFF".toByteArray() + littleEndian(100, 4) + "WEBP".toByteArray() + chunk.toByteArray() + littleEndian(80, 4) + body

private fun webpLossy(
    width: Int,
    height: Int,
): ByteArray = riff("VP8 ", bytes(0x10, 0x02, 0x00, 0x9D, 0x01, 0x2A) + littleEndian(width.toLong(), 2) + littleEndian(height.toLong(), 2))

private fun webpLossless(
    width: Int,
    height: Int,
    alpha: Boolean,
): ByteArray {
    val bits = (width - 1).toLong() or ((height - 1).toLong() shl 14) or ((if (alpha) 1L else 0L) shl 28)
    return riff("VP8L", bytes(0x2F) + littleEndian(bits, 4) + ByteArray(8))
}

private fun webpExtended(
    width: Int,
    height: Int,
    flags: Int,
): ByteArray = riff("VP8X", bytes(flags, 0, 0, 0) + littleEndian((width - 1).toLong(), 3) + littleEndian((height - 1).toLong(), 3))

// An Ogg page with [header] at byte [at].
private fun ogg(
    header: ByteArray,
    at: Int,
): ByteArray = "OggS".toByteArray() + ByteArray(at - 4) + header + ByteArray(16)
