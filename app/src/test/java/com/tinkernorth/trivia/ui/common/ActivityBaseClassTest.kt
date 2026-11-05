// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.app.Activity
import androidx.appcompat.app.AppCompatActivity
import com.tinkernorth.trivia.BuildConfig
import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

/**
 * Every screen is one of two kinds: a standard screen on the shared scaffold, or a full-screen
 * immersive one. A screen that extends anything else skips the insets, transitions and window
 * setup the two bases own.
 */
class ActivityBaseClassTest {
    private val moduleDir = appModuleDir()

    private val bases: Set<Class<*>> = setOf(BaseScreenActivity::class.java, BaseImmersiveActivity::class.java)

    // Every source set's manifest: a flavor's or the debug build's own screens are declared in theirs.
    private fun manifestActivities(): List<String> =
        PRODUCTION_SOURCE_SETS
            .map { File(moduleDir, "src/$it/AndroidManifest.xml") }
            .filter { it.isFile }
            .flatMap { manifest -> ACTIVITY_NAME.findAll(manifest.readText()).map { qualified(it.groupValues[1]) }.toList() }

    private fun sourceActivities(): List<Class<*>> =
        PRODUCTION_SOURCE_SETS
            .map { File(moduleDir, "src/$it/java") }
            .filter { it.isDirectory }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            .flatMap { declaredClassNames(it.readText()) }
            .map(::load)
            .filter { Activity::class.java.isAssignableFrom(it) }

    private fun load(name: String): Class<*> = Class.forName(name, false, javaClass.classLoader)

    @Test
    fun `the manifests and the sources are read, so an empty sweep cannot pass by accident`() {
        assertTrue("no manifest activity was read", manifestActivities().isNotEmpty())
        assertTrue("the debug manifest was not read", manifestActivities().any { it.endsWith(".debug.DebugLaunchActivity") })
        assertTrue("the two screen bases were not found in the sources", sourceActivities().containsAll(bases))
    }

    @Test
    fun `every manifest activity extends exactly one of the two screen bases`() {
        val offenders =
            manifestActivities()
                .map(::load)
                .filterNot { declaredBaseOf(it) in bases }
                .map { it.name }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `every concrete activity in the sources is declared in the manifest`() {
        val declared = manifestActivities().toSet()
        val undeclared =
            sourceActivities()
                .filterNot { Modifier.isAbstract(it.modifiers) }
                .map { it.name }
                .filterNot { it in declared }
        assertEquals(emptyList<String>(), undeclared)
    }

    @Test
    fun `the only abstract activities are the two screen bases`() {
        val abstractActivities = sourceActivities().filter { Modifier.isAbstract(it.modifiers) }.toSet()
        assertEquals(bases, abstractActivities)
    }

    @Test
    fun `both screen bases extend AppCompatActivity directly`() {
        for (base in bases) {
            assertEquals(base.name, AppCompatActivity::class.java, base.superclass)
        }
    }
}

// Hilt rewrites an @AndroidEntryPoint activity to extend a generated Hilt_<Name> class, which in turn
// extends the class named in the source, so the base a screen declares is the first one past those.
private fun declaredBaseOf(type: Class<*>): Class<*>? =
    generateSequence<Class<*>>(type.superclass) { it.superclass }
        .firstOrNull { !it.simpleName.startsWith(HILT_PREFIX) }

private fun qualified(name: String): String = if (name.startsWith(".")) "$NAMESPACE$name" else name

private fun declaredClassNames(source: String): List<String> {
    val packageName = PACKAGE.find(source)?.groupValues?.get(1) ?: return emptyList()
    return TOP_LEVEL_CLASS
        .findAll(source)
        .map { "$packageName.${it.groupValues[1]}" }
        .toList()
}

private const val NAMESPACE = "com.tinkernorth.trivia"
private const val HILT_PREFIX = "Hilt_"

// The sources this test build compiles: main, its own flavor and its build type. The other flavor's
// classes are not on its classpath, and that flavor's own test run checks them.
private val PRODUCTION_SOURCE_SETS = listOf("main", BuildConfig.FLAVOR, BuildConfig.BUILD_TYPE)
private val ACTIVITY_NAME = Regex("""<activity\s[^>]*?android:name="([^"]+)"""")
private val PACKAGE = Regex("""(?m)^package\s+([\w.]+)""")
private val TOP_LEVEL_CLASS =
    Regex(
        """(?m)^(?:@[\w.]+(?:\([^)]*\))?\s+)*""" +
            """(?:(?:public|internal|private|abstract|open|sealed|data|enum|annotation|value)\s+)*class\s+(\w+)""",
    )
