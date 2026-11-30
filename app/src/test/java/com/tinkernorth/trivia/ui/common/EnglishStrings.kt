// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.w3c.dom.Element
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's English strings, read from the strings files themselves and formatted the way Resources
 * formats them, so a mapper's words are checked as the host reads them rather than as resource ids.
 * Plurals follow English: "one" for 1, "other" for any other count.
 */
internal class EnglishStrings : StringLookup {
    private val strings = mutableMapOf<String, String>()
    private val plurals = mutableMapOf<String, Map<String, String>>()

    init {
        val values = File(appModuleDir(), "src/main/res/values")
        values
            .listFiles()
            .orEmpty()
            .filter { it.name.startsWith("strings") && it.extension == "xml" }
            .forEach(::read)
        check(strings.isNotEmpty()) { "no strings were read from $values" }
    }

    override val locale: Locale = Locale.ENGLISH

    override fun string(
        id: Int,
        vararg args: Any,
    ): String = String.format(locale, checkNotNull(strings[nameOf(R.string::class.java, id)]) { "no string $id" }, *args)

    override fun plural(
        id: Int,
        count: Int,
        vararg args: Any,
    ): String {
        val forms = checkNotNull(plurals[nameOf(R.plurals::class.java, id)]) { "no plurals $id" }
        val form = checkNotNull(forms[if (count == 1) "one" else "other"]) { "plurals $id has no form for $count" }
        return String.format(locale, form, *args)
    }

    override fun clockTime(epochMs: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(epochMs))

    override fun fileSize(bytes: Long): String = "${bytes / BYTES_PER_MEGABYTE} MB"

    private fun read(file: File) {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = document.documentElement
        root.children("string").forEach { strings[it.getAttribute("name")] = unescaped(it.textContent) }
        root.children("plurals").forEach { element ->
            plurals[element.getAttribute("name")] =
                element.children("item").associate { it.getAttribute("quantity") to unescaped(it.textContent) }
        }
    }

    private companion object {
        const val BYTES_PER_MEGABYTE = 1_000_000L
    }
}

private fun nameOf(
    type: Class<*>,
    id: Int,
): String = type.fields.first { it.getInt(null) == id }.name

private fun Element.children(tag: String): List<Element> {
    val nodes = getElementsByTagName(tag)
    return List(nodes.length) { nodes.item(it) as Element }
}

// Android drops the backslash of an escaped quote, reads \n as a new line and \uXXXX as that character.
private fun unescaped(text: String): String =
    UNICODE_ESCAPE
        .replace(text) { Char(it.groupValues[1].toInt(HEX)).toString() }
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .replace("\\n", "\n")

private val UNICODE_ESCAPE = Regex("""\\u([0-9A-Fa-f]{4})""")
private const val HEX = 16
