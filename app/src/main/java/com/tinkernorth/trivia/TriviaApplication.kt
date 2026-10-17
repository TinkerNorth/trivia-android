// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import androidx.appcompat.app.AppCompatDelegate
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.source.session.SessionFilesGateway
import com.tinkernorth.trivia.source.store.SessionStore
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class TriviaApplication : Application() {
    @Inject lateinit var processScope: CoroutineScope

    @Inject @IoDispatcher
    lateinit var io: CoroutineDispatcher

    @Inject lateinit var sessionFiles: SessionFilesGateway

    // Lazy: the store reads its file when it is made, which belongs on the IO dispatcher, not here.
    @Inject lateinit var sessionStore: Lazy<SessionStore>

    override fun onCreate() {
        super.onCreate()
        installStrictModeIfDebuggable()
        installProcessWideDefaults()
        sweepSessionFolders()
    }

    // What sessions left behind (stopped, replaced, or cut short by a crash or a kill mid-preparation)
    // goes at every start: every folder but the kept session's, and every partial file.
    private fun sweepSessionFolders() {
        processScope.launch(io) { sessionFiles.sweep(::keptSessionId) }
    }

    private fun keptSessionId(): String? {
        val kept = sessionStore.get().state.value
        return kept?.sessionId
    }

    private fun installProcessWideDefaults() {
        // The app chrome is dark only. AppCompatDelegate's night mode is process-wide; applied
        // here before any activity inflates so the first frame is already dark.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
    }

    private fun installStrictModeIfDebuggable() {
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) return
        StrictMode.setThreadPolicy(loggingThreadPolicy())
        StrictMode.setVmPolicy(loggingVmPolicy())
    }

    // Logged rather than fatal: a debug build should surface these, not refuse to run.
    private fun loggingThreadPolicy(): StrictMode.ThreadPolicy =
        StrictMode.ThreadPolicy
            .Builder()
            .detectDiskReads()
            .detectDiskWrites()
            .detectNetwork()
            .penaltyLog()
            .build()

    private fun loggingVmPolicy(): StrictMode.VmPolicy =
        StrictMode.VmPolicy
            .Builder()
            .detectLeakedClosableObjects()
            .detectLeakedRegistrationObjects()
            .detectActivityLeaks()
            .penaltyLog()
            .build()
}
