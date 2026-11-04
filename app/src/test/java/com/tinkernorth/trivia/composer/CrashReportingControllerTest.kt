// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.composer

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.tinkernorth.trivia.architecture.testing.probe
import com.tinkernorth.trivia.source.store.CrashReportingStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CrashReportingControllerTest {
    private lateinit var context: Context
    private lateinit var store: CrashReportingStore
    private lateinit var scope: TestScope

    private val enabledFlow = MutableStateFlow(false)

    @Before
    fun setUp() {
        mockkStatic(Log::class, FirebaseApp::class, FirebaseCrashlytics::class)
        every { Log.i(any<String>(), any<String>()) } returns 0
        every { Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0
        // Drives apply down the "Firebase not initialised" branch: no real Crashlytics on the JVM
        // classpath, yet getApps(context) still proves apply ran for each emission.
        every { FirebaseApp.getApps(any()) } returns emptyList()

        context = mockk(relaxed = true)
        enabledFlow.value = false
        store = mockk(relaxed = true) { every { state } returns enabledFlow }
        scope = TestScope(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class, FirebaseApp::class, FirebaseCrashlytics::class)
    }

    private fun controller() = CrashReportingController(context, store, scope)

    private fun crashlyticsUp(): FirebaseCrashlytics {
        every { FirebaseApp.getApps(any()) } returns listOf(mockk())
        val crashlytics = mockk<FirebaseCrashlytics>(relaxed = true)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
        return crashlytics
    }

    @Test
    fun `every change of the choice reaches apply`() {
        val probe = controller().probe()
        probe.start()
        scope.testScheduler.runCurrent()
        verify(exactly = 1) { FirebaseApp.getApps(context) }

        enabledFlow.value = true
        scope.testScheduler.runCurrent()
        verify(exactly = 2) { FirebaseApp.getApps(context) }
    }

    @Test
    fun `a build without Firebase never calls Crashlytics`() {
        controller().probe().start()
        enabledFlow.value = true
        scope.testScheduler.runCurrent()

        verify(exactly = 0) { FirebaseCrashlytics.getInstance() }
    }

    @Test
    fun `the choice keeps reaching Crashlytics after the process stops, since the controller lives as long as it`() {
        val probe = controller().probe()
        probe.start()
        scope.testScheduler.runCurrent()

        probe.stop()
        enabledFlow.value = true
        scope.testScheduler.runCurrent()

        verify(exactly = 2) { FirebaseApp.getApps(context) }
    }

    @Test
    fun `turning crash reports on and off is handed to Crashlytics when Firebase is up`() {
        val crashlytics = crashlyticsUp()
        enabledFlow.value = true
        controller().probe().start()
        scope.testScheduler.runCurrent()

        enabledFlow.value = false
        scope.testScheduler.runCurrent()

        verify(exactly = 1) { crashlytics.isCrashlyticsCollectionEnabled = true }
        verify(exactly = 1) { crashlytics.isCrashlyticsCollectionEnabled = false }
    }

    @Test
    fun `a Crashlytics failure in apply is swallowed and the collector survives`() {
        every { FirebaseApp.getApps(any()) } returns listOf(mockk())
        every { FirebaseCrashlytics.getInstance() } throws IllegalStateException("not ready")
        controller().probe().start()
        scope.testScheduler.runCurrent()

        enabledFlow.value = true
        scope.testScheduler.runCurrent()

        verify(exactly = 2) { FirebaseCrashlytics.getInstance() }
    }

    @Test
    fun `a non-fatal reaches Crashlytics only when Firebase is up`() {
        val error = IllegalStateException("refused")
        controller().recordNonFatal(error)
        verify(exactly = 0) { FirebaseCrashlytics.getInstance() }

        val crashlytics = crashlyticsUp()
        controller().recordNonFatal(error)
        verify(exactly = 1) { crashlytics.recordException(error) }
    }

    @Test
    fun `a Crashlytics failure while recording a non-fatal is swallowed`() {
        every { FirebaseApp.getApps(any()) } returns listOf(mockk())
        every { FirebaseCrashlytics.getInstance() } throws IllegalStateException("not ready")

        controller().recordNonFatal(IllegalStateException("refused"))

        verify(exactly = 1) { FirebaseCrashlytics.getInstance() }
    }
}
