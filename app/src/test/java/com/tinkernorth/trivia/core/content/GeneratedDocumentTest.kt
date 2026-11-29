// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.net.MAX_JSON_DEPTH
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GeneratedDocumentTest {
    @Test
    fun `RFC 8259 number tokens retain their spelling and type`() {
        val tokens = listOf("1.0", "1e2", "-0", "20.50", "-2.5e+3", "0E-0")
        val numbers = checkNotNull(readStrictJson(tokens.joinToString(prefix = "[", postfix = "]"))).jsonArray
        assertEquals(tokens, numbers.map { it.jsonPrimitive.content })
        assertFalse(numbers.any { it.jsonPrimitive.isString })
        listOf("-01", "1e-", "1e+", "Infinity", "NaN").forEach { assertNull(it, readStrictJson(it)) }
        assertEquals(JsonPrimitive("NaN"), readStrictJson("\"NaN\""))
    }

    @Test
    fun `escaped characters and equivalent member names decode independently`() {
        val escaped = listOf("\"", "\\", "/", "b", "f", "n", "r", "t", "u00e9", "uDC00")
        val expected = listOf(34, 92, 47, 8, 12, 10, 13, 9, 0xE9, 0xDC00).map { JsonPrimitive(Char(it).toString()) }
        val input = escaped.joinToString(prefix = "[", postfix = "]") { "\"\\$it\"" }
        assertEquals(JsonArray(expected), readStrictJson(input))
        assertEquals(readStrictJson("\"🎬\""), readStrictJson("\"\\uD83C\\uDFAC\""))
        assertEquals(readStrictJson("""{"a":2}"""), readStrictJson("{\"a\":1,\"\\u0061\":2}"))
    }

    @Test
    fun `every raw control needs an escape inside a string`() {
        for (code in 0..31) {
            assertNull("raw control $code", readStrictJson("\"${Char(code)}\""))
            val escape = code.toString(16).padStart(4, '0')
            assertEquals("escaped control $code", JsonPrimitive(Char(code).toString()), readStrictJson("\"\\u$escape\""))
        }
        assertEquals(JsonPrimitive(Char(127).toString()), readStrictJson("\"${Char(127)}\""))
        assertEquals(JsonObject(emptyMap()), readStrictJson(" \t\r\n{} \t\r\n"))
        listOf("{}{ }", " \t\r\n", "{}${Char(0xA0)}").forEach { assertNull(it, readStrictJson(it)) }
    }

    @Test(timeout = 15_000)
    fun `generated values decode to the same tree as kotlinx serialization`() {
        for (seed in SEEDS) {
            val random = Random(seed)
            repeat(150) { index ->
                val value = random.value(4)
                val encoded = Json.encodeToString(JsonElement.serializer(), value)
                assertEquals("seed=$seed case=$index input=$encoded", Json.parseToJsonElement(encoded), readStrictJson(encoded))
                val catalog = catalogWithExtension(encoded)
                assertTrue("seed=$seed case=$index", parseCatalogText(catalog) is Parsed.Ok)
            }
        }
        val wide = JsonArray(List(2_048) { JsonPrimitive(it) })
        assertEquals(wide, readStrictJson(wide.toString()))
        assertTrue(parseCatalogText(catalogWithExtension(wide.toString())) is Parsed.Ok)
    }

    @Test(timeout = 15_000)
    fun `bounded mutations of generated catalog documents are always rejected as not json`() {
        for (seed in SEEDS) {
            val random = Random(seed)
            repeat(50) { index ->
                val extension = random.value(3).toString()
                val catalog = catalogWithExtension(extension)
                val label = "seed=$seed case=$index"
                assertTrue(label, parseCatalogText(catalog) is Parsed.Ok)
                // A proper prefix of this outer object always loses its closing brace.
                assertEquals("truncated $label", NOT_JSON, parseCatalogText(catalog.take(random.nextInt(catalog.length))))
                val markerIndex = catalog.indexOf(MARKER) + random.nextInt(MARKER.length)
                val control = Char(random.nextInt(32))
                val inserted = catalog.replaceRange(markerIndex, markerIndex, control.toString())
                assertEquals("control $label", NOT_JSON, parseCatalogText(inserted))
                // The marker precedes any non-ASCII text. Flipping the high bit leaves an invalid UTF-8 byte sequence there.
                val bytes = catalog.encodeToByteArray()
                bytes[markerIndex] = (bytes[markerIndex].toInt() xor 0x80).toByte()
                assertEquals("byte flip $label", NOT_JSON, parseCatalogBytes(bytes))
                val levels = MAX_JSON_DEPTH + random.nextInt(1, 5)
                val deepened = "[".repeat(levels) + extension + "]".repeat(levels)
                assertEquals("depth $label", NOT_JSON, parseCatalogText(catalogWithExtension(deepened)))
            }
        }
    }

    @Test(timeout = 15_000)
    fun `catalog depth counts the root and every kind of nested container`() {
        val shapes = listOf(listOf("["), listOf("{\"k\":"), listOf("[", "{\"k\":"))
        for (shape in shapes) {
            for (depth in MAX_JSON_DEPTH - 1..MAX_JSON_DEPTH + 1) {
                val openings = List(depth - 1) { shape[it % shape.size] }
                val closings = openings.asReversed().joinToString("") { if (it == "[") "]" else "}" }
                val parsed = parseCatalogText(catalogWithExtension(openings.joinToString("") + "0" + closings))
                val label = "shape=$shape depth=$depth"
                if (depth > MAX_JSON_DEPTH) assertEquals(label, NOT_JSON, parsed) else assertTrue(label, parsed is Parsed.Ok)
            }
        }
    }

    private fun parseCatalogBytes(bytes: ByteArray): Parsed<Catalog> = parseCatalog(bytes, CATALOG_URL, APP_VERSION, APP_JSON, false)

    private fun catalogWithExtension(value: String): String = """{"schemaVersion":1,"marker":"$MARKER","packs":[],"extension":$value}"""

    private fun Random.value(remainingDepth: Int): JsonElement =
        when (nextInt(if (remainingDepth == 0) 6 else 8)) {
            0 -> JsonNull
            1 -> JsonPrimitive(nextBoolean())
            2 -> JsonPrimitive(nextInt())
            3 -> JsonPrimitive(nextLong())
            4 -> JsonPrimitive(nextDouble(-1.0e20, 1.0e20))
            5 -> JsonPrimitive(randomString())
            6 -> JsonArray(List(nextInt(5)) { value(remainingDepth - 1) })
            else -> JsonObject((0 until nextInt(5)).associate { randomString() to value(remainingDepth - 1) })
        }

    private fun Random.randomString(): String = List(nextInt(10)) { STRING_PIECES.random(this) }.joinToString("")

    private companion object {
        val SEEDS = listOf(8259, 3986, 20261129)
        val STRING_PIECES = listOf("ab", "Z", " ", "\n", "\t", "\"", "\\", "/", "è", "🎬", Char(0).toString())
        const val MARKER = "ABCDEFGH"
        val NOT_JSON = Parsed.Rejected(RejectReason.NotJson)
    }
}
