// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.app.Activity
import com.tinkernorth.trivia.architecture.testing.MainDispatcherRule
import com.tinkernorth.trivia.source.billing.BillingAvailability
import com.tinkernorth.trivia.source.billing.FakeBillingGateway
import com.tinkernorth.trivia.source.billing.FakeSupporterPlanMemory
import com.tinkernorth.trivia.source.billing.PurchaseEvent
import com.tinkernorth.trivia.source.billing.TipJarNotice
import com.tinkernorth.trivia.source.billing.TipJarSource
import com.tinkernorth.trivia.source.billing.ownedPlan
import com.tinkernorth.trivia.source.billing.ownedTip
import com.tinkernorth.trivia.source.billing.plan
import com.tinkernorth.trivia.source.billing.tip
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DonateViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val gateway = FakeBillingGateway()
    private val memory = FakeSupporterPlanMemory()

    // The tip jar's event collector has to be subscribed before a test emits, as in TipJarSourceTest.
    private fun TestScope.tipJar() = TipJarSource(gateway, backgroundScope, memory).also { runCurrent() }

    private fun TestScope.viewModel(tipJar: TipJarSource = tipJar()) =
        DonateViewModel(tipJar).also { viewModel -> backgroundScope.launch { viewModel.ui.collect {} } }

    @Test
    fun `creating the view model opens the tip jar`() =
        runTest(main.dispatcher.scheduler) {
            gateway.catalogResult = listOf(tip("tip_5", 5_000_000))
            val viewModel = viewModel()
            advanceUntilIdle()

            assertEquals(1, gateway.connectCalls)
            assertEquals(BillingAvailability.READY, viewModel.ui.value.availability)
            assertEquals(
                listOf("tip_5"),
                viewModel.ui.value.tips
                    .map { it.productId },
            )
        }

    @Test
    fun `an active plan reads as supporter and its thanks stays on the screen`() =
        runTest(main.dispatcher.scheduler) {
            val tipJar = tipJar()
            val viewModel = viewModel(tipJar)
            advanceUntilIdle()
            assertFalse(viewModel.ui.value.supporterActive)

            gateway.events.emit(PurchaseEvent.Completed(ownedPlan("plan-token")))
            advanceUntilIdle()

            assertTrue(viewModel.ui.value.supporterActive)
            assertNull(viewModel.ui.value.supporterPlan)
            assertEquals(DonateNotice.FromPlay(TipJarNotice.ThankedForMonthly), viewModel.ui.value.notice)
            assertNull("the tip jar hands the notice over once", tipJar.state.value.notice)
        }

    @Test
    fun `a newer notice replaces the one on the screen`() =
        runTest(main.dispatcher.scheduler) {
            val viewModel = viewModel()
            advanceUntilIdle()

            gateway.events.emit(PurchaseEvent.Pending)
            advanceUntilIdle()
            assertEquals(DonateNotice.FromPlay(TipJarNotice.PaymentPending), viewModel.ui.value.notice)

            gateway.events.emit(PurchaseEvent.Completed(ownedTip("tip-token")))
            advanceUntilIdle()
            assertEquals(DonateNotice.FromPlay(TipJarNotice.ThankedForTip), viewModel.ui.value.notice)
        }

    @Test
    fun `what Google Play said while no screen was up shows on the next one`() =
        runTest(main.dispatcher.scheduler) {
            val tipJar = tipJar()
            gateway.events.emit(PurchaseEvent.Failed(responseCode = 6))
            runCurrent()

            val viewModel = viewModel(tipJar)
            advanceUntilIdle()

            assertEquals(DonateNotice.FromPlay(TipJarNotice.Failed(6)), viewModel.ui.value.notice)
            assertNull(tipJar.state.value.notice)
        }

    @Test
    fun `a remembered plan reaches the screen with its tier`() =
        runTest(main.dispatcher.scheduler) {
            gateway.catalogResult = listOf(plan("monthly-5", 5_000_000))
            gateway.owned = listOf(ownedPlan("plan-token", acknowledged = true))
            memory.remember("plan-token", "monthly-5")
            val viewModel = viewModel()
            advanceUntilIdle()

            assertTrue(viewModel.ui.value.supporterActive)
            assertEquals(
                "monthly-5",
                viewModel.ui.value.supporterPlan
                    ?.basePlanId,
            )
        }

    @Test
    fun `buying forwards the tier to the store and clears what the screen said before`() =
        runTest(main.dispatcher.scheduler) {
            val viewModel = viewModel()
            gateway.events.emit(PurchaseEvent.Completed(ownedTip("tip-token")))
            advanceUntilIdle()
            val tier = tip("tip_10", 10_000_000)

            assertTrue(viewModel.buy(mockk<Activity>(), tier))
            advanceUntilIdle()

            assertEquals(tier, gateway.launches.single().tier)
            assertNull(viewModel.ui.value.notice)
        }

    @Test
    fun `a purchase Google Play will not start is said on the screen`() =
        runTest(main.dispatcher.scheduler) {
            gateway.launchResult = false
            val viewModel = viewModel()
            advanceUntilIdle()

            assertFalse(viewModel.buy(mockk<Activity>(), tip("tip_10", 10_000_000)))
            advanceUntilIdle()

            assertEquals(DonateNotice.LaunchRefused, viewModel.ui.value.notice)
        }
}
