// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.tinkernorth.trivia.architecture.abstracts.AbstractStateSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether crash reports may go to TinkerNorth (Settings, Share crash reports): on until the host turns it
 * off. Kept in the cloud-backed user preferences, so a host who turned it off finds it off again on a
 * restored device.
 */
@Singleton
class CrashReportingStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : AbstractStateSource<Boolean>(
            initialState = readCrashReportingEnabled(context),
        ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun setEnabled(enabled: Boolean) {
            prefs.edit { putBoolean(KEY_COLLECTION_ENABLED, enabled) }
            setState(enabled)
        }

        companion object {
            // Storage keys are user-facing through cloud backup of user_preferences.xml; renaming one is
            // a schema migration.
            const val PREFS_NAME = "user_preferences"
            const val KEY_COLLECTION_ENABLED = "crashlytics_collection_enabled"
            const val DEFAULT_ENABLED = true
        }
    }

private fun readCrashReportingEnabled(context: Context): Boolean {
    val prefs = context.getSharedPreferences(CrashReportingStore.PREFS_NAME, Context.MODE_PRIVATE)
    // A value of another type under the key, which only a damaged file can hold, makes getBoolean throw.
    return try {
        prefs.getBoolean(CrashReportingStore.KEY_COLLECTION_ENABLED, CrashReportingStore.DEFAULT_ENABLED)
    } catch (_: ClassCastException) {
        CrashReportingStore.DEFAULT_ENABLED
    }
}
