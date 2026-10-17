// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import androidx.appcompat.app.AppCompatDelegate
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TriviaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installStrictModeIfDebuggable()
        installProcessWideDefaults()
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
