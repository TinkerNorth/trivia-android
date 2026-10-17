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

/** The exact value of a JSON number, or null for anything else. */
internal fun JsonElement?.numberOrNull(): BigDecimal? {
    val primitive = this as? JsonPrimitive ?: return null
    val isNumber = !primitive.isString && primitive !is JsonNull && primitive.content.firstOrNull() in NUMBER_STARTS
    return if (isNumber) numberValue(primitive.content) else null
}

/** The value of a JSON number with no fractional part (`1.0` and `1e2` included), or null. */
internal fun JsonElement?.wholeNumberOrNull(): BigDecimal? =
    numberOrNull()?.takeIf {
        it.signum() == 0 ||
            it.stripTrailingZeros().scale() <= 0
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

// Long literals are read as doubles: BigDecimal parses a long run of digits in quadratic time, and no
// limit needs more precision than a double has. An exponent BigDecimal cannot hold saturates the same way.
private fun numberValue(literal: String): BigDecimal? {
    val exact = if (literal.length <= MAX_EXACT_LITERAL_LENGTH) literal.toBigDecimalOrNull() else null
    return exact ?: literal.toDoubleOrNull()?.let { BigDecimal(it.coerceIn(-Double.MAX_VALUE, Double.MAX_VALUE)) }
}

private const val ELLIPSIS = "…"
private const val MAX_EXACT_LITERAL_LENGTH = 64
private val NUMBER_STARTS = ('0'..'9').toSet() + '-'
private val INT_MAX = BigDecimal(Int.MAX_VALUE)
private val INT_MIN = BigDecimal(Int.MIN_VALUE)
