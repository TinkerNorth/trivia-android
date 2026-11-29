// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class JsonValuesTest {
    private fun literal(text: String): JsonElement = checkNotNull(readStrictJson(text))

    @Test
    fun `numbers compare by value, not by how they are written`() {
        assertEquals(0, literal("1.0").numberOrNull()?.compareTo(BigDecimal.ONE))
        assertEquals(0, literal("10e-1").numberOrNull()?.compareTo(BigDecimal.ONE))
        assertEquals(BigDecimal.ONE, literal("1.0").wholeNumberOrNull()?.stripTrailingZeros())
        assertNull(literal("1.5").wholeNumberOrNull())
        assertNull(literal("1.0000000000000000001").wholeNumberOrNull())
    }

    @Test
    fun `text, booleans and null are not numbers`() {
        assertNull(JsonPrimitive("1").numberOrNull())
        assertNull(literal("true").numberOrNull())
        assertNull(JsonNull.numberOrNull())
        assertNull(null.numberOrNull())
    }

    @Test
    fun `numbers too long or too large for exact reading still compare sensibly`() {
        assertTrue(checkNotNull(literal("1" + "0".repeat(100_000)).numberOrNull()) > BigDecimal(Int.MAX_VALUE))
        assertTrue(checkNotNull(literal("1e9999999999").numberOrNull()) > BigDecimal(Int.MAX_VALUE))
        assertEquals(1, literal("1e-9999999999").numberOrNull()?.signum())
        assertEquals(Int.MAX_VALUE, BigDecimal("1e400").toSaturatedInt())
        assertEquals(Double.MAX_VALUE, BigDecimal("1e400").toFiniteDouble(), 0.0)
    }

    @Test
    fun `distant nonzero digits preserve range and whole number decisions`() {
        val zeros = "0".repeat(10_000)
        assertTrue(checkNotNull(literal("1.${zeros}1").numberOrNull()) > BigDecimal.ONE)
        assertNull(literal("1.${zeros}1").wholeNumberOrNull())
        assertNull(literal("1$zeros.01").wholeNumberOrNull())
        assertNull(literal("1e-9999999999").wholeNumberOrNull())
        assertEquals(0, checkNotNull(literal("1${zeros}e-10000").wholeNumberOrNull()).compareTo(BigDecimal.ONE))
        assertEquals(0, checkNotNull(literal("0e9999999999").wholeNumberOrNull()).signum())
        assertEquals(Int.MAX_VALUE, checkNotNull(literal("9".repeat(10_000)).wholeNumberOrNull()).toSaturatedInt())
    }

    @Test
    fun `only json literals are booleans`() {
        assertEquals(true, literal("true").literalBooleanOrNull())
        assertEquals(false, literal("false").literalBooleanOrNull())
        assertNull(JsonPrimitive("true").literalBooleanOrNull())
        assertNull(literal("1").literalBooleanOrNull())
    }

    @Test
    fun `lengths count code points and shortening never splits one`() {
        val clapper = "🎬"
        assertEquals(3, "a${clapper}b".codePointLength())
        assertEquals("ab", "ab".shortenedTo(2))
        assertEquals("a$clapper…", "a${clapper}bc".shortenedTo(3))
    }
}
