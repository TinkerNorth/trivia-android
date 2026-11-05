// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.source.billing.BillingAvailability
import com.tinkernorth.trivia.source.billing.Tier
import com.tinkernorth.trivia.source.billing.TipJarNotice
import com.tinkernorth.trivia.source.billing.TipJarSource
import com.tinkernorth.trivia.source.billing.TipJarState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** What the screen last heard about a purchase: Google Play's word on it, or a purchase it would not start. */
sealed interface DonateNotice {
    data class FromPlay(
        val notice: TipJarNotice,
    ) : DonateNotice

    data object LaunchRefused : DonateNotice
}

data class DonateUiState(
    val availability: BillingAvailability,
    val tips: List<Tier>,
    val plans: List<Tier>,
    val supporterActive: Boolean,
    val supporterPlan: Tier?,
    val notice: DonateNotice?,
)

/**
 * The tip jar as the Support screen shows it. Making the screen opens the tip jar, which asks Google Play
 * for the prices and settles anything an interrupted purchase left behind. The app has no banner to show
 * a notice in and take away again, so the screen keeps what Google Play last said on its status line until
 * something newer replaces it: the tip jar hands each notice over once, and this screen holds it.
 */
@HiltViewModel
class DonateViewModel
    @Inject
    constructor(
        private val tipJar: TipJarSource,
    ) : ViewModel() {
        private val shown = MutableStateFlow<DonateNotice?>(null)

        val ui: StateFlow<DonateUiState> =
            combine(tipJar.state, shown) { state, notice -> state.toUi(notice) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), tipJar.state.value.toUi(shown.value))

        init {
            tipJar.open()
            tipJar.state
                .map { it.notice }
                .filterNotNull()
                .onEach { notice ->
                    shown.value = DonateNotice.FromPlay(notice)
                    tipJar.dismissNotice()
                }.launchIn(viewModelScope)
        }

        /** Starts Google Play's purchase of [tier]: false, and said on the status line, when Google Play would not. */
        fun buy(
            activity: Activity,
            tier: Tier,
        ): Boolean {
            val launched = tipJar.purchase(activity, tier)
            shown.value = if (launched) null else DonateNotice.LaunchRefused
            return launched
        }
    }

// A notice the tip jar still holds is already the screen's: it shows from the first frame.
private fun TipJarState.toUi(shown: DonateNotice?) =
    DonateUiState(
        availability = availability,
        tips = tips,
        plans = plans,
        supporterActive = supporter != null,
        supporterPlan = plans.firstOrNull { it.basePlanId == supporterPlanId },
        notice = notice?.let(DonateNotice::FromPlay) ?: shown,
    )
