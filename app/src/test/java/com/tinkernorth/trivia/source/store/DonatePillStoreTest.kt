// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import org.junit.Assert.assertEquals
import org.junit.Test

// When the host last said "Not now" to the support reminder, under the backed-up key Dish uses.
class DonatePillStoreTest {
    @Test
    fun `a fresh install has never put the reminder off`() {
        val (ctx, _) = mapBackedPrefs()

        assertEquals(0L, DonatePillStore(ctx).state.value)
    }

    @Test
    fun `not now is kept under the backed-up key in the user preferences file`() {
        val (ctx, backing) = mapBackedPrefs()
        val store = DonatePillStore(ctx)

        store.dismiss(NOW_MS)

        assertEquals(NOW_MS, store.state.value)
        assertEquals(NOW_MS, backing["donate_pill_dismissed_at"])
        verifyOnlyPrefsFile(ctx, USER_PREFERENCES_FILE)
    }

    @Test
    fun `a later start reads it back`() {
        val (ctx, _) = mapBackedPrefs(mutableMapOf("donate_pill_dismissed_at" to NOW_MS))

        assertEquals(NOW_MS, DonatePillStore(ctx).state.value)
    }

    @Test
    fun `a damaged value reads as never rather than a crash`() {
        val (ctx, _) = mapBackedPrefs(mutableMapOf("donate_pill_dismissed_at" to "yesterday"))

        assertEquals(0L, DonatePillStore(ctx).state.value)
    }

    private companion object {
        const val NOW_MS = 1_790_000_000_000L
    }
}
