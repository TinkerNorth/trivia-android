// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

/** The id catalogs and packs may name for the app's own track, "Sneaky Snitch" by Kevin MacLeod. */
const val SNEAKY_SNITCH_AUDIO_ID = "sneaky-snitch"

/** A music track that loops while a pack plays. [gainDb] is within -20..0 and lowers the volume. */
data class AudioTrack(
    val id: String,
    val url: String,
    val title: String? = null,
    val artist: String? = null,
    val license: String? = null,
    val attribution: String? = null,
    val gainDb: Float = 0f,
)
