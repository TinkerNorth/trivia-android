// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.os.Bundle
import androidx.activity.viewModels
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import com.google.android.material.chip.ChipGroup
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityDonateBinding
import com.tinkernorth.trivia.databinding.DonateTierButtonBinding
import com.tinkernorth.trivia.databinding.DonateTierButtonCurrentBinding
import com.tinkernorth.trivia.source.billing.SUBSCRIPTION_PRODUCT_ID
import com.tinkernorth.trivia.source.billing.Tier
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.StatusLine
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.openLink
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scrollsTextWithDpad
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import com.tinkernorth.trivia.ui.common.statusColorOf
import dagger.hilt.android.AndroidEntryPoint

/**
 * The Support screen of the Google Play build: tips through Google Play's billing system, once or every
 * month, as Google Play's Payments policy asks of an app it distributes. The prices are Google Play's own; a
 * monthly supporter sees the plan, marked among the others, and the way to manage or cancel it in Google
 * Play. A status line over the tips says what Google Play is doing and what it answered.
 *
 * On a TV the tips make the left column, the first one focused once Google Play's prices arrive, and why
 * support matters is on the right, in a card the remote scrolls, which has the focus while there is no tip
 * to pick; on a phone it is all one column.
 */
@AndroidEntryPoint
class DonateActivity : BaseScreenActivity() {
    private val viewModel: DonateViewModel by viewModels()
    private lateinit var binding: ActivityDonateBinding
    private var firstTipFocused = false
    private var refreshStoryFocus: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityDonateBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        // Only a TV's layout sets the story beside the tips, in a column of their own. A scroll view takes the
        // focus itself, and draws none, while nothing in it can; this column never does, so with no tip to
        // pick (Google Play not answered yet, or not on this device) the first focus goes to the story's card,
        // the one stop left for the remote.
        binding.donateWays?.isFocusable = false
        val story = binding.donateStory
        if (story != null) {
            refreshStoryFocus =
                binding.donateStoryPanel?.scrollsTextWithDpad(story) {
                    binding.tipTiers.isEmpty() && binding.planTiers.isEmpty() && !binding.supporterCard.root.isVisible
                }
        }
        binding.supporterCard.manageSubscription.setOnClickListener { openManageSubscription() }
        observeWhileStarted(viewModel.ui, ::render)
    }

    private fun render(ui: DonateUiState) {
        renderStatus(donateStatusOf(ui.availability, ui.notice))
        binding.tipOptions.isVisible = ui.tips.isNotEmpty()
        binding.monthlyOptions.isVisible = ui.plans.isNotEmpty()
        renderTiers(binding.tipTiers, ui.tips, null, Tier::formattedPrice)
        renderTiers(binding.planTiers, ui.plans, ui.supporterPlan?.basePlanId, ::monthly)
        binding.monthlyBody.setText(if (ui.supporterActive) R.string.donate_monthly_switch else R.string.donate_monthly_body)
        binding.supporterCard.root.isVisible = ui.supporterActive
        binding.supporterCard.supporterPlan.text =
            ui.supporterPlan?.let { getString(R.string.donate_supporter_plan, monthly(it)) }
                ?: getString(R.string.donate_supporter_plan_unknown)
        refreshStoryFocus?.invoke()
        focusFirstTip()
    }

    private fun renderStatus(line: StatusLine?) {
        binding.donateStatus.isVisible = line != null
        if (line == null) return
        binding.donateStatus.text = line.text.resolve(ContextStringLookup(this))
        binding.donateStatus.setTextColor(getColor(statusColorOf(line.tone)))
    }

    // The tips arrive when Google Play answers, after the first frame; the first one takes the focus then,
    // once, so a remote that has moved on is left where it is.
    private fun focusFirstTip() {
        if (firstTipFocused) return
        val first = binding.tipTiers.getChildAt(0) ?: return
        firstTipFocused = true
        first.requestFocus()
    }

    private fun monthly(tier: Tier): String = getString(R.string.donate_per_month, tier.formattedPrice)

    private fun renderTiers(
        group: ChipGroup,
        tiers: List<Tier>,
        currentPlanId: String?,
        label: (Tier) -> String,
    ) {
        val key = tiers to currentPlanId
        if (group.tag == key) return
        group.tag = key
        group.removeAllViews()
        tiers.forEach { tier ->
            if (currentPlanId != null && tier.basePlanId == currentPlanId) {
                val button = DonateTierButtonCurrentBinding.inflate(layoutInflater, group, false).root
                button.text = getString(R.string.donate_plan_current, label(tier))
                group.addView(button)
            } else {
                val button = DonateTierButtonBinding.inflate(layoutInflater, group, false).root
                button.text = label(tier)
                button.setOnClickListener { viewModel.buy(this, tier) }
                group.addView(button)
            }
        }
    }

    // Google Play's own page for the plan. A TV shows its QR code first, with the way there on the TV.
    private fun openManageSubscription() {
        val url = getString(R.string.url_play_subscriptions, SUBSCRIPTION_PRODUCT_ID, packageName)
        openLink(url, getString(R.string.donate_supporter_title), hint = R.string.donate_manage_hint)
    }
}
