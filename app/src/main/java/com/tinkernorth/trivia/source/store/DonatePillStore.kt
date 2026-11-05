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
 * When the host last put the support reminder off with "Not now", in wall-clock milliseconds since the
 * epoch, or 0 when never: the day it stays away runs across restarts of the app and of the device. Kept
 * in the cloud-backed user preferences under Dish's key, so a restored device does not ask again within
 * the day either.
 */
@Singleton
class DonatePillStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : AbstractStateSource<Long>(
            initialState = readDismissedAt(context),
        ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun dismiss(nowMs: Long) {
            prefs.edit { putLong(KEY_DISMISSED_AT, nowMs) }
            setState(nowMs)
        }

        companion object {
            // Storage keys are user-facing through cloud backup of user_preferences.xml; renaming one is
            // a schema migration.
            const val PREFS_NAME = "user_preferences"
            const val KEY_DISMISSED_AT = "donate_pill_dismissed_at"
        }
    }

private fun readDismissedAt(context: Context): Long {
    val prefs = context.getSharedPreferences(DonatePillStore.PREFS_NAME, Context.MODE_PRIVATE)
    // A value of another type under the key, which only a damaged file can hold, makes getLong throw.
    return try {
        prefs.getLong(DonatePillStore.KEY_DISMISSED_AT, 0L)
    } catch (_: ClassCastException) {
        0L
    }
}
