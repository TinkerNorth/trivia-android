// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import android.os.SystemClock
import android.util.Log
import com.tinkernorth.trivia.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.serialization.json.Json
import java.util.concurrent.Executors
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

// The one thread on-device segmentation runs on: the interpreter is not thread-safe, and one model
// run at a time keeps memory bounded on a low-end TV.
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SegmentationDispatcher

// Whether plain HTTP may reach a server at all. Only a debug build allows it, for a development
// server on this device's loopback address, which only the debug network security config admits.
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AllowCleartext

// Milliseconds on a monotonic clock, so a wall-clock change (a TV setting its time after boot)
// never stretches or skips a slide. Tests pass their own.
fun interface MonotonicClock {
    fun nowMs(): Long
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    // SupervisorJob + handler: one composer's combine throwing must not silently
    // kill its collection or cancel siblings.
    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope {
        val handler =
            CoroutineExceptionHandler { context, throwable ->
                Log.e(TAG, "Uncaught exception in application scope (job=${context[Job]})", throwable)
            }
        return CoroutineScope(SupervisorJob() + Dispatchers.Default + handler)
    }

    // Injected so tests can swap in a test dispatcher.
    @Provides
    @Singleton
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @SegmentationDispatcher
    fun provideSegmentationDispatcher(): CoroutineDispatcher =
        Executors
            .newSingleThreadExecutor(::segmentationThread)
            .asCoroutineDispatcher()

    @Provides
    @Singleton
    fun provideJson(): Json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }

    @Provides
    @Singleton
    fun provideMonotonicClock(): MonotonicClock = MonotonicClock(SystemClock::elapsedRealtime)

    @Provides
    @AllowCleartext
    fun provideAllowCleartext(): Boolean = BuildConfig.DEBUG
}

private const val TAG = "TriviaAppScope"

private const val SEGMENTATION_THREAD_NAME = "TriviaSegmentation"

private fun segmentationThread(work: Runnable): Thread = Thread(work, SEGMENTATION_THREAD_NAME)
