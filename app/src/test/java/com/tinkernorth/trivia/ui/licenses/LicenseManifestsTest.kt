// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.content.APP_JSON
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// The committed licences lists, read the way the licences screen reads them. Whether they still match
// the dependencies is the build's checkLicenseManifests, which scripts/ci_local.sh runs.
class LicenseManifestsTest {
    private fun librariesOf(flavor: String): List<LibraryCredit> {
        val file = File(appModuleDir(), "src/$flavor/assets/licenses/licenses.json")
        return APP_JSON.decodeFromString(LicenseManifest.serializer(), file.readText()).libraries
    }

    private fun coordinatesOf(flavor: String): List<String> = librariesOf(flavor).map { "${it.group}:${it.artifact}" }

    @Test
    fun `each flavor carries its own list of the libraries it ships`() {
        FLAVORS.forEach { flavor -> assertTrue(flavor, librariesOf(flavor).size >= MIN_LIBRARIES) }
    }

    @Test
    fun `every library is named, versioned and licensed by name`() {
        FLAVORS.forEach { flavor ->
            librariesOf(flavor).forEach { library ->
                val where = "$flavor ${library.group}:${library.artifact}"
                assertTrue(where, listOf(library.group, library.artifact, library.version, library.name).all { it.isNotBlank() })
                assertTrue(where, library.licenses.isNotEmpty())
                assertTrue(where, library.licenses.all { !it.name.isNullOrBlank() })
                assertTrue(where, library.licenses.mapNotNull { it.url }.all { it.startsWith("https://") || it.startsWith("http://") })
            }
        }
    }

    @Test
    fun `each list is in order and names every library once`() {
        FLAVORS.forEach { flavor ->
            val coordinates = coordinatesOf(flavor)
            assertEquals(flavor, coordinates.sorted(), coordinates)
            assertEquals(flavor, coordinates.distinct(), coordinates)
        }
    }

    @Test
    fun `Play Billing is listed in the play build only, and the play build lists everything the github build does`() {
        assertTrue("com.android.billingclient:billing" in coordinatesOf("play"))
        assertTrue("com.android.billingclient:billing" !in coordinatesOf("github"))
        assertTrue(coordinatesOf("play").containsAll(coordinatesOf("github")))
    }

    @Test
    fun `the QR code library is credited under its Apache licence, which its POM names only in its parent`() {
        FLAVORS.forEach { flavor ->
            val zxing = librariesOf(flavor).single { it.group == "com.google.zxing" && it.artifact == "core" }
            assertTrue(flavor, zxing.licenses.any { it.name.orEmpty().contains("Apache") })
        }
    }

    private companion object {
        val FLAVORS = listOf("github", "play")
        const val MIN_LIBRARIES = 50
    }
}
