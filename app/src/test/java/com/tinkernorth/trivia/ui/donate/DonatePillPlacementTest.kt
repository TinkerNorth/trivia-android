// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Where the support reminder may stand: on the main menu and on the end screen, between trivia, and never in
 * the player, over a trivia that plays or waits paused (Dish never attaches its pill over a running stream
 * either). The layouts that lay it out are pinned, and the player's code may not bind it.
 */
class DonatePillPlacementTest {
    private val moduleDir = appModuleDir()

    private fun layoutFiles(): List<File> =
        SOURCE_SETS
            .map { File(moduleDir, "src/$it/res") }
            .filter { it.isDirectory }
            .flatMap { res -> res.listFiles().orEmpty().filter { it.isDirectory && it.name.startsWith("layout") } }
            .flatMap { it.listFiles().orEmpty().filter { file -> file.extension == "xml" } }

    private fun relative(file: File): String = file.relativeTo(moduleDir).path.replace(File.separatorChar, '/')

    private fun playerSources(): List<File> =
        File(moduleDir, "src/main/java/com/tinkernorth/trivia/ui/player")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()

    @Test
    fun `the layouts and the player's code are read, so an empty sweep cannot pass by accident`() {
        assertTrue(layoutFiles().map(::relative).contains("src/main/res/layout/activity_player.xml"))
        assertTrue(playerSources().any { it.name == "PlayerActivity.kt" })
    }

    @Test
    fun `the reminder stands on the main menu and the end screen, and nowhere else`() {
        val laidOut = layoutFiles().filter { it.readText().contains(REMINDER_LAYOUT) }.map(::relative).toSet()

        assertEquals(
            setOf(
                "src/main/res/layout/activity_main.xml",
                "src/main/res/layout-television/activity_main.xml",
                "src/main/res/layout/activity_end.xml",
                "src/main/res/layout-television/activity_end.xml",
            ),
            laidOut,
        )
    }

    @Test
    fun `the player never binds the reminder`() {
        val offenders = playerSources().filter { source -> REMINDER_NAMES.any(source.readText()::contains) }.map(::relative)

        assertEquals(emptyList<String>(), offenders)
    }
}

private const val REMINDER_LAYOUT = "@layout/view_donate_pill"

// The row's layout binding, its binder and its rule.
private val REMINDER_NAMES = listOf("ViewDonatePillBinding", "DonatePill", "donatePill")

private val SOURCE_SETS = listOf("main", "github", "play", "debug")
