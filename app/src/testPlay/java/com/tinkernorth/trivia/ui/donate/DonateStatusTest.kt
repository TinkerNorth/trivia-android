// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.source.billing.BillingAvailability
import com.tinkernorth.trivia.source.billing.TipJarNotice
import com.tinkernorth.trivia.ui.common.StatusLine
import com.tinkernorth.trivia.ui.common.StatusTone
import com.tinkernorth.trivia.ui.common.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The status line over the tips, in place of the banners the app does not have.
class DonateStatusTest {
    private fun line(
        text: Int,
        tone: StatusTone,
    ) = StatusLine(UiText.Res(text), tone)

    @Test
    fun `the line says Google Play is being asked until it answers`() {
        val asking = line(R.string.donate_loading, StatusTone.Pending)
        assertEquals(asking, donateStatusOf(BillingAvailability.IDLE, notice = null))
        assertEquals(asking, donateStatusOf(BillingAvailability.CONNECTING, notice = null))
    }

    @Test
    fun `a device without Google Play billing is told so, and a ready one shows no line`() {
        assertEquals(line(R.string.donate_unavailable, StatusTone.Failure), donateStatusOf(BillingAvailability.UNAVAILABLE, notice = null))
        assertNull(donateStatusOf(BillingAvailability.READY, notice = null))
    }

    @Test
    fun `what Google Play answered about a purchase is said in its own tone`() {
        fun lineFor(notice: TipJarNotice) = donateStatusOf(BillingAvailability.READY, DonateNotice.FromPlay(notice))

        assertEquals(line(R.string.donate_pending, StatusTone.Pending), lineFor(TipJarNotice.PaymentPending))
        assertEquals(line(R.string.donate_thanks_tip, StatusTone.Success), lineFor(TipJarNotice.ThankedForTip))
        assertEquals(line(R.string.donate_thanks_monthly, StatusTone.Success), lineFor(TipJarNotice.ThankedForMonthly))
        assertEquals(
            StatusLine(UiText.Res(R.string.donate_error_code, listOf(7)), StatusTone.Failure),
            lineFor(TipJarNotice.Failed(responseCode = 7)),
        )
    }

    @Test
    fun `a purchase Google Play would not start says nothing was charged`() {
        assertEquals(line(R.string.donate_error, StatusTone.Failure), donateStatusOf(BillingAvailability.READY, DonateNotice.LaunchRefused))
    }

    @Test
    fun `the last purchase's word stays even when Google Play is asked again`() {
        assertEquals(
            line(R.string.donate_thanks_tip, StatusTone.Success),
            donateStatusOf(BillingAvailability.CONNECTING, DonateNotice.FromPlay(TipJarNotice.ThankedForTip)),
        )
    }
}
