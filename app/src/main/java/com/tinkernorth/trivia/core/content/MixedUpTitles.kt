// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

/** The words of a mixed-up title: runs of characters without a space (U+0020). */
fun titleWords(title: String): List<String> = title.split(' ').filter { it.isNotEmpty() }

/** How many characters of [title] take a tile: every code point but the spaces. */
internal fun tileCount(title: String): Int = title.codePointLength() - title.count { it == ' ' }

/**
 * Whether a pack's [scrambled] tiles are a fair mix of [title] (docs/api.md, mixed_up_title): the same
 * words, each with its non-letters in place and the same letters, in the same case, in another order,
 * and at least one word different from the title.
 */
fun isValidScramble(
    title: String,
    scrambled: String,
): Boolean {
    val plainWords = titleWords(title)
    val mixedWords = titleWords(scrambled)
    val sameWordCount = plainWords.size == mixedWords.size
    val everyWordIsAMix = sameWordCount && plainWords.zip(mixedWords).all { (plain, mixed) -> isMixOf(plain, mixed) }
    return everyWordIsAMix && plainWords != mixedWords
}

private fun isMixOf(
    plain: String,
    mixed: String,
): Boolean {
    val plainPoints = plain.codePoints().toArray()
    val mixedPoints = mixed.codePoints().toArray()
    val sameShape =
        plainPoints.size == mixedPoints.size &&
            plainPoints.indices.all { index -> keepsItsPlace(plainPoints[index], mixedPoints[index]) }
    return sameShape && lettersOf(plainPoints) == lettersOf(mixedPoints)
}

// A letter may trade places with another letter; anything else stays exactly where it is.
private fun keepsItsPlace(
    plain: Int,
    mixed: Int,
): Boolean {
    val plainIsLetter = Character.isLetter(plain)
    return plainIsLetter == Character.isLetter(mixed) && (plainIsLetter || plain == mixed)
}

private fun lettersOf(codePoints: IntArray): List<Int> = codePoints.filter(Character::isLetter).sorted()
