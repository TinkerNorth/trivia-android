// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The fields of [item] that a DTO declares ([descriptor]), each kept only when it holds the JSON type
 * the DTO expects; every other present field is noted in [defaulted] under [at] and left out, so it
 * takes its default (docs/api.md, "Optional fields"). Nested DTOs are screened the same way.
 *
 * Decoding alone cannot judge types: kotlinx.serialization reads "true" as true and "30" as 30, refuses
 * 30.0 for an Int, and fails a whole object over one wrong field. So whole numbers are rewritten as Int
 * (saturating far outside any limit) and other numbers as finite Double, and decoding cannot fail.
 */
internal fun screenFields(
    item: JsonObject,
    descriptor: SerialDescriptor,
    at: String,
    defaulted: MutableList<String>,
): JsonObject {
    val kept = LinkedHashMap<String, JsonElement>()
    for (index in 0 until descriptor.elementsCount) {
        val name = descriptor.getElementName(index)
        val value = item[name]
        if (value.isAbsent()) continue
        val pointer = "$at/$name"
        val screened = screenValue(checkNotNull(value), descriptor.getElementDescriptor(index), pointer, defaulted)
        if (screened == null) defaulted += pointer else kept[name] = screened
    }
    return JsonObject(kept)
}

/** Whether screening knows the JSON type of every field of [descriptor] and of the DTOs it nests. */
internal fun isScreenable(descriptor: SerialDescriptor): Boolean =
    (0 until descriptor.elementsCount).all { index ->
        val element = descriptor.getElementDescriptor(index)
        when (element.kind) {
            StructureKind.CLASS -> isScreenable(element)
            StructureKind.LIST -> element.getElementDescriptor(0).let { it.kind == PrimitiveKind.STRING || it.isJsonElement() }
            else -> element.kind in SCREENED_KINDS || element.isJsonElement()
        }
    }

private fun screenValue(
    value: JsonElement,
    descriptor: SerialDescriptor,
    at: String,
    defaulted: MutableList<String>,
): JsonElement? =
    when {
        descriptor.isJsonElement() -> value
        descriptor.kind == PrimitiveKind.STRING -> value.takeIf { it.textOrNull() != null }
        descriptor.kind == PrimitiveKind.INT -> value.wholeNumberOrNull()?.let { JsonPrimitive(it.toSaturatedInt()) }
        descriptor.kind == PrimitiveKind.DOUBLE -> value.numberOrNull()?.let { JsonPrimitive(it.toFiniteDouble()) }
        descriptor.kind == PrimitiveKind.BOOLEAN -> value.literalBooleanOrNull()?.let(::JsonPrimitive)
        descriptor.kind == StructureKind.LIST -> screenList(value, descriptor.getElementDescriptor(0))
        descriptor.kind == StructureKind.CLASS -> (value as? JsonObject)?.let { screenFields(it, descriptor, at, defaulted) }
        else -> null
    }

// A list of text holds nothing else; a list of raw JSON is judged item by item later.
private fun screenList(
    value: JsonElement,
    itemDescriptor: SerialDescriptor,
): JsonElement? {
    val list = value as? JsonArray ?: return null
    val isTextList = itemDescriptor.kind == PrimitiveKind.STRING
    return list.takeIf { !isTextList || it.all { item -> item.textOrNull() != null } }
}

// A nullable descriptor's name carries a trailing "?".
private fun SerialDescriptor.isJsonElement(): Boolean = serialName.removeSuffix("?") == JSON_ELEMENT

private const val JSON_ELEMENT = "kotlinx.serialization.json.JsonElement"
private val SCREENED_KINDS = setOf(PrimitiveKind.STRING, PrimitiveKind.INT, PrimitiveKind.DOUBLE, PrimitiveKind.BOOLEAN)
