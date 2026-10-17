// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every Kotlin file in every source set opens with the licence identifier and the copyright line,
 * then a blank line, then its package. The pre-commit hook checks staged files the same way; this
 * test is the check CI runs.
 */
class LicenseHeaderTest {
    private val sourceSets = File(appModuleDir(), "src")

    private fun kotlinFiles(): List<File> =
        sourceSets
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()

    private fun relative(file: File): String = file.relativeTo(sourceSets).path.replace(File.separatorChar, '/')

    @Test
    fun `the sources are found, so an empty sweep cannot pass by accident`() {
        val swept = kotlinFiles().map(::relative)
        assertTrue("no main sources were read", swept.any { it.startsWith("main/") })
        assertTrue("no test sources were read", swept.any { it.startsWith("test/") })
    }

    @Test
    fun `every Kotlin file starts with the licence header, a blank line and its package`() {
        val offenders =
            kotlinFiles()
                .filterNot { hasLicenseHeader(it.readText()) }
                .map(::relative)
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the header rule accepts the two lines, a blank line and the package`() {
        assertTrue(hasLicenseHeader(source(SPDX_LINE, COPYRIGHT_LINE, "", PACKAGE_LINE)))
    }

    @Test
    fun `the header rule rejects a file without the copyright line`() {
        assertFalse(hasLicenseHeader(source(SPDX_LINE, "", PACKAGE_LINE)))
    }

    @Test
    fun `the header rule rejects another licence or another holder`() {
        assertFalse(hasLicenseHeader(source(OTHER_SPDX_LINE, COPYRIGHT_LINE, "", PACKAGE_LINE)))
        assertFalse(hasLicenseHeader(source(SPDX_LINE, OTHER_COPYRIGHT_LINE, "", PACKAGE_LINE)))
    }

    @Test
    fun `the header rule rejects code straight after the header`() {
        assertFalse(hasLicenseHeader(source(SPDX_LINE, COPYRIGHT_LINE, PACKAGE_LINE)))
    }

    @Test
    fun `the header rule rejects a header that does not open the file`() {
        assertFalse(hasLicenseHeader(source("", SPDX_LINE, COPYRIGHT_LINE, "", PACKAGE_LINE)))
    }

    private fun source(vararg lines: String): String = lines.joinToString(separator = "\n", postfix = "\n")
}

private fun hasLicenseHeader(source: String): Boolean {
    val lines = source.lines()
    val opensWithTheLicence = lines.getOrNull(0) == SPDX_LINE
    val thenTheCopyright = lines.getOrNull(1) == COPYRIGHT_LINE
    val thenABlankLine = lines.getOrNull(2) == ""
    val thenThePackage = lines.getOrNull(3)?.startsWith("package ") == true
    return opensWithTheLicence && thenTheCopyright && thenABlankLine && thenThePackage
}

private const val SPDX_LINE = "// SPDX-License-Identifier: LGPL-3.0-or-later"
private const val COPYRIGHT_LINE = "// Copyright (C) 2026 Trivia contributors."
private const val OTHER_SPDX_LINE = "// SPDX-License-Identifier: Apache-2.0"
private const val OTHER_COPYRIGHT_LINE = "// Copyright (C) 2026 Example contributors."
private const val PACKAGE_LINE = "package com.tinkernorth.trivia"
