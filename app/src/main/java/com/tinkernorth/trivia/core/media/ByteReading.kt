// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.media

// Reading the fixed fields of a file's first bytes, which the sniffers walk by offset.

internal fun ByteArray.unsigned(index: Int): Int = this[index].toInt() and BYTE_MASK

internal fun ByteArray.bigEndian(
    from: Int,
    count: Int,
): Long = (0 until count).fold(0L) { value, index -> (value shl 8) or unsigned(from + index).toLong() }

internal fun ByteArray.littleEndian(
    from: Int,
    count: Int,
): Long = (count - 1 downTo 0).fold(0L) { value, index -> (value shl 8) or unsigned(from + index).toLong() }

internal fun ByteArray.startsWith(prefix: ByteArray): Boolean = matchesAt(0, prefix)

internal fun ByteArray.matchesAt(
    offset: Int,
    expected: ByteArray,
): Boolean = offset >= 0 && offset + expected.size <= size && expected.indices.all { this[offset + it] == expected[it] }

internal fun ByteArray.containsBytes(needle: ByteArray): Boolean = (0..size - needle.size).any { matchesAt(it, needle) }

internal fun Long.toSaturatedInt(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

internal fun bytesOf(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

private const val BYTE_MASK = 0xFF
