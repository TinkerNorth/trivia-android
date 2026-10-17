// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {
    @Test
    fun `a release build's version is its version name`() {
        assertEquals(AppVersion(1, 2, 3), appVersionOf("1.2.3"))
        assertEquals(AppVersion(10, 20, 30), appVersionOf("10.20.30"))
    }

    @Test
    fun `a pre-release counts as the release it leads to`() {
        assertEquals(AppVersion(1, 2, 0), appVersionOf("1.2.0-rc1"))
        assertEquals(AppVersion(1, 2, 3), appVersionOf("1.2.3.4"))
    }

    @Test
    fun `a build without a version number counts as 0_0_0`() {
        for (name in listOf("0.0.0", "dev", "", "v1.2.3", "1.2", "local-1.2.3")) {
            assertEquals(name, AppVersion(0, 0, 0), appVersionOf(name))
        }
    }
}
