// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import kotlinx.serialization.Serializable

/**
 * The libraries a build ships, as the build's generateLicenseManifests task lists them in
 * assets/licenses/licenses.json from the POMs of that flavor's release runtime classpath.
 */
@Serializable
data class LicenseManifest(
    val libraries: List<LibraryCredit> = emptyList(),
)

@Serializable
data class LibraryCredit(
    val group: String,
    val artifact: String,
    val version: String,
    // The project's own name for itself, or "group:artifact" when its POM gives none.
    val name: String,
    // The project's home page, when its POM gives one.
    val url: String? = null,
    val licenses: List<LicenseCredit> = emptyList(),
)

@Serializable
data class LicenseCredit(
    val name: String? = null,
    val url: String? = null,
)
