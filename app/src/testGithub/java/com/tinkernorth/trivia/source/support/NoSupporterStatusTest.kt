// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.support

import org.junit.Assert.assertFalse
import org.junit.Test

class NoSupporterStatusTest {
    @Test
    fun `the GitHub build never counts anyone a monthly supporter`() {
        assertFalse(NoSupporterStatus().active.value)
    }
}
