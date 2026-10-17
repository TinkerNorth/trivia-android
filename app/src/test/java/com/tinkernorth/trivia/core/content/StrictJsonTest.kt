// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.net.MAX_JSON_DEPTH
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StrictJsonTest {
    @Test
    fun `every kind of json value is read`() {
        val read = readStrictJson(""" { "a" : [ 1 , -2.5e+3 , true , false , null , "x" , { } , [ ] ] } """)
        val values = read?.jsonObject?.getValue("a")?.jsonArray
        assertNotNull(values)
        assertEquals(JsonPrimitive(true), values?.get(2))
        assertEquals(JsonNull, values?.get(4))
        assertEquals(JsonPrimitive("x"), values?.get(5))
        assertEquals(JsonObject(emptyMap()), values?.get(6))
        assertEquals(JsonArray(emptyList()), values?.get(7))
    }

    @Test
    fun `numbers keep the text they were sent as`() {
        val numbers = readStrictJson("[1.0, 1e2, -0, 20.50]")?.jsonArray?.map { it.jsonPrimitive }
        assertEquals(listOf("1.0", "1e2", "-0", "20.50"), numbers?.map { it.content })
        assertTrue(numbers.orEmpty().none { it.isString })
    }

    @Test
    fun `escapes are decoded, lone surrogates included`() {
        val shortEscapes = listOf("\"", "\\", "/", "b", "f", "n", "r", "t").joinToString("") { BACKSLASH + it }
        val unicodeEscapes = listOf("00e9", "D83C", "dfac", "d800").joinToString("") { BACKSLASH + "u" + it }
        val text = readStrictJson("\"$shortEscapes$unicodeEscapes\"")?.jsonPrimitive?.content
        val decoded = listOf(0xE9, 0xD83C, 0xDFAC, 0xD800).map { Char(it) }.joinToString("")
        assertEquals("\"\\/\b\u000C\n\r\t$decoded", text)
    }

    @Test
    fun `a repeated key keeps the last value`() {
        assertEquals(
            "2",
            readStrictJson("""{"a": 1, "a": 2}""")
                ?.jsonObject
                ?.get("a")
                ?.jsonPrimitive
                ?.content,
        )
    }

    @Test
    fun `words and numbers outside the json grammar are refused`() {
        val notJson = listOf("abc", "NaN", "Infinity", "01", "+1", ".5", "1.", "-", "1e", "1e+", "tru", "True", "nul", "0x10", "1_000")
        notJson.forEach { literal -> assertNull(literal, readStrictJson("""{"a": $literal}""")) }
    }

    @Test
    fun `control characters inside a string are refused`() {
        listOf("\t", "\n", "\u0000", "\u001f").forEach { raw -> assertNull(raw, readStrictJson("{\"a\": \"x${raw}y\"}")) }
        assertNotNull(readStrictJson("{\"a\": \"x\u007fy\"}"))
    }

    @Test
    fun `broken syntax is refused`() {
        val broken =
            listOf(
                "",
                " ",
                """{"a": 1,}""",
                """[1,]""",
                """{"a": 1 /* note */}""",
                """{'a': 1}""",
                """{a: 1}""",
                """{"a" 1}""",
                """[1 2]""",
                """{"a": 1}}""",
                """{"a": 1} x""",
                BYTE_ORDER_MARK + """{"a": 1}""",
                """{"a": "unterminated}""",
                """{"a": "\x"}""",
                """{"a": "\u12G4"}""",
                """{"a": "\u12"}""",
                "{\"a\":\u000B1}",
                """[""",
                """{"a":""",
            )
        broken.forEach { text -> assertNull(text, readStrictJson(text)) }
    }

    @Test
    fun `nesting is allowed up to the limit and refused past it`() {
        assertNotNull(readStrictJson("[".repeat(MAX_JSON_DEPTH) + "]".repeat(MAX_JSON_DEPTH)))
        assertNull(readStrictJson("[".repeat(MAX_JSON_DEPTH + 1) + "]".repeat(MAX_JSON_DEPTH + 1)))
        assertNull(readStrictJson("{\"a\":".repeat(MAX_JSON_DEPTH + 1) + "1" + "}".repeat(MAX_JSON_DEPTH + 1)))
    }

    @Test
    fun `a document of a million brackets is refused without running out of stack`() {
        assertNull(readStrictJson("[".repeat(BRACKETS) + "]".repeat(BRACKETS)))
    }

    @Test
    fun `every contract document reads the same as with kotlinx serialization`() {
        val apiDir = File(appModuleDir().parentFile, "api")
        val documents =
            listOf(File(apiDir, "fixtures"), File(apiDir, "sample"))
                .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "json" }.toList() }
        assertTrue("too few documents were read", documents.size >= MIN_DOCUMENTS)
        documents.forEach { file ->
            val text = file.readText()
            val expected = runCatching { Json.parseToJsonElement(text) }.getOrNull()
            assertEquals(file.name, expected, readStrictJson(text))
        }
        assertFalse(documents.isEmpty())
    }
}

private const val BRACKETS = 1_000_000

// Built from code points and a backslash: the formatter turns escapes into the characters they stand
// for, so an escape in the source would test the characters, not the reading of escapes.
private const val BACKSLASH = "\\"
private val BYTE_ORDER_MARK = Char(0xFEFF).toString()
private const val MIN_DOCUMENTS = 55
