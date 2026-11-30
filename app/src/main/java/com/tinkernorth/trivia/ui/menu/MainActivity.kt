// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ActivityMainBinding
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import com.tinkernorth.trivia.ui.donate.DonatePill
import com.tinkernorth.trivia.ui.update.UpdatePill
import com.tinkernorth.trivia.ui.update.openUpdate
import dagger.hilt.android.AndroidEntryPoint

/**
 * The main menu, the app's launcher screen: Resume (with Start over beside it) and Stop trivia while a
 * trivia is kept for later, then Start new trivia, Settings and Support. Back leaves the app as from
 * any launcher screen. The support reminder row, and over it the update notice while a newer release is
 * on offer, stand at the foot of the brand column on a TV and under the cards on a phone; neither takes the
 * first focus, and Not now or Skip this version hands the focus back to the cards.
 *
 * The focus starts on Resume when there is a trivia to resume and on Start new trivia otherwise; when
 * Stop takes Resume away, the focus moves to Start new trivia rather than to wherever the system puts it.
 * Leaving the player for the menu makes the menu again (TriviaNavigator.toMainMenu), so the first focus
 * is always the one a menu opening fresh gets.
 */
@AndroidEntryPoint
class MainActivity : BaseScreenActivity() {
    private val viewModel: MainMenuViewModel by viewModels()
    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivityMainBinding
    private lateinit var donatePill: DonatePill
    private lateinit var updatePill: UpdatePill

    // Whether the last render showed a kept trivia; null before the first render.
    private var showedResume: Boolean? = null
    private var confirmation: AlertDialog? = null

    private val clockChanges =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) = viewModel.onClockChanged()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate so core-splashscreen can swap Theme.App.Starting
        // (declared in the manifest) for Theme.Trivia (postSplashScreenTheme) before any view
        // inflates against the wrong attrs.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityMainBinding::inflate)
        bindCards()
        donatePill = DonatePill(binding.donatePill, onSupport = nav::toDonate, onNotNow = ::putOffSupportReminder)
        updatePill = UpdatePill(binding.updatePill, onDownload = { openUpdate(it) }, onSkip = ::skipUpdate)
        observeWhileStarted(viewModel.uiState, ::render)
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, clockChanges, IntentFilter(Intent.ACTION_TIME_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        viewModel.onClockChanged()
    }

    override fun onStop() {
        unregisterReceiver(clockChanges)
        super.onStop()
    }

    override fun onDestroy() {
        confirmation?.dismiss()
        super.onDestroy()
    }

    private fun bindCards() {
        val cards = binding
        listOf(cards.cardResume, cards.cardStartOver, cards.cardStartNew, cards.cardStop, cards.cardSettings, cards.cardSupport)
            .forEach { it.scaleOnFocus() }
        cards.cardResume.setOnClickListener { resume() }
        cards.cardStartOver.setOnClickListener { confirmStartOver() }
        cards.cardStartNew.setOnClickListener { nav.toPackList() }
        cards.cardStop.setOnClickListener { confirmStop() }
        cards.cardSettings.setOnClickListener { nav.toSettings() }
        cards.cardSupport.setOnClickListener { nav.toDonate() }
    }

    private fun render(state: MainMenuUiState) {
        val resume = state.resume
        val focusOnKept = binding.rowResume.hasFocus() || binding.cardStop.hasFocus()
        binding.rowResume.isVisible = resume != null
        binding.cardStop.isVisible = resume != null
        binding.cardStartOver.isVisible = resume?.canStartOver == true
        val strings = ContextStringLookup(this)
        binding.resumeDetails.tvResumePack.text = resume?.packTitle
        binding.resumeDetails.tvResumeStatus.text = resume?.status?.resolve(strings)
        binding.resumeDetails.tvResumePosition.text = resume?.position?.resolve(strings)
        binding.resumeDetails.tvResumePosition.isVisible = resume?.position != null
        donatePill.render(state.supportReminder)
        updatePill.render(state.update)
        val before = showedResume
        showedResume = resume != null
        when {
            // focusedByDefault places the static default from API 26 only, and Resume comes and goes.
            before == null || currentFocus == null -> focusFirstCard()
            before && resume == null && focusOnKept -> binding.cardStartNew.requestFocus()
        }
    }

    private fun focusFirstCard() {
        val first = if (showedResume == true) binding.cardResume else binding.cardStartNew
        first.requestFocus()
    }

    // The focus leaves the reminder before it slides away, for the card a menu opening fresh focuses.
    private fun putOffSupportReminder() {
        focusFirstCard()
        viewModel.putOffSupportReminder()
    }

    // The focus leaves the notice before it slides away, as it does the reminder's.
    private fun skipUpdate() {
        focusFirstCard()
        viewModel.skipUpdate()
    }

    private fun resume() {
        viewModel.resume()
        nav.toPlayer()
    }

    private fun confirmStartOver() {
        val packTitle =
            viewModel.uiState.value.resume
                ?.packTitle ?: return
        confirmation =
            showStartOverDialog(packTitle) {
                viewModel.startOver()
                nav.toPlayer()
            }
    }

    // Start new trivia takes the focus before Stop trivia and Resume leave the screen, so the focus
    // never drops to nothing on the way.
    private fun confirmStop() {
        confirmation =
            showStopDialog {
                binding.cardStartNew.requestFocus()
                viewModel.stop()
            }
    }
}
