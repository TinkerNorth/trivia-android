// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import com.tinkernorth.trivia.source.billing.ExpectedPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The supporter flag the support reminder reads and the plan memory the tip jar keeps live in the backup
 * schema's own file and keys: a renamed file or key would orphan every supporter.
 */
class SupporterPlanStoreTest {
    @Test
    fun `a fresh install is not a supporter`() {
        val (ctx, _) = mapBackedPrefs()

        val store = SupporterPlanStore(ctx)

        assertFalse(store.supporterActive)
        assertFalse(store.active.value)
    }

    @Test
    fun `the flag the store records is the one a later start reads`() {
        val (ctx, _) = mapBackedPrefs()
        SupporterPlanStore(ctx).supporterActive = true

        assertTrue(SupporterPlanStore(ctx).active.value)
    }

    @Test
    fun `the flag lives under the backed-up key in the user preferences file`() {
        val (ctx, backing) = mapBackedPrefs()

        SupporterPlanStore(ctx).supporterActive = true

        assertEquals(true, backing["supporter_active"])
        verifyOnlyPrefsFile(ctx, USER_PREFERENCES_FILE)
    }

    @Test
    fun `the start reads the flag under the backed-up key`() {
        val (ctx, _) = mapBackedPrefs(mutableMapOf("supporter_active" to true))

        assertTrue(SupporterPlanStore(ctx).active.value)
        verifyOnlyPrefsFile(ctx, USER_PREFERENCES_FILE)
    }

    @Test
    fun `the published flag follows a plan bought and a plan lapsed`() {
        val (ctx, _) = mapBackedPrefs()
        val store = SupporterPlanStore(ctx)

        store.supporterActive = true
        assertTrue(store.active.value)

        store.supporterActive = false
        assertFalse(store.active.value)
        assertFalse(SupporterPlanStore(ctx).active.value)
    }

    @Test
    fun `a damaged flag reads as no plan rather than a crash`() {
        val (ctx, _) = mapBackedPrefs(mutableMapOf("supporter_active" to "yes"))

        assertFalse(SupporterPlanStore(ctx).active.value)
    }

    @Test
    fun `a plan is remembered for the purchase that bought it and no other`() {
        val (ctx, backing) = mapBackedPrefs()
        val store = SupporterPlanStore(ctx)

        store.remember("plan-token", "monthly-5")

        assertEquals("monthly-5", store.planFor("plan-token"))
        assertNull(store.planFor("another-token"))
        assertEquals("plan-token", backing["supporter_plan_token"])
        assertEquals("monthly-5", backing["supporter_plan_id"])
    }

    @Test
    fun `an expected plan change is kept until it is forgotten`() {
        val (ctx, backing) = mapBackedPrefs()
        val store = SupporterPlanStore(ctx)

        store.expect("monthly-25", replacingToken = "plan-token")
        assertEquals(ExpectedPlan("monthly-25", "plan-token"), SupporterPlanStore(ctx).expected())
        assertEquals("monthly-25", backing["supporter_plan_expected"])
        assertEquals("plan-token", backing["supporter_plan_expected_from"])

        store.forgetExpected()
        assertNull(store.expected())
        assertFalse(backing.containsKey("supporter_plan_expected"))
    }
}
