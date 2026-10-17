// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.SkipReason
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The JSON type a required field must have. */
internal enum class FieldShape {
    Text,
    TextList,
    WholeNumber,
    LiteralBoolean,
}

internal data class RequiredField(
    val name: String,
    val shape: FieldShape,
)

/**
 * The first problem among [required], checked in the order given (the order of the documented
 * table): absent, null or empty is MissingField; another JSON type is WrongFieldType. A list of text
 * is checked item by item, and its first bad item decides.
 */
internal fun requiredFieldsProblem(
    item: JsonObject,
    required: List<RequiredField>,
): SkipReason? = required.firstNotNullOfOrNull { field -> fieldProblem(item[field.name], field.shape) }

private fun fieldProblem(
    value: JsonElement?,
    shape: FieldShape,
): SkipReason? =
    if (value.isAbsent()) {
        SkipReason.MissingField
    } else {
        when (shape) {
            FieldShape.Text -> textProblem(value)
            FieldShape.TextList -> (value as? JsonArray)?.firstNotNullOfOrNull(::textProblem) ?: wrongTypeUnless(value is JsonArray)
            FieldShape.WholeNumber -> wrongTypeUnless(value.wholeNumberOrNull() != null)
            FieldShape.LiteralBoolean -> wrongTypeUnless(value.literalBooleanOrNull() != null)
        }
    }

private fun textProblem(value: JsonElement?): SkipReason? =
    when {
        value.isAbsent() || value.textOrNull() == "" -> SkipReason.MissingField
        value.textOrNull() == null -> SkipReason.WrongFieldType
        else -> null
    }

private fun wrongTypeUnless(isRightType: Boolean): SkipReason? = if (isRightType) null else SkipReason.WrongFieldType
