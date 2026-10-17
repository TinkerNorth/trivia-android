// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

/** An app version as X.Y.Z, compared number by number, so 1.10.0 is newer than 1.9.0. */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int = compareValuesBy(this, other, AppVersion::major, AppVersion::minor, AppVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"
}

/** [text] as an [AppVersion] when it is exactly X.Y.Z with 1 to 9 digits each (common.schema.json `appVersion`). */
fun parseAppVersion(text: String): AppVersion? {
    val match = APP_VERSION.matchEntire(text) ?: return null
    val (major, minor, patch) = match.destructured
    return AppVersion(major.toInt(), minor.toInt(), patch.toInt())
}

/**
 * This build's version as catalogs compare it (`minAppVersion`): the X.Y.Z that [versionName] starts
 * with, so a pre-release such as 1.2.0-rc1 counts as 1.2.0, and 0.0.0 for a name that starts with none
 * (a build from a tree without a release tag). Too low a version only shows more packs as needing a
 * newer app; too high a one would offer packs this build cannot play.
 */
fun appVersionOf(versionName: String): AppVersion {
    val match = APP_VERSION.matchAt(versionName, 0) ?: return AppVersion(0, 0, 0)
    val (major, minor, patch) = match.destructured
    return AppVersion(major.toInt(), minor.toInt(), patch.toInt())
}

private val APP_VERSION = Regex("""([0-9]{1,9})\.([0-9]{1,9})\.([0-9]{1,9})""")
