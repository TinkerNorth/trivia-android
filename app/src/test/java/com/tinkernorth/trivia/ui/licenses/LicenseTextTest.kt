// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseTextTest {
    @Test
    fun `a long text is cut into blocks of whole lines that join back into the text`() {
        val text = (1..100).joinToString("\n") { "line $it" }

        val blocks = textBlocksOf(text, linesPerBlock = 40)

        assertEquals(listOf(40, 40, 20), blocks.map { it.lines().size })
        assertEquals(text, blocks.joinToString("\n"))
    }

    @Test
    fun `line endings become new lines, and the closing one goes`() {
        assertEquals(listOf("one\ntwo\nthree"), textBlocksOf("one\r\ntwo\rthree\n"))
    }

    @Test
    fun `blank lines are kept, and an empty text has no blocks`() {
        assertEquals(listOf("one\n\ntwo"), textBlocksOf("one\n\ntwo"))
        assertEquals(emptyList<String>(), textBlocksOf(""))
    }

    @Test
    fun `only text files in the licenses folder count as licence texts`() {
        assertTrue(isLicenseAsset("licenses/fonts/Inter-OFL.txt"))
        assertTrue(isLicenseAsset("licenses/litert/THIRD_PARTY_NOTICE.txt"))
        listOf(
            "licenses/licenses.json",
            "fonts/Inter-OFL.txt",
            "licenses/../secret.txt",
            "/licenses/a.txt",
            "licenses//a.txt",
            "licenses",
        ).forEach {
            assertFalse(it, isLicenseAsset(it))
        }
    }
}
