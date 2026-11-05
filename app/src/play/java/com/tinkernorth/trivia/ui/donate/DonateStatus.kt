// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.source.billing.BillingAvailability
import com.tinkernorth.trivia.source.billing.TipJarNotice
import com.tinkernorth.trivia.ui.common.StatusLine
import com.tinkernorth.trivia.ui.common.StatusTone
import com.tinkernorth.trivia.ui.common.UiText

/**
 * The status line over the tips: what Google Play last said about a purchase, else that it is being asked
 * or cannot be reached; nothing once its prices are in and nothing has happened since.
 */
fun donateStatusOf(
    availability: BillingAvailability,
    notice: DonateNotice?,
): StatusLine? = notice?.let(::noticeLineOf) ?: availabilityLineOf(availability)

private fun noticeLineOf(notice: DonateNotice): StatusLine =
    when (notice) {
        DonateNotice.LaunchRefused -> line(R.string.donate_error, StatusTone.Failure)
        is DonateNotice.FromPlay -> playLineOf(notice.notice)
    }

private fun playLineOf(notice: TipJarNotice): StatusLine =
    when (notice) {
        TipJarNotice.PaymentPending -> line(R.string.donate_pending, StatusTone.Pending)
        TipJarNotice.ThankedForTip -> line(R.string.donate_thanks_tip, StatusTone.Success)
        TipJarNotice.ThankedForMonthly -> line(R.string.donate_thanks_monthly, StatusTone.Success)
        is TipJarNotice.Failed -> StatusLine(UiText.Res(R.string.donate_error_code, listOf(notice.responseCode)), StatusTone.Failure)
    }

private fun availabilityLineOf(availability: BillingAvailability): StatusLine? =
    when (availability) {
        BillingAvailability.IDLE, BillingAvailability.CONNECTING -> line(R.string.donate_loading, StatusTone.Pending)
        BillingAvailability.UNAVAILABLE -> line(R.string.donate_unavailable, StatusTone.Failure)
        BillingAvailability.READY -> null
    }

private fun line(
    text: Int,
    tone: StatusTone,
): StatusLine = StatusLine(UiText.Res(text), tone)
