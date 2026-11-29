// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

// JSON values judged the way the contract does (docs/api.md, Documents): null is the same as absent,
// numbers compare by value (30.0 is the whole number 30), and text, numbers and booleans never stand
// in for one another ("true" is not true, "30" is not 30). Lengths count Unicode code points.

/** Absent, or `null`, which the contract treats the same. */
internal fun JsonElement?.isAbsent(): Boolean = this == null || this is JsonNull

/** The text of a JSON string, or null for anything else. */
internal fun JsonElement?.textOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** `true` or `false` written as a JSON literal, or null for anything else, including the strings "true" and "false". */
internal fun JsonElement?.literalBooleanOrNull(): Boolean? =
    when ((this as? JsonPrimitive)?.takeUnless { it.isString }?.content) {
        "true" -> true
        "false" -> false
        else -> null
    }

/** A bounded decimal that preserves comparisons with the contract's limits. */
internal fun JsonElement?.numberOrNull(): BigDecimal? = decimalOrNull()?.value

/** Whole numbers are identified from the original digits, before rounding for storage. */
internal fun JsonElement?.wholeNumberOrNull(): BigDecimal? = decimalOrNull()?.takeIf { it.whole }?.value

private fun JsonElement?.decimalOrNull(): ContractDecimal? {
    val primitive = this as? JsonPrimitive ?: return null
    val literal = primitive.content
    if (primitive.isString || literal.firstOrNull() !in NUMBER_STARTS) return null
    return contractDecimal(literal)
}

/** The value as an Int, saturating at the ends of its range: every limit in the contract is far inside it. */
internal fun BigDecimal.toSaturatedInt(): Int =
    when {
        this > INT_MAX -> Int.MAX_VALUE
        this < INT_MIN -> Int.MIN_VALUE
        else -> toInt()
    }

/** The value as a finite Double, saturating at the ends of its range. */
internal fun BigDecimal.toFiniteDouble(): Double = toDouble().coerceIn(-Double.MAX_VALUE, Double.MAX_VALUE)

/** The length in Unicode code points, as JSON Schema's maxLength counts: an emoji is one, a flag two. */
internal fun String.codePointLength(): Int = codePointCount(0, length)

/** The text cut to [limit] code points when it is longer: the first limit - 1 and an ellipsis. */
internal fun String.shortenedTo(limit: Int): String =
    if (codePointLength() <= limit) this else substring(0, offsetByCodePoints(0, limit - 1)) + ELLIPSIS

private const val ELLIPSIS = "…"
private val NUMBER_STARTS = ('0'..'9').toSet() + '-'
private val INT_MAX = BigDecimal(Int.MAX_VALUE)
private val INT_MIN = BigDecimal(Int.MIN_VALUE)
