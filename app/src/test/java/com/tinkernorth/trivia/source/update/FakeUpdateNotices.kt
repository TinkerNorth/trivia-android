// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.update

import kotlinx.coroutines.flow.MutableStateFlow

// Update notices a test sets by hand, recording the skips the screen asks for.
internal class FakeUpdateNotices(
    override val supported: Boolean = true,
) : UpdateNotices {
    override val status = MutableStateFlow(UpdateNoticeStatus())
    var skips = 0

    override fun setChecksEnabled(enabled: Boolean) {
        status.value = status.value.copy(checksEnabled = enabled)
    }

    override fun checkNow() = Unit

    override fun skipAvailableVersion() {
        skips++
    }
}
