// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.content.isValidScramble
import com.tinkernorth.trivia.core.content.titleWords
import java.util.Collections

/**
 * The tiles of a mixed-up title, word by word (docs/api.md, mixed_up_title). The pack's own
 * [scrambled] tiles are used when they are a fair mix of [title]. Otherwise each word's letters trade
 * places among its letter positions only, digits and punctuation staying put, in a shuffle seeded by
 * the question [id] and the word's place, so a resumed show and every device show the same tiles. A
 * word with fewer than two different letters stays as it is; every other word comes out changed.
 */
fun mixedUpWords(
    id: String,
    title: String,
    scrambled: String?,
): List<String> {
    if (scrambled != null && isValidScramble(title, scrambled)) return titleWords(scrambled)
    return titleWords(title).mapIndexed { wordIndex, word -> mixWord(word, fnv1a64("$id:$wordIndex")) }
}

/** 64-bit FNV-1a of [text]'s UTF-8 bytes. */
internal fun fnv1a64(text: String): ULong {
    var hash = FNV_OFFSET_BASIS
    for (byte in text.encodeToByteArray()) {
        hash = (hash xor byte.toUByte().toULong()) * FNV_PRIME
    }
    return hash
}

/** SplitMix64 (Steele, Lea and Flood, 2014): a 64-bit state that gives the same numbers on every device. */
internal class SplitMix64(
    private var state: ULong,
) {
    fun next(): ULong {
        state += GOLDEN_GAMMA
        var mixed = state
        mixed = (mixed xor (mixed shr 30)) * MIX_MULTIPLIER_1
        mixed = (mixed xor (mixed shr 27)) * MIX_MULTIPLIER_2
        return mixed xor (mixed shr 31)
    }

    // A remainder carries a bias far too small to see in a title, and the same one everywhere.
    fun nextBelow(bound: Int): Int = (next() % bound.toULong()).toInt()
}

// Shuffles until the word changes. Shuffles that keep giving the word back (two letters have an even
// chance of it) end in turning the letters one place, which changes any run of two different letters.
private fun mixWord(
    word: String,
    seed: ULong,
): String {
    val codePoints = word.codePoints().toArray()
    val letterPositions = codePoints.indices.filter { Character.isLetter(codePoints[it]) }
    val letters = letterPositions.map { codePoints[it] }
    if (letters.distinct().size < 2) return word
    val random = SplitMix64(seed)
    val shuffles = generateSequence { shuffled(letters, random) }.take(MAX_SHUFFLES)
    val mixed = shuffles.firstOrNull { it != letters } ?: (letters.drop(1) + letters.first())
    letterPositions.forEachIndexed { order, position -> codePoints[position] = mixed[order] }
    return String(codePoints, 0, codePoints.size)
}

// Fisher-Yates from the last tile down.
private fun shuffled(
    letters: List<Int>,
    random: SplitMix64,
): List<Int> {
    val tiles = letters.toMutableList()
    for (index in tiles.lastIndex downTo 1) {
        Collections.swap(tiles, index, random.nextBelow(index + 1))
    }
    return tiles
}

private const val MAX_SHUFFLES = 16

private const val FNV_OFFSET_BASIS = 0xcbf29ce484222325UL
private const val FNV_PRIME = 0x100000001b3UL

private const val GOLDEN_GAMMA = 0x9E3779B97F4A7C15UL
private const val MIX_MULTIPLIER_1 = 0xBF58476D1CE4E5B9UL
private const val MIX_MULTIPLIER_2 = 0x94D049BB133111EBUL
