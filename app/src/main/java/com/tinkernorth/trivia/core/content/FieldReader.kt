// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.net.resolveUrl
import kotlinx.serialization.json.JsonElement

/**
 * Reads the optional fields of one item (docs/api.md, "Optional fields"): an invalid one takes its
 * default, an over-long text is shortened and an out-of-range number is clamped, and each such repair
 * is noted under its JSON Pointer. The notes join the document's report only if the item is kept.
 */
internal class FieldReader(
    private val baseUrl: String,
    private val allowCleartext: Boolean,
) {
    val defaulted = mutableListOf<String>()
    val clamped = mutableListOf<String>()
    val truncated = mutableListOf<String>()

    fun noteDefaulted(at: String) {
        defaulted += at
    }

    fun noteTruncated(at: String) {
        truncated += at
    }

    /** [item] resolved when it is usable URL text, noting nothing: for lists judged as a whole. */
    fun resolvedOrNull(item: JsonElement): String? = item.textOrNull()?.let { resolveUrl(it, baseUrl, allowCleartext) }

    /** An optional URL resolved against the document's final URL; null when absent or not usable. */
    fun url(
        value: String?,
        at: String,
    ): String? {
        if (value == null) return null
        val resolved = resolveUrl(value, baseUrl, allowCleartext)
        if (resolved == null) noteDefaulted(at)
        return resolved
    }

    /** The URL of a list item, which may be any JSON: anything but usable URL text is defaulted. */
    fun urlItem(
        item: JsonElement,
        at: String,
    ): String? {
        val resolved = resolvedOrNull(item)
        if (resolved == null) noteDefaulted(at)
        return resolved
    }

    /** Optional text, shortened to [limit] code points when longer. */
    fun text(
        value: String?,
        limit: Int,
        at: String,
    ): String? {
        if (value == null) return null
        if (value.codePointLength() > limit) truncated += at
        return value.shortenedTo(limit)
    }

    /** An optional value that must match [pattern] whole; any other is defaulted. */
    fun matching(
        value: String?,
        pattern: Regex,
        at: String,
    ): String? = parsed(value, at) { it.takeIf(pattern::matches) }

    /** An optional value read by [parse]; one that [parse] cannot read is defaulted. */
    fun <T : Any> parsed(
        value: String?,
        at: String,
        parse: (String) -> T?,
    ): T? {
        val result = value?.let(parse)
        if (value != null && result == null) noteDefaulted(at)
        return result
    }

    /** An optional whole number that must lie in [range]; any other is defaulted. */
    fun wholeNumberIn(
        value: Int?,
        range: IntRange,
        at: String,
    ): Int? {
        val isValid = value == null || value in range
        if (!isValid) noteDefaulted(at)
        return value.takeIf { isValid }
    }

    /** An optional slide duration: a whole number of seconds from 5 to 300, else defaulted. */
    fun seconds(
        value: Int?,
        at: String,
    ): Int? = wholeNumberIn(value, MIN_SLIDE_SECONDS..MAX_SLIDE_SECONDS, at)

    /** An optional number clamped into [range]. */
    fun clamp(
        value: Double?,
        range: ClosedFloatingPointRange<Double>,
        at: String,
    ): Double? {
        if (value == null) return null
        if (value !in range) clamped += at
        return value.coerceIn(range)
    }
}
