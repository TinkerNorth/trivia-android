// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.support

import com.tinkernorth.trivia.source.billing.FakeBillingGateway
import com.tinkernorth.trivia.source.billing.TipJarSource
import com.tinkernorth.trivia.source.billing.ownedPlan
import com.tinkernorth.trivia.source.store.SupporterPlanStore
import com.tinkernorth.trivia.source.store.mapBackedPrefs
import dagger.Lazy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Who the Google Play build counts as a monthly supporter, and when it asks Google Play again.
@OptIn(ExperimentalCoroutinesApi::class)
class PlaySupporterStatusTest {
    private val gateway = FakeBillingGateway()

    private fun TestScope.statusOver(stored: Map<String, Any?>): Pair<PlaySupporterStatus, SupporterPlanStore> {
        val (ctx, _) = mapBackedPrefs(stored.toMutableMap())
        val store = SupporterPlanStore(ctx)
        val tipJar = TipJarSource(gateway, backgroundScope, store)
        return PlaySupporterStatus(store, Lazy { tipJar }) to store
    }

    @Test
    fun `a device that never saw a plan is no supporter and does not ask Google Play`() =
        runTest {
            val (status, _) = statusOver(emptyMap())
            runCurrent()

            assertFalse(status.active.value)
            assertEquals(0, gateway.connectCalls)
        }

    @Test
    fun `a plan seen before counts until Google Play says it lapsed, asked once per launch`() =
        runTest {
            gateway.owned = emptyList()
            val (status, _) = statusOver(mapOf("supporter_active" to true))

            assertTrue(status.active.value)
            runCurrent()

            assertFalse(status.active.value)
            assertEquals(1, gateway.ownedQueries)
        }

    @Test
    fun `a plan Google Play still reports keeps the host a supporter`() =
        runTest {
            gateway.owned = listOf(ownedPlan("plan-token", acknowledged = true))
            val (status, _) = statusOver(mapOf("supporter_active" to true))
            runCurrent()

            assertTrue(status.active.value)
        }

    @Test
    fun `a plan bought on the Support screen counts at once`() =
        runTest {
            val (status, store) = statusOver(emptyMap())

            store.supporterActive = true

            assertTrue(status.active.value)
        }
}
