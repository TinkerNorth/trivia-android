// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import java.math.BigDecimal

internal data class ContractDecimal(
    val value: BigDecimal,
    val whole: Boolean,
)

// Comparing to a small integral limit must retain a nonzero digit even when it lies many places
// beyond Double precision. Read the whole mantissa once, and bound the coefficient built by BigDecimal.
internal fun contractDecimal(literal: String): ContractDecimal {
    val powerAt = literal.indexOf('e', ignoreCase = true).takeIf { it >= 0 } ?: literal.length
    val negative = literal.startsWith('-')
    val mantissa = literal.substring(if (negative) 1 else 0, powerAt)
    val integerPlaces = mantissa.indexOf('.').takeIf { it >= 0 } ?: mantissa.length
    val digits = mantissa.replace(".", "")
    val first = digits.indexOfFirst { it != '0' }
    if (first < 0) return ContractDecimal(BigDecimal.ZERO, true)
    val last = digits.indexOfLast { it != '0' }
    val point = integerPlaces + decimalPower(literal, powerAt)
    val coefficient =
        if (last - first >= KEPT_DIGITS) {
            digits.substring(first, first + KEPT_DIGITS) + "1"
        } else {
            digits.substring(first, last + 1)
        }
    val order = (point - first - 1).coerceIn(-MAX_DECIMAL_ORDER, MAX_DECIMAL_ORDER)
    val value = BigDecimal(coefficient).scaleByPowerOfTen(order - coefficient.length + 1)
    return ContractDecimal(if (negative) value.negate() else value, last < point)
}

private fun decimalPower(
    literal: String,
    powerAt: Int,
): Int {
    if (powerAt == literal.length) return 0
    val exponent = literal.substring(powerAt + 1)
    val bound = literal.length + MAX_DECIMAL_ORDER
    return exponent.toIntOrNull()?.coerceIn(-bound, bound) ?: if (exponent.startsWith('-')) -bound else bound
}

// More than the digits needed to distinguish any two adjacent finite binary64 values, including
// a rounding midpoint at the smallest subnormal. A discarded nonzero tail is retained as one digit.
private const val KEPT_DIGITS = 1100
private const val MAX_DECIMAL_ORDER = 400
