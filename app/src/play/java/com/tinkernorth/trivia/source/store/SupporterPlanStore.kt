// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.tinkernorth.trivia.source.billing.ExpectedPlan
import com.tinkernorth.trivia.source.billing.SupporterPlanMemory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFS_NAME = "user_preferences"
private const val KEY_SETTLEMENT_PENDING = "settlement_pending"
private const val KEY_TOKEN = "supporter_plan_token"
private const val KEY_PLAN = "supporter_plan_id"
private const val KEY_ACTIVE = "supporter_active"
private const val KEY_EXPECTED_PLAN = "supporter_plan_expected"
private const val KEY_EXPECTED_FROM = "supporter_plan_expected_from"

/**
 * What the device remembers of the host's monthly plan, in the cloud-backed user preferences: whether a
 * plan is active, which base plan a purchase token bought (Play reports only the product), and a plan
 * change on its way. The active flag is also published as [active], so the support reminder steps aside
 * the moment a plan is bought, on whichever screen shows it.
 */
@Singleton
class SupporterPlanStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SupporterPlanMemory {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private val activeFlag = MutableStateFlow(readFlag(prefs, KEY_ACTIVE))

        val active: StateFlow<Boolean> = activeFlag.asStateFlow()

        override var settlementPending: Boolean
            get() = readFlag(prefs, KEY_SETTLEMENT_PENDING)
            set(value) {
                prefs.edit { putBoolean(KEY_SETTLEMENT_PENDING, value) }
            }

        override var supporterActive: Boolean
            get() = activeFlag.value
            set(value) {
                prefs.edit { putBoolean(KEY_ACTIVE, value) }
                activeFlag.value = value
            }

        override fun planFor(purchaseToken: String): String? =
            prefs.getString(KEY_PLAN, null)?.takeIf { prefs.getString(KEY_TOKEN, null) == purchaseToken }

        override fun remember(
            purchaseToken: String,
            basePlanId: String,
        ) {
            prefs.edit {
                putString(KEY_TOKEN, purchaseToken)
                putString(KEY_PLAN, basePlanId)
            }
        }

        override fun expect(
            basePlanId: String,
            replacingToken: String?,
        ) {
            prefs.edit {
                putString(KEY_EXPECTED_PLAN, basePlanId)
                putString(KEY_EXPECTED_FROM, replacingToken)
            }
        }

        override fun expected(): ExpectedPlan? =
            prefs.getString(KEY_EXPECTED_PLAN, null)?.let { ExpectedPlan(it, prefs.getString(KEY_EXPECTED_FROM, null)) }

        override fun forgetExpected() {
            prefs.edit {
                remove(KEY_EXPECTED_PLAN)
                remove(KEY_EXPECTED_FROM)
            }
        }
    }

// Read as the app starts, for the main menu: a value of another type under the key, which only a damaged
// file can hold, makes getBoolean throw, and reads as no plan rather than as a crash.
private fun readFlag(
    prefs: SharedPreferences,
    key: String,
): Boolean =
    try {
        prefs.getBoolean(key, false)
    } catch (_: ClassCastException) {
        false
    }
