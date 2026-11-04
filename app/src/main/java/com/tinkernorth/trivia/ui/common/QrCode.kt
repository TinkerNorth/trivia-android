// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.google.zxing.qrcode.encoder.QRCode
import kotlin.math.max

/** The modules of a QR code, [size] by [size], without its quiet zone. */
class QrModules(
    val size: Int,
    private val dark: BooleanArray,
) {
    fun isDark(
        x: Int,
        y: Int,
    ): Boolean = dark[y * size + x]
}

/**
 * [text] as a QR code, with medium error correction: a code on a TV across the room is read through glare
 * and at an angle, and a web address still fits a small, quick-to-scan code.
 *
 * The encoder picks the mask that scores best by the QR standard's rules, yet now and then that mask
 * leaves a shape in the data that a scanner takes for one of the three corner squares, and the scanner
 * then finds no code at all (one of the app's own addresses did this). So the code is read back the way a
 * scanner reads it, and when it does not read, the next mask that does is used instead.
 */
fun qrModulesOf(text: String): QrModules {
    val preferred = Encoder.encode(text, ERROR_CORRECTION)
    val others = (0 until MASK_PATTERNS).asSequence().filter { it != preferred.maskPattern }.map { codeWithMask(text, it) }
    val readable = (sequenceOf(preferred) + others).map(::modulesOf).firstOrNull { readsBack(it, text) }
    return readable ?: modulesOf(preferred)
}

/** Where a QR code sits in a square: whole pixels per module, and the offset of its first module. */
data class QrPlacement(
    val modulePx: Int,
    val offsetPx: Int,
)

/**
 * How a code [modules] wide sits in a square [sidePx] wide: as many whole pixels per module as leave room
 * for a quiet zone of QR_QUIET_ZONE_MODULES on every side, centred, so every module has the same sharp
 * edges and the light margin a scanner needs is never cut.
 */
fun qrPlacementOf(
    sidePx: Int,
    modules: Int,
): QrPlacement {
    val modulePx = max(1, sidePx / (modules + 2 * QR_QUIET_ZONE_MODULES))
    return QrPlacement(modulePx, offsetPx = (sidePx - modules * modulePx) / 2)
}

/**
 * [modules] drawn as QrCodeView draws them, [modulePx] pixels a module, into a square just big enough
 * for the code and its quiet zone: opaque black and white pixels, row by row, and the square's side.
 */
fun qrPixelsOf(
    modules: QrModules,
    modulePx: Int,
): Pair<IntArray, Int> {
    val side = (modules.size + 2 * QR_QUIET_ZONE_MODULES) * modulePx
    val placement = qrPlacementOf(side, modules.size)
    val pixels =
        IntArray(side * side) { index ->
            val x = (index % side - placement.offsetPx).floorDiv(placement.modulePx)
            val y = (index / side - placement.offsetPx).floorDiv(placement.modulePx)
            val inCode = x in 0 until modules.size && y in 0 until modules.size
            if (inCode && modules.isDark(x, y)) OPAQUE_BLACK else OPAQUE_WHITE
        }
    return pixels to side
}

/** The light margin around a QR code, in modules, that the QR standard asks for. */
const val QR_QUIET_ZONE_MODULES = 4

private fun codeWithMask(
    text: String,
    mask: Int,
): QRCode = Encoder.encode(text, ERROR_CORRECTION, mapOf(EncodeHintType.QR_MASK_PATTERN to mask))

private fun modulesOf(code: QRCode): QrModules {
    val matrix = code.matrix
    val size = matrix.width
    return QrModules(size, BooleanArray(size * size) { matrix.get(it % size, it / size) == DARK })
}

// Whether a scanner's detector finds the code and reads [text] from it.
private fun readsBack(
    modules: QrModules,
    text: String,
): Boolean {
    val (pixels, side) = qrPixelsOf(modules, READ_BACK_MODULE_PX)
    val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))
    return try {
        QRCodeReader().decode(bitmap).text == text
    } catch (_: ReaderException) {
        false
    }
}

private val ERROR_CORRECTION = ErrorCorrectionLevel.M
private const val MASK_PATTERNS = 8
private const val READ_BACK_MODULE_PX = 6
private const val DARK: Byte = 1
private const val OPAQUE_BLACK = 0xFF000000.toInt()
private const val OPAQUE_WHITE = 0xFFFFFFFF.toInt()
