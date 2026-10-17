// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// A TV box often has no browser, and startActivity throws there; only ExternalLinks.kt may build a
// browser intent, because only it catches that.
class ExternalLinkGuardTest {
    private val moduleDir = appModuleDir()

    private val sourceRoots = PRODUCTION_SOURCE_SETS.map { File(moduleDir, "src/$it/java") }

    private val helperFile = File(moduleDir, "src/main/java/com/tinkernorth/trivia/ui/common/ExternalLinks.kt")

    private fun kotlinSources(): List<File> =
        sourceRoots
            .filter { it.isDirectory }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }

    private fun relative(file: File): String = file.relativeTo(moduleDir).path.replace(File.separatorChar, '/')

    @Test
    fun `the production sources are read, so an empty sweep cannot pass by accident`() {
        assertTrue("the helper was not among the swept files", kotlinSources().contains(helperFile))
    }

    @Test
    fun `only the shared helper builds a browser intent`() {
        val offenders =
            kotlinSources()
                .filter { buildsBrowserIntent(it.readText()) }
                .filterNot { it == helperFile }
                .map(::relative)
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the shared helper survives a device without a browser`() {
        val helper = helperFile.readText()
        assertTrue(buildsBrowserIntent(helper))
        assertTrue(helper.contains("runCatching { startActivity(intent) }"))
        assertTrue(helper.contains(".onFailure { onFailure() }"))
    }
}

private fun buildsBrowserIntent(source: String): Boolean = source.contains("ACTION_VIEW") || source.contains("android.intent.action.VIEW")

private val PRODUCTION_SOURCE_SETS = listOf("main", "github", "play", "debug")
