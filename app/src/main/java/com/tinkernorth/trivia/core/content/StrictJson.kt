// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.net.MAX_JSON_DEPTH
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

/**
 * [text] as a JSON value when it is JSON exactly as RFC 8259 defines it and nests at most
 * [MAX_JSON_DEPTH] arrays and objects deep; otherwise null. Numbers keep the text they were sent as.
 *
 * Json.parseToJsonElement is not used for documents from a server: it takes words that are not JSON
 * (NaN, abc, 01) as numbers and raw control characters inside strings, and it reads nested arrays
 * recursively, so a 2 MB document of brackets overflows the stack. This reader keeps its stack on the heap.
 */
internal fun readStrictJson(text: String): JsonElement? = StrictJsonReader(text).readDocument()

private class StrictJsonReader(
    private val text: String,
) {
    private var position = 0
    private val open = ArrayList<Container>()

    fun readDocument(): JsonElement? {
        while (true) {
            skipWhitespace()
            var value = readValueOrOpen() ?: return null
            if (value === OPENED) continue
            while (true) {
                val container = open.lastOrNull() ?: return value.takeIf { isAtEnd() }
                container.add(value)
                skipWhitespace()
                value = closeOrContinue(container) ?: return null
                if (value === CONTINUE) break
            }
        }
    }

    // A complete scalar or empty container; OPENED when a container with members was entered (its first
    // object key already read); null when the text is not JSON.
    private fun readValueOrOpen(): JsonElement? =
        when (peek()) {
            '{' -> openContainer(isObject = true)
            '[' -> openContainer(isObject = false)
            '"' -> readString()?.let(::JsonPrimitive)
            't' -> readWord("true", TRUE)
            'f' -> readWord("false", FALSE)
            'n' -> readWord("null", JsonNull)
            else -> readNumber()
        }

    private fun openContainer(isObject: Boolean): JsonElement? {
        if (open.size >= MAX_JSON_DEPTH) return null
        position++
        skipWhitespace()
        val closer = if (isObject) '}' else ']'
        if (peek() == closer) {
            position++
            return if (isObject) EMPTY_OBJECT else EMPTY_ARRAY
        }
        val container = Container(isObject)
        if (isObject && !readKey(container)) return null
        open += container
        return OPENED
    }

    // After a member: the container closes (its value is returned), or a comma leads to the next member.
    private fun closeOrContinue(container: Container): JsonElement? {
        val closer = if (container.isObject) '}' else ']'
        return when (peek()) {
            closer -> {
                position++
                open.removeAt(open.lastIndex)
                container.toElement()
            }
            ',' -> {
                position++
                skipWhitespace()
                CONTINUE.takeIf { !container.isObject || readKey(container) }
            }
            else -> null
        }
    }

    private fun readKey(container: Container): Boolean {
        val key = (if (peek() == '"') readString() else null) ?: return false
        skipWhitespace()
        if (peek() != ':') return false
        position++
        container.key = key
        return true
    }

    private fun readString(): String? {
        position++
        val builder = StringBuilder()
        while (position < text.length) {
            val character = text[position++]
            when {
                character == '"' -> return builder.toString()
                character == '\\' -> if (!readEscape(builder)) return null
                character < ' ' -> return null
                else -> builder.append(character)
            }
        }
        return null
    }

    private fun readEscape(builder: StringBuilder): Boolean {
        val escaped = ESCAPES[peek()]
        if (escaped != null) {
            position++
            builder.append(escaped)
            return true
        }
        val end = position + UNICODE_ESCAPE_LENGTH
        val hex = if (peek() == 'u' && end <= text.length) text.substring(position + 1, end) else ""
        if (hex.isEmpty() || !hex.all { it in HEX_DIGITS }) return false
        position = end
        builder.append(hex.toInt(HEX_RADIX).toChar())
        return true
    }

    private fun readWord(
        word: String,
        value: JsonElement,
    ): JsonElement? {
        if (!text.startsWith(word, position)) return null
        position += word.length
        return value
    }

    // -?(0|[1-9][0-9]*)(.[0-9]+)?([eE][+-]?[0-9]+)?, kept as the literal it was sent as.
    @OptIn(ExperimentalSerializationApi::class)
    private fun readNumber(): JsonElement? {
        val start = position
        if (peek() == '-') position++
        val hasInteger = if (peek() == '0') skipOne() else skipDigits()
        val hasFraction = peek() != '.' || (skipOne() && skipDigits())
        val hasExponent = peek() != 'e' && peek() != 'E' || (skipOne() && skipSign() && skipDigits())
        val isNumber = hasInteger && hasFraction && hasExponent
        return if (isNumber) JsonUnquotedLiteral(text.substring(start, position)) else null
    }

    private fun skipOne(): Boolean {
        position++
        return true
    }

    private fun skipSign(): Boolean {
        if (peek() == '+' || peek() == '-') position++
        return true
    }

    // At least one digit.
    private fun skipDigits(): Boolean {
        val start = position
        while (peek() in '0'..'9') position++
        return position > start
    }

    private fun skipWhitespace() {
        while (peek() in WHITESPACE) position++
    }

    private fun isAtEnd(): Boolean {
        skipWhitespace()
        return position == text.length
    }

    private fun peek(): Char = if (position < text.length) text[position] else END_OF_TEXT
}

// An array or object being read: its members so far, and for an object the key of the next one.
private class Container(
    val isObject: Boolean,
) {
    var key = ""
    private val items = ArrayList<JsonElement>()
    private val members = LinkedHashMap<String, JsonElement>()

    fun add(value: JsonElement) {
        if (isObject) members[key] = value else items += value
    }

    fun toElement(): JsonElement = if (isObject) JsonObject(members) else JsonArray(items)
}

// Markers, compared by identity, that no document can produce.
private val OPENED: JsonElement = JsonPrimitive("opened a container")
private val CONTINUE: JsonElement = JsonPrimitive("read the next member")

private val TRUE = JsonPrimitive(true)
private val FALSE = JsonPrimitive(false)
private val EMPTY_OBJECT = JsonObject(emptyMap())
private val EMPTY_ARRAY = JsonArray(emptyList())

// The NUL character stands for the end: NUL itself is never valid outside a string, and inside one it
// is a control character, which is refused there too.
private const val END_OF_TEXT = '\u0000'
private const val UNICODE_ESCAPE_LENGTH = 5
private const val HEX_RADIX = 16
private val HEX_DIGITS = ('0'..'9').toSet() + ('a'..'f') + ('A'..'F')
private val WHITESPACE = setOf(' ', '\t', '\n', '\r')
private val ESCAPES =
    mapOf(
        '"' to '"',
        '\\' to '\\',
        '/' to '/',
        'b' to '\b',
        'f' to '\u000C',
        'n' to '\n',
        'r' to '\r',
        't' to '\t',
    )
