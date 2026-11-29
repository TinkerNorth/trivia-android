// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.billing

import android.app.Activity
import android.util.Log
import com.tinkernorth.trivia.architecture.abstracts.AbstractStateSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

enum class BillingAvailability { IDLE, CONNECTING, READY, UNAVAILABLE }

sealed interface TipJarNotice {
    data object PaymentPending : TipJarNotice

    data object ThankedForTip : TipJarNotice

    data object ThankedForMonthly : TipJarNotice

    data class Failed(
        val responseCode: Int,
    ) : TipJarNotice
}

data class TipJarState(
    val availability: BillingAvailability = BillingAvailability.IDLE,
    val tips: List<Tier> = emptyList(),
    val plans: List<Tier> = emptyList(),
    val supporter: OwnedPurchase? = null,
    val supporterPlanId: String? = null,
    val notice: TipJarNotice? = null,
)

// Nothing here talks to Play until the donate screen calls [open] or a cached supporter is
// re-verified once per launch; the stream path never pays for it.
@Singleton
class TipJarSource
    @Inject
    constructor(
        private val gateway: BillingGateway,
        private val scope: CoroutineScope,
        private val memory: SupporterPlanMemory,
    ) : AbstractStateSource<TipJarState>(TipJarState()) {
        private val settlementLock = Mutex()
        private var retry: Job? = null
        private var awaitingNotice: OwnedPurchase? = null
        private var opening: Job? = null
        private var verifying: Job? = null

        init {
            gateway.purchaseEvents.onEach(::onPurchaseEvent).launchIn(scope)
        }

        fun open() {
            if (opening?.isActive == true) return
            if (state.value.availability != BillingAvailability.READY) {
                setState { it.copy(availability = BillingAvailability.CONNECTING) }
            }
            opening =
                scope.launch {
                    val tiers =
                        runCatching {
                            if (gateway.connect()) {
                                reconcile()
                                gateway.catalog(TIP_PRODUCT_IDS, SUBSCRIPTION_PRODUCT_ID)
                            } else {
                                null
                            }
                        }.getOrElse { failure ->
                            if (failure is CancellationException) throw failure
                            Log.w(TAG, "catalog query failed: ${failure.message}", failure)
                            null
                        }
                    if (tiers == null) {
                        setState { it.copy(availability = BillingAvailability.UNAVAILABLE, tips = emptyList(), plans = emptyList()) }
                        return@launch
                    }
                    setState {
                        it.copy(
                            availability = if (tiers.isEmpty()) BillingAvailability.UNAVAILABLE else BillingAvailability.READY,
                            tips = tiers.filter { tier -> tier.kind == TierKind.TIP }.sortedBy(Tier::priceMicros),
                            plans = tiers.filter { tier -> tier.kind == TierKind.MONTHLY }.sortedBy(Tier::priceMicros),
                        )
                    }
                }
        }

        fun verifySupporter() {
            if (verifying != null || opening != null) return
            verifying =
                scope.launch {
                    reconnectAndReconcile()
                    if (memory.settlementPending) retrySettlement()
                }
        }

        fun purchase(
            activity: Activity,
            tier: Tier,
        ): Boolean {
            val replacing = state.value.supporter?.takeIf { tier.kind == TierKind.MONTHLY }
            val alreadyPending = memory.settlementPending
            memory.settlementPending = true
            val launched = gateway.launchPurchase(activity, tier, replacing)
            if (!launched) memory.settlementPending = alreadyPending
            if (launched && tier.kind == TierKind.MONTHLY) tier.basePlanId?.let { memory.expect(it, replacing?.token) }
            return launched
        }

        fun dismissNotice() {
            setState { it.copy(notice = null) }
        }

        // Play refunds anything left unacknowledged for three days, so every visit settles what an
        // interrupted flow may have left behind before the user sees the buttons.
        private suspend fun reconcile() =
            settlementLock.withLock {
                val owned = gateway.ownedPurchases() ?: return@withLock
                val confirmed = owned.filterNot(OwnedPurchase::pending).filter { settle(it) }
                memory.settlementPending = confirmed.size != owned.size
                if (memory.settlementPending) retrySettlement()
                val supporter = confirmed.firstOrNull { kindOf(it) == TierKind.MONTHLY }
                val awaiting = owned.any { kindOf(it) == TierKind.MONTHLY && it !in confirmed }
                settleExpectation(supporter, awaiting)
                memory.supporterActive = supporter != null
                val settledNotice =
                    awaitingNotice?.takeIf { waiting -> confirmed.any { it.token == waiting.token } }?.let {
                        awaitingNotice = null
                        if (kindOf(it) == TierKind.MONTHLY) TipJarNotice.ThankedForMonthly else TipJarNotice.ThankedForTip
                    }
                setState {
                    it.copy(
                        notice = settledNotice ?: it.notice,
                        supporter = supporter?.copy(acknowledged = true),
                        supporterPlanId = supporter?.let { purchase -> memory.planFor(purchase.token) },
                    )
                }
            }

        // Play owns the durable list of outstanding transactions. Re-query it after an interruption,
        // including when a settlement succeeded at Play but its reply never reached the device.
        private fun retrySettlement() {
            if (retry?.isActive == true) return
            retry =
                scope.launch {
                    var delayMs = FIRST_RETRY_MS
                    while (memory.settlementPending) {
                        delay(delayMs)
                        reconnectAndReconcile()
                        delayMs = (delayMs * 2).coerceAtMost(MAX_RETRY_MS)
                    }
                }
        }

        // A plan change that completed while the process was gone still lands on the token it produced.
        private fun settleExpectation(
            supporter: OwnedPurchase?,
            awaiting: Boolean,
        ) {
            val expected = memory.expected() ?: return
            if (awaiting) return
            if (supporter != null && supporter.token != expected.replacingToken) memory.remember(supporter.token, expected.basePlanId)
            memory.forgetExpected()
        }

        private suspend fun reconnectAndReconcile() {
            runCatching { if (gateway.connect()) reconcile() }
                .onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "Purchase reconciliation could not reach Google Play")
                }
        }

        private suspend fun settle(purchase: OwnedPurchase): Boolean =
            when (kindOf(purchase)) {
                TierKind.TIP -> gateway.consume(purchase.token)
                TierKind.MONTHLY -> purchase.acknowledged || gateway.acknowledge(purchase.token)
            }

        private suspend fun onPurchaseEvent(event: PurchaseEvent) {
            when (event) {
                PurchaseEvent.Pending -> {
                    memory.settlementPending = true
                    setState { it.copy(notice = TipJarNotice.PaymentPending) }
                    retrySettlement()
                }
                PurchaseEvent.Cancelled -> memory.forgetExpected()
                is PurchaseEvent.Failed -> {
                    memory.forgetExpected()
                    setState { it.copy(notice = TipJarNotice.Failed(event.responseCode)) }
                }
                is PurchaseEvent.Completed ->
                    settlementLock.withLock {
                        memory.settlementPending = true
                        if (!settle(event.purchase)) {
                            awaitingNotice = event.purchase
                            setState { it.copy(notice = TipJarNotice.PaymentPending) }
                            retrySettlement()
                            return@withLock
                        }
                        // Another purchase may be unfinished. Clear the marker only after checking Play.
                        retrySettlement()
                        if (kindOf(event.purchase) == TierKind.MONTHLY) {
                            memory.expected()?.let { memory.remember(event.purchase.token, it.basePlanId) }
                            memory.forgetExpected()
                            memory.supporterActive = true
                            val purchase = event.purchase.copy(acknowledged = true)
                            setState {
                                it.copy(
                                    supporter = purchase,
                                    supporterPlanId = memory.planFor(purchase.token),
                                    notice = TipJarNotice.ThankedForMonthly,
                                )
                            }
                        } else {
                            setState { it.copy(notice = TipJarNotice.ThankedForTip) }
                        }
                    }
            }
        }

        private fun kindOf(purchase: OwnedPurchase): TierKind =
            if (SUBSCRIPTION_PRODUCT_ID in purchase.productIds) TierKind.MONTHLY else TierKind.TIP

        private companion object {
            private const val FIRST_RETRY_MS = 5_000L
            private const val MAX_RETRY_MS = 15 * 60_000L
            private const val TAG = "TipJarSource"
        }
    }
