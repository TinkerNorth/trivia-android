// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import com.tinkernorth.trivia.R
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusLineTest {
    @Test
    fun `each tone has its colour`() {
        assertEquals(R.color.colorMuted, statusColorOf(StatusTone.Pending))
        assertEquals(R.color.colorSuccess, statusColorOf(StatusTone.Success))
        assertEquals(R.color.colorErrorText, statusColorOf(StatusTone.Failure))
    }
}
