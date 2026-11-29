// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.tinkernorth.trivia.architecture.abstracts.AbstractStateSource
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.decodeSessionSnapshot
import com.tinkernorth.trivia.core.slideshow.encodeSessionSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The trivia in progress, as the snapshot of where its show stands, or null when there is none. It
 * lives in its own preferences file, session_store, which never leaves the device: the backup rules
 * exclude it from cloud backup and device transfer, because the session's files it points at stay
 * behind too. A snapshot that cannot be read (a damaged file, or a format this build does not know)
 * reads as no session and is deleted.
 */
@Singleton
class SessionStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val json: Json,
    ) : AbstractStateSource<SessionSnapshot?>(
            initialState = readSessionSnapshot(context, json),
        ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // A write and its publication happen together, so the state never shows an older snapshot than
        // the file holds.
        private val lock = Any()
        private var durableId = state.value?.sessionId

        fun keptSessionIds(): Set<String> = synchronized(lock) { setOfNotNull(durableId, state.value?.sessionId) }

        fun write(snapshot: SessionSnapshot) {
            synchronized(lock) {
                prefs.edit { putString(KEY_SNAPSHOT, encodeSessionSnapshot(snapshot, json)) }
                setState(snapshot)
            }
        }

        fun clear() {
            synchronized(lock) {
                prefs.edit { remove(KEY_SNAPSHOT) }
                setState(null)
            }
        }

        // Returns once every write so far is on the disk, not only in memory, so what the snapshot replaced
        // can be deleted safely; false when the disk write failed. BLOCKS: call it on the IO dispatcher.
        // Marker: the KTX edit lint suggests returns nothing, and the caller needs commit()'s answer to
        // know whether the old session's files may go.
        @SuppressLint("UseKtx")
        fun flush(): Boolean =
            synchronized(lock) {
                prefs.edit().commit().also { committed -> if (committed) durableId = state.value?.sessionId }
            }

        companion object {
            // Its own file, so the backup rules can keep it on the device and every other preference
            // can still travel. The snapshot's format is a schema: add fields, never rename one.
            const val PREFS_NAME = "session_store"
            const val KEY_SNAPSHOT = "snapshot"
        }
    }

private fun readSessionSnapshot(
    context: Context,
    json: Json,
): SessionSnapshot? {
    val prefs = context.getSharedPreferences(SessionStore.PREFS_NAME, Context.MODE_PRIVATE)
    // A value of another type under the key, which only a damaged file can hold, makes getString throw.
    val stored =
        try {
            prefs.getString(SessionStore.KEY_SNAPSHOT, null)
        } catch (_: ClassCastException) {
            ""
        } ?: return null
    val snapshot = decodeSessionSnapshot(stored, json)
    if (snapshot == null) {
        Log.w(TAG, "kept session unreadable, dropped")
        prefs.edit { remove(SessionStore.KEY_SNAPSHOT) }
    }
    return snapshot
}

private const val TAG = "SessionStore"
