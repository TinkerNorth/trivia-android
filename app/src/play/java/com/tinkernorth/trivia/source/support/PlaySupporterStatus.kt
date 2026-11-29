// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.support

import com.tinkernorth.trivia.source.billing.TipJarSource
import com.tinkernorth.trivia.source.store.SupporterPlanStore
import dagger.Lazy
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The Google Play build's supporter: the flag SupporterPlanStore keeps, which the Support screen refreshes on
 * every visit and a purchase sets at once. A device that last saw a plan asks Google Play again once per
 * launch, so a plan cancelled elsewhere lets the reminder back; one with an unfinished purchase checks it again. Other devices do not talk to
 * Google Play at all.
 */
@Singleton
class PlaySupporterStatus
    @Inject
    constructor(
        store: SupporterPlanStore,
        tipJar: Lazy<TipJarSource>,
    ) : SupporterStatus {
        override val active: StateFlow<Boolean> = store.active

        init {
            if (store.active.value || store.settlementPending) tipJar.get().verifySupporter()
        }
    }
