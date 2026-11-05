// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityDonateBinding
import com.tinkernorth.trivia.databinding.DonateRailCardBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.openLink
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import com.tinkernorth.trivia.ui.common.scrollsTextWithDpad
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import com.tinkernorth.trivia.ui.common.shortUrlOf
import dagger.hilt.android.AndroidEntryPoint

/**
 * The Support screen of the GitHub build: the ways to leave a tip outside any app store, GitHub Sponsors
 * first (the recommended one, also the main button), then Ko-fi and Buy Me a Coffee. Each opens as a link:
 * a TV shows its QR code first, since most TVs have no browser, and a phone opens it in the browser.
 *
 * On a TV the page that lists every way, tinkernorth.com/donate, stands at the top as a QR code with its
 * short address beside the main button, which has the focus, and why support matters is on the right, in a
 * card the remote scrolls; on a phone it is all one column.
 */
@AndroidEntryPoint
class DonateActivity : BaseScreenActivity() {
    private lateinit var binding: ActivityDonateBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityDonateBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        // Only a TV's layout sets the story beside the ways, with the page's QR code over them.
        val story = binding.donateStory
        if (story != null) binding.donateStoryPanel?.scrollsTextWithDpad(story)
        bindSupportPage()
        bindCta()
        bindRails()
        // focusedByDefault places the first focus from API 26 only.
        binding.btnDonateCta.requestFocus()
    }

    private fun bindSupportPage() {
        val page = getString(R.string.url_donate_page)
        binding.donatePageQr?.setContent(page)
        binding.donatePageUrl?.text = shortUrlOf(page)
    }

    private fun bindCta() {
        val sponsors = getString(R.string.donate_rail_sponsors_name)
        binding.btnDonateCta.text = getString(R.string.donate_cta_recommended, sponsors)
        binding.btnDonateCta.setOnClickListener { openLink(getString(R.string.url_sponsors), sponsors) }
    }

    private fun bindRails() {
        bindRail(
            binding.railSponsors,
            nameRes = R.string.donate_rail_sponsors_name,
            blurbRes = R.string.donate_tier_sponsors_blurb,
            cadenceRes = R.string.donate_cadence_recurring,
            currenciesRes = R.string.donate_tier_sponsors_currencies,
            urlRes = R.string.url_sponsors,
            recommended = true,
        )
        bindRail(
            binding.railKofi,
            nameRes = R.string.donate_rail_kofi_name,
            blurbRes = R.string.donate_tier_kofi_blurb,
            cadenceRes = R.string.donate_cadence_one_time,
            currenciesRes = R.string.donate_tier_kofi_currencies,
            urlRes = R.string.url_kofi,
            recommended = false,
        )
        bindRail(
            binding.railBmac,
            nameRes = R.string.donate_rail_bmac_name,
            blurbRes = R.string.donate_tier_bmac_blurb,
            cadenceRes = R.string.donate_cadence_either,
            currenciesRes = R.string.donate_tier_bmac_currencies,
            urlRes = R.string.url_bmac,
            recommended = false,
        )
    }

    private fun bindRail(
        row: DonateRailCardBinding,
        @StringRes nameRes: Int,
        @StringRes blurbRes: Int,
        @StringRes cadenceRes: Int,
        @StringRes currenciesRes: Int,
        @StringRes urlRes: Int,
        recommended: Boolean,
    ) {
        val name = getString(nameRes)
        row.donateRailTitle.text = name
        row.donateRailBlurb.setText(blurbRes)
        row.donateRailCadenceValue.setText(cadenceRes)
        row.donateRailPaysValue.setText(currenciesRes)
        row.donateRailVisit.text = getString(R.string.donate_visit, name)
        row.donateRailBadge.isVisible = recommended
        row.root.scaleOnFocus()
        row.root.setOnClickListener { openLink(getString(urlRes), name) }
    }
}
