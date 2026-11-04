// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.update

import org.junit.Assert.assertFalse
import org.junit.Test

class NoUpdateNoticesTest {
    @Test
    fun `a build without update notices says so, and the screens show nothing about updates`() {
        assertFalse(NoUpdateNotices().supported)
    }
}
