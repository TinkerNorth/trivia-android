// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.PackEntry

/** A local choice, available on first launch even while the host's server is being checked. */
object BundledPack {
    val entry =
        PackEntry(
            id = "movie-night-mix",
            title = "Movie night mix",
            url = "asset:movie-night-mix",
            language = "en",
            questionCount = 12,
        )

    val catalog = Catalog(listOf(entry), emptyMap(), emptyMap(), defaultTheme = null, defaultAudio = null)
}
