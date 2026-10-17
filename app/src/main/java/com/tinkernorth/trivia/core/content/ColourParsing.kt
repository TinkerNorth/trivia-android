// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

/**
 * A theme colour, `#RRGGBB` in any case, as an opaque ARGB int; null for any other text: `#RGB`,
 * `#AARRGGBB`, `#RRGGBBAA`, names and spaces included (docs/api.md, Theme). Translucency comes only from
 * number fields such as `glowAlpha`.
 */
fun parseColour(text: String): Int? = if (COLOUR.matches(text)) OPAQUE or text.substring(1).toInt(HEX_RADIX) else null

private val COLOUR = Regex("#[0-9A-Fa-f]{6}")
private const val OPAQUE = 0xFF shl 24
private const val HEX_RADIX = 16
