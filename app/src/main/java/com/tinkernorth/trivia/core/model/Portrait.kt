// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

/** The centre of a mystery star's face, as fractions (0..1) of the picture's width and height. */
data class Focus(
    val x: Float,
    val y: Float,
)

/** Where the face is when a portrait does not say. */
val DEFAULT_FOCUS = Focus(x = 0.5f, y = 0.4f)

/** A mystery star's pictures as the pack names them: absolute URLs, or null where a field was absent or unusable. */
data class PortraitSources(
    val silhouette: String? = null,
    val cutout: String? = null,
    val original: String? = null,
    val credit: String? = null,
    val focus: Focus = DEFAULT_FOCUS,
)

/** How a portrait is drawn, in the contract's order of preference (docs/api.md, Portrait). */
enum class PortraitMode {
    Prepared,
    Derived,
    OnDevice,
    Placeholder,
}
