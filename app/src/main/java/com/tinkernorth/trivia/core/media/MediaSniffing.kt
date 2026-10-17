// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.media

// Media are recognised from their first bytes, never from a file name or a Content-Type (docs/api.md,
// Responses). These are the rules scripts/check_trivia_server.py applies to the same first bytes, so
// the checker and the app agree on which files count as missing.

/** How many of a file's first bytes the sniffers read. */
const val SNIFF_BYTES = 256 * 1024

enum class ImageFormat(
    val extension: String,
) {
    Png("png"),
    Jpeg("jpg"),
    WebP("webp"),
}

/** What an image's first bytes say: its format, its size and whether it has transparency. */
data class ImageHeader(
    val format: ImageFormat,
    val widthPx: Int,
    val heightPx: Int,
    val hasAlpha: Boolean,
)

enum class FontFormat(
    val extension: String,
) {
    TrueType("ttf"),
    OpenType("otf"),
}

enum class AudioFormat(
    val extension: String,
) {
    OggVorbis("ogg"),
    OggOpus("opus"),
    Mp3("mp3"),
    M4a("m4a"),
}

/** The PNG, JPEG or WebP image [head] starts, or null for anything else (or too little of it). */
fun sniffImage(head: ByteArray): ImageHeader? =
    when {
        head.startsWith(PNG_SIGNATURE) && head.size >= PNG_HEADER_BYTES -> pngHeader(head)
        head.startsWith(JPEG_SIGNATURE) -> jpegHeader(head)
        head.startsWith(RIFF) && head.matchesAt(WEBP_OFFSET, WEBP) && head.size >= WEBP_HEADER_BYTES -> webpHeader(head)
        else -> null
    }

/** The font format [head] starts: TrueType (`00 01 00 00` or `true`) or OpenType (`OTTO`). */
fun sniffFont(head: ByteArray): FontFormat? =
    when {
        head.startsWith(TRUETYPE_VERSION) || head.startsWith(TRUETYPE_APPLE) -> FontFormat.TrueType
        head.startsWith(OPENTYPE_CFF) -> FontFormat.OpenType
        else -> null
    }

/** The audio format [head] starts: Ogg Vorbis, Ogg Opus, MP3 or AAC in M4A. */
fun sniffAudio(head: ByteArray): AudioFormat? {
    if (head.startsWith(OGG)) {
        val pages = head.copyOf(minOf(head.size, OGG_PROBE_BYTES))
        return when {
            pages.containsBytes(VORBIS_HEADER) -> AudioFormat.OggVorbis
            pages.containsBytes(OPUS_HEADER) -> AudioFormat.OggOpus
            else -> null
        }
    }
    val hasFrameSync = head.size > 1 && head.unsigned(0) == FRAME_SYNC_FIRST && head.unsigned(1) and FRAME_SYNC_MASK == FRAME_SYNC_MASK
    return when {
        head.startsWith(ID3) || hasFrameSync -> AudioFormat.Mp3
        head.matchesAt(FTYP_OFFSET, FTYP) -> AudioFormat.M4a
        else -> null
    }
}

// The IHDR chunk gives the size; colour types 4 and 6 carry alpha, and any other gets it from a tRNS
// chunk before the image data.
private fun pngHeader(head: ByteArray): ImageHeader {
    var hasAlpha = head.unsigned(PNG_COLOUR_TYPE) in PNG_ALPHA_COLOUR_TYPES
    var offset = PNG_SIGNATURE.size.toLong()
    while (!hasAlpha && offset + CHUNK_HEAD_BYTES <= head.size) {
        val at = offset.toInt()
        val length = head.bigEndian(at, 4)
        if (head.matchesAt(at + 4, IDAT)) break
        hasAlpha = head.matchesAt(at + 4, TRNS)
        offset += CHUNK_OVERHEAD_BYTES + length
    }
    val width = head.bigEndian(PNG_WIDTH, 4).toSaturatedInt()
    val height = head.bigEndian(PNG_HEIGHT, 4).toSaturatedInt()
    return ImageHeader(ImageFormat.Png, width, height, hasAlpha)
}

// Walks the segments to the first start-of-frame marker, which holds the size. JPEG has no alpha.
private fun jpegHeader(head: ByteArray): ImageHeader? {
    var offset = 2L
    while (offset + JPEG_FRAME_BYTES <= head.size) {
        val at = offset.toInt()
        if (head.unsigned(at) != MARKER_PREFIX) {
            offset += 1
            continue
        }
        val marker = head.unsigned(at + 1)
        when {
            marker == MARKER_PREFIX -> offset += 1
            marker == MARKER_TEM || marker in MARKERS_WITHOUT_LENGTH -> offset += 2
            marker in START_OF_FRAME_MARKERS -> {
                val height = head.bigEndian(at + 5, 2).toInt()
                val width = head.bigEndian(at + 7, 2).toInt()
                return ImageHeader(ImageFormat.Jpeg, width, height, hasAlpha = false)
            }
            marker == MARKER_START_OF_SCAN -> return null
            else -> offset += 2 + head.bigEndian(at + 2, 2)
        }
    }
    return null
}

private fun webpHeader(head: ByteArray): ImageHeader? =
    when {
        head.matchesAt(WEBP_CHUNK, VP8) && head.matchesAt(VP8_START_CODE_AT, VP8_START_CODE) -> {
            val width = head.littleEndian(VP8_WIDTH, 2).toInt() and FOURTEEN_BITS
            val height = head.littleEndian(VP8_HEIGHT, 2).toInt() and FOURTEEN_BITS
            ImageHeader(ImageFormat.WebP, width, height, hasAlpha = false)
        }
        head.matchesAt(WEBP_CHUNK, VP8L) && head.unsigned(VP8L_SIGNATURE_AT) == VP8L_SIGNATURE -> {
            val bits = head.littleEndian(VP8L_BITS, 4)
            val width = (bits and FOURTEEN_BITS.toLong()).toInt() + 1
            val height = ((bits shr 14) and FOURTEEN_BITS.toLong()).toInt() + 1
            ImageHeader(ImageFormat.WebP, width, height, hasAlpha = (bits shr VP8L_ALPHA_BIT) and 1L == 1L)
        }
        head.matchesAt(WEBP_CHUNK, VP8X) -> {
            val width = head.littleEndian(VP8X_WIDTH, 3).toInt() + 1
            val height = head.littleEndian(VP8X_HEIGHT, 3).toInt() + 1
            ImageHeader(ImageFormat.WebP, width, height, hasAlpha = head.unsigned(VP8X_FLAGS) and VP8X_ALPHA_FLAG != 0)
        }
        else -> null
    }

private const val FOURTEEN_BITS = 0x3FFF

private val PNG_SIGNATURE = bytesOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private const val PNG_HEADER_BYTES = 26
private const val PNG_WIDTH = 16
private const val PNG_HEIGHT = 20
private const val PNG_COLOUR_TYPE = 25
private val PNG_ALPHA_COLOUR_TYPES = setOf(4, 6)
private const val CHUNK_HEAD_BYTES = 8
private const val CHUNK_OVERHEAD_BYTES = 12
private val IDAT = "IDAT".toByteArray()
private val TRNS = "tRNS".toByteArray()

private val JPEG_SIGNATURE = bytesOf(0xFF, 0xD8, 0xFF)
private const val JPEG_FRAME_BYTES = 9
private const val MARKER_PREFIX = 0xFF
private const val MARKER_TEM = 0x01
private const val MARKER_START_OF_SCAN = 0xDA

// Restart markers, start and end of image: markers with no length after them.
private val MARKERS_WITHOUT_LENGTH = 0xD0..0xD9
private val START_OF_FRAME_MARKERS = setOf(0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF)

private val RIFF = "RIFF".toByteArray()
private val WEBP = "WEBP".toByteArray()
private const val WEBP_OFFSET = 8
private const val WEBP_HEADER_BYTES = 30
private const val WEBP_CHUNK = 12
private val VP8 = "VP8 ".toByteArray()
private val VP8L = "VP8L".toByteArray()
private val VP8X = "VP8X".toByteArray()
private const val VP8_START_CODE_AT = 23
private val VP8_START_CODE = bytesOf(0x9D, 0x01, 0x2A)
private const val VP8_WIDTH = 26
private const val VP8_HEIGHT = 28
private const val VP8L_SIGNATURE_AT = 20
private const val VP8L_SIGNATURE = 0x2F
private const val VP8L_BITS = 21
private const val VP8L_ALPHA_BIT = 28
private const val VP8X_FLAGS = 20
private const val VP8X_ALPHA_FLAG = 0x10
private const val VP8X_WIDTH = 24
private const val VP8X_HEIGHT = 27

private val TRUETYPE_VERSION = bytesOf(0x00, 0x01, 0x00, 0x00)
private val TRUETYPE_APPLE = "true".toByteArray()
private val OPENTYPE_CFF = "OTTO".toByteArray()

private val OGG = "OggS".toByteArray()
private const val OGG_PROBE_BYTES = 512
private val VORBIS_HEADER = bytesOf(0x01) + "vorbis".toByteArray()
private val OPUS_HEADER = "OpusHead".toByteArray()
private val ID3 = "ID3".toByteArray()
private const val FRAME_SYNC_FIRST = 0xFF
private const val FRAME_SYNC_MASK = 0xE0
private const val FTYP_OFFSET = 4
private val FTYP = "ftyp".toByteArray()
