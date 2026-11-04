// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportingStoreTest {
    @Test
    fun `a fresh install shares crash reports until the host turns them off`() {
        val (context, backing) = mapBackedPrefs()

        assertTrue(CrashReportingStore(context).state.value)
        assertTrue(backing.isEmpty())
        verifyOnlyPrefsFile(context, USER_PREFERENCES_FILE)
    }

    @Test
    fun `turning them off is published, saved and read back after a restart`() {
        val (context, _) = mapBackedPrefs()
        val store = CrashReportingStore(context)

        store.setEnabled(false)

        assertFalse(store.state.value)
        assertFalse(CrashReportingStore(context).state.value)

        store.setEnabled(true)
        assertTrue(CrashReportingStore(context).state.value)
    }

    @Test
    fun `the choice lives in the cloud-backed user preferences under its schema key`() {
        val (context, backing) = mapBackedPrefs()

        CrashReportingStore(context).setEnabled(false)

        assertEquals(mapOf<String, Any?>("crashlytics_collection_enabled" to false), backing.toMap())
        verifyOnlyPrefsFile(context, USER_PREFERENCES_FILE)
    }

    @Test
    fun `a stored value that is not a yes or no reads as the default`() {
        val (context, _) = mapBackedPrefs(mutableMapOf("crashlytics_collection_enabled" to "no"))

        assertTrue(CrashReportingStore(context).state.value)
    }
}
