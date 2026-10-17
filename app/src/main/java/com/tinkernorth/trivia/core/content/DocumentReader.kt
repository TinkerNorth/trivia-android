// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.ParseReport
import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.SkippedItem
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One list item after its checks, before its id is compared with the items already kept. */
internal sealed interface ItemCheck<out T> {
    data class Passed<out T>(
        val value: T,
    ) : ItemCheck<T>

    data class Failed(
        val reason: SkipReason,
    ) : ItemCheck<Nothing>
}

/**
 * Reads the items of one document from a server, one at a time (docs/api.md, "Skipped items"), and
 * gathers the document's report. Relative URLs resolve against [baseUrl], the document's final URL.
 */
internal class DocumentReader(
    private val baseUrl: String,
    private val json: Json,
    private val allowCleartext: Boolean,
) {
    private val skipped = mutableListOf<SkippedItem>()
    private val defaulted = mutableListOf<String>()
    private val clamped = mutableListOf<String>()
    private val truncated = mutableListOf<String>()

    fun report(): ParseReport = ParseReport(skipped.toList(), defaulted.toList(), clamped.toList(), truncated.toList())

    fun fieldReader(): FieldReader = FieldReader(baseUrl, allowCleartext)

    /** Adds what reading a kept item, or the document's own fields, repaired to the report. */
    fun keep(fields: FieldReader) {
        defaulted += fields.defaulted
        clamped += fields.clamped
        truncated += fields.truncated
    }

    /**
     * [item] decoded as [deserializer]'s DTO once [screenFields] has left out the fields of the wrong
     * JSON type, noting them in [fields]. Only SerializationException and IllegalArgumentException mean
     * a document problem; screening leaves neither to happen, so null is a safety net, never the rule.
     */
    fun <T> screenAndDecode(
        item: JsonObject,
        deserializer: DeserializationStrategy<T>,
        at: String,
        fields: FieldReader,
    ): T? {
        val screened = screenFields(item, deserializer.descriptor, at, fields.defaulted)
        return try {
            json.decodeFromJsonElement(deserializer, screened)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * An item stored on its own document (a bundled theme): checked like a list item, with paths that
     * start at the item itself; null when it fails a check.
     */
    fun <C, T> readAlone(
        item: JsonObject,
        idPattern: Regex,
        check: (JsonObject, FieldReader, String) -> ItemCheck<C>,
        build: (C, FieldReader, String) -> T,
    ): T? {
        val fields = fieldReader()
        val outcome = idProblem(item, idPattern)?.let { ItemCheck.Failed(it) } ?: check(item, fields, "")
        val passed = outcome as? ItemCheck.Passed ?: return null
        return build(passed.value, fields, "").also { keep(fields) }
    }

    /**
     * The kept items of the list at `/[key]`, in order. Each item is checked in the documented order:
     * its position against [limit], that it is an object, its `id` against [idPattern], then [check];
     * an item that passes and whose id no kept item has is turned into a model by [build].
     */
    fun <C, T> readItems(
        key: String,
        items: List<JsonElement>,
        limit: Int,
        idPattern: Regex,
        check: (JsonObject, FieldReader, String) -> ItemCheck<C>,
        build: (C, FieldReader, String) -> T,
    ): List<T> {
        val keptIds = HashSet<String>()
        val kept = ArrayList<T>()
        items.forEachIndexed { index, item ->
            val at = "/$key/$index"
            val id = (item as? JsonObject)?.get("id").textOrNull()
            val fields = fieldReader()
            val outcome =
                when {
                    index >= limit -> ItemCheck.Failed(SkipReason.TooManyItems)
                    item !is JsonObject -> ItemCheck.Failed(SkipReason.WrongFieldType)
                    else -> idProblem(item, idPattern)?.let { ItemCheck.Failed(it) } ?: check(item, fields, at)
                }
            when (outcome) {
                is ItemCheck.Failed -> skipped += SkippedItem(at, id, outcome.reason)
                is ItemCheck.Passed ->
                    if (keptIds.add(checkNotNull(id))) {
                        kept += build(outcome.value, fields, at)
                        keep(fields)
                    } else {
                        skipped += SkippedItem(at, id, SkipReason.DuplicateId)
                    }
            }
        }
        return kept
    }
}

private fun idProblem(
    item: JsonObject,
    pattern: Regex,
): SkipReason? {
    val id = item["id"]
    val text = id.textOrNull()
    return when {
        id.isAbsent() || text == "" -> SkipReason.MissingField
        text == null -> SkipReason.WrongFieldType
        !pattern.matches(text) -> SkipReason.InvalidId
        else -> null
    }
}
