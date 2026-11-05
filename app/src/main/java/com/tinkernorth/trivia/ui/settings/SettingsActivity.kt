// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.tinkernorth.trivia.BuildConfig
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivitySettingsBinding
import com.tinkernorth.trivia.source.store.CrashReportingStore
import com.tinkernorth.trivia.source.store.ServerState
import com.tinkernorth.trivia.source.store.SlideshowPreferences
import com.tinkernorth.trivia.source.store.SlideshowPreferencesStore
import com.tinkernorth.trivia.source.system.LOCAL_NETWORK_PERMISSION
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.source.update.UpdateNoticePhase
import com.tinkernorth.trivia.source.update.UpdateNoticeStatus
import com.tinkernorth.trivia.source.update.UpdateNotices
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.actAsSwitchFor
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.openLink
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import com.tinkernorth.trivia.ui.common.shortUrlOf
import com.tinkernorth.trivia.ui.common.statusColorOf
import com.tinkernorth.trivia.ui.update.openUpdate
import com.tinkernorth.trivia.ui.update.updateStatusLine
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Settings, reached from the main menu and from the pack list. SERVER shows the server in use, opens the
 * server dialog to change it, goes back to the default server while another is in use, and checks that
 * the server answers, saying how it went on the card itself. SLIDESHOW's rows of chips write the host's
 * choices straight to their store, which a trivia already playing follows. DIAGNOSTICS is the crash
 * reports switch, a card the remote presses. UPDATES shows only on the GitHub build, which checks for
 * updates: its switch, and a card that checks now or opens the release on offer. ABOUT
 * opens the Support screen, the privacy policy and the source code (as QR codes first on a TV) and the
 * open source licences, over the version.
 *
 * The focus starts on Change server. A server elsewhere on the local network needs the host's permission
 * on Android 17 and later, so Check connection asks for it first, as the pack list does before loading.
 */
@AndroidEntryPoint
class SettingsActivity : BaseScreenActivity() {
    @Inject lateinit var slideshow: SlideshowPreferencesStore

    @Inject lateinit var crashReporting: CrashReportingStore

    @Inject lateinit var updateNotices: UpdateNotices

    private val viewModel: SettingsViewModel by viewModels()
    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivitySettingsBinding
    private var serverDialog: AlertDialog? = null
    private var rendered = false

    // Whatever the host answers, the check runs: refused, its line says how to allow it.
    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.checkConnection() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivitySettingsBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        bindServerSection()
        bindSlideshowSection()
        bindDiagnosticsSection()
        bindUpdatesSection()
        bindAboutSection()
        observeWhileStarted(viewModel.uiState, ::render)
        // A server dialog that was open when the screen was made again opens again with what was typed.
        savedInstanceState?.getString(KEY_TYPED_ADDRESS)?.let(::openServerDialog)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val dialog = serverDialog?.takeIf { it.isShowing } ?: return
        outState.putString(KEY_TYPED_ADDRESS, dialog.typedServerAddress().orEmpty())
    }

    override fun onDestroy() {
        serverDialog?.dismiss()
        super.onDestroy()
    }

    private fun bindServerSection() {
        listOf(binding.cardChangeServer, binding.cardUseDefault, binding.cardCheckConnection).forEach { it.scaleOnFocus() }
        binding.tvUseDefault.text = useDefaultServerLine().resolve(ContextStringLookup(this))
        binding.cardChangeServer.setOnClickListener { openServerDialog(typed = null) }
        binding.cardUseDefault.setOnClickListener { viewModel.useDefaultServer() }
        binding.cardCheckConnection.setOnClickListener { checkConnection() }
    }

    // Observe-then-bind: the chips show the stored choices before any listener is there to write one back,
    // and a listener writes only a choice the store does not hold yet.
    private fun bindSlideshowSection() {
        labelSlideshowChips()
        showSlideshow(slideshow.state.value)
        binding.chipGroupMusic.onChosen(::musicForChip) { level ->
            if (level != slideshow.state.value.musicLevel) slideshow.setMusicLevel(level)
        }
        binding.chipGroupSeconds.onChosen(::secondsForChip) { choice ->
            if (choice.seconds != slideshow.state.value.secondsPerSlide) slideshow.setSecondsPerSlide(choice.seconds)
        }
        binding.chipGroupEnd.onChosen(::endForChip) { behaviour ->
            if (behaviour != slideshow.state.value.endBehaviour) slideshow.setEndBehaviour(behaviour)
        }
        binding.chipGroupTheme.onChosen(::themeForChip) { choice ->
            if (choice != slideshow.state.value.slideTheme) slideshow.setSlideTheme(choice)
        }
        observeWhileStarted(slideshow.state, ::showSlideshow)
    }

    private fun labelSlideshowChips() {
        SECONDS_CHIPS.forEach { (chipId, choice) ->
            val seconds = choice.seconds ?: return@forEach
            val chip = binding.chipGroupSeconds.findViewById<Chip>(chipId)
            chip.text = getString(R.string.settings_seconds_choice, seconds)
            chip.contentDescription = resources.getQuantityString(R.plurals.settings_seconds_choice_spoken, seconds, seconds)
        }
        val brand = getString(R.string.brand_tinkernorth)
        binding.chipThemeDark.text = getString(R.string.settings_theme_dark, brand)
        binding.chipThemeLight.text = getString(R.string.settings_theme_light, brand)
    }

    // ChipGroup.check does nothing for the chip already chosen, so showing the same choices again is free.
    private fun showSlideshow(preferences: SlideshowPreferences) {
        binding.chipGroupMusic.check(chipForMusic(preferences.musicLevel))
        binding.chipGroupSeconds.check(chipForSeconds(preferences.secondsPerSlide))
        binding.chipGroupEnd.check(chipForEnd(preferences.endBehaviour))
        binding.chipGroupTheme.check(chipForTheme(preferences.slideTheme))
    }

    // Observe-then-bind: the switch shows the stored choice before the card can change it, and only the
    // store moves the switch, so the first frame never writes the preference back.
    private fun bindDiagnosticsSection() {
        val card = binding.cardCrashReports
        binding.tvCrashReportsBody.text = getString(R.string.settings_crash_reports_body, getString(R.string.brand_tinkernorth))
        card.scaleOnFocus()
        card.actAsSwitchFor(binding.switchCrashReports)
        showCrashReports(crashReporting.state.value)
        binding.switchCrashReports.jumpDrawablesToCurrentState()
        card.setOnClickListener { crashReporting.setEnabled(!crashReporting.state.value) }
        observeWhileStarted(crashReporting.state, ::showCrashReports)
    }

    private fun showCrashReports(enabled: Boolean) {
        val alreadyShowing = binding.switchCrashReports.isChecked == enabled
        if (alreadyShowing) return
        binding.switchCrashReports.isChecked = enabled
    }

    // Dish's update section: the switch is a card the remote presses (observe-then-bind, as crash reports),
    // and the second card's words follow the check; picking it checks again, or opens the release on offer.
    private fun bindUpdatesSection() {
        val updates = binding.groupUpdates
        updates.root.isVisible = updateNotices.supported
        if (!updateNotices.supported) return
        listOf(updates.cardUpdateChecks, updates.cardUpdateStatus).forEach { it.scaleOnFocus() }
        updates.cardUpdateChecks.actAsSwitchFor(updates.switchUpdateChecks)
        // Set before the status is shown: setting a click listener makes a view clickable again.
        updates.cardUpdateStatus.setOnClickListener { onUpdateStatusPicked() }
        showUpdateStatus(updateNotices.status.value)
        updates.switchUpdateChecks.jumpDrawablesToCurrentState()
        updates.cardUpdateChecks.setOnClickListener { updateNotices.setChecksEnabled(!updateNotices.status.value.checksEnabled) }
        observeWhileStarted(updateNotices.status, ::showUpdateStatus)
    }

    private fun showUpdateStatus(status: UpdateNoticeStatus) {
        val updates = binding.groupUpdates
        if (updates.switchUpdateChecks.isChecked != status.checksEnabled) updates.switchUpdateChecks.isChecked = status.checksEnabled
        val line = updateStatusLine(status)
        updates.tvUpdateStatusTitle.setText(line.title)
        updates.tvUpdateStatusBody.text = line.versionArg?.let { getString(line.body, it) } ?: getString(line.body)
        // With checks off the card does nothing, and its line says so; it keeps the focus, as a pack that
        // cannot be played does, so the remote can read why.
        updates.cardUpdateStatus.isClickable = line.actionable
    }

    // The same card is the download link once a release is on offer.
    private fun onUpdateStatusPicked() {
        val status = updateNotices.status.value
        if (status.phase == UpdateNoticePhase.Available) openUpdate(status.downloadUrl) else updateNotices.checkNow()
    }

    private fun bindAboutSection() {
        val privacyPolicy = getString(R.string.url_privacy_policy)
        val sourceCode = getString(R.string.url_source_code)
        listOf(binding.cardSupport, binding.cardPrivacyPolicy, binding.cardSourceCode, binding.cardLicenses).forEach { it.scaleOnFocus() }
        binding.tvPrivacyPolicyUrl.text = shortUrlOf(privacyPolicy)
        binding.tvSourceCodeUrl.text = shortUrlOf(sourceCode)
        binding.cardSupport.setOnClickListener { nav.toDonate() }
        binding.cardPrivacyPolicy.setOnClickListener { openLink(privacyPolicy, getString(R.string.settings_privacy_policy)) }
        binding.cardSourceCode.setOnClickListener { openLink(sourceCode, getString(R.string.settings_source_code)) }
        binding.cardLicenses.setOnClickListener { nav.toLicenses() }
        binding.tvVersion.text = versionLineOf(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE).resolve(ContextStringLookup(this))
    }

    private fun openServerDialog(typed: String?) {
        serverDialog = showServerDialog(viewModel.server, typed, viewModel::changeServer, viewModel::useDefaultServer)
    }

    private fun checkConnection() {
        if (viewModel.serverNeedsLocalNetworkPermission && !hasLocalNetworkPermission(this)) {
            localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            viewModel.checkConnection()
        }
    }

    private fun render(state: SettingsUiState) {
        renderServer(state.server)
        renderCheck(state.check)
        // focusedByDefault places the first focus from API 26 only.
        if (!rendered || currentFocus == null) binding.cardChangeServer.requestFocus()
        rendered = true
    }

    private fun renderServer(server: ServerState) {
        binding.tvServerAddress.text = serverLineOf(server).resolve(ContextStringLookup(this))
        // Use the default server goes once it has done its job, and the focus moves to the server it chose
        // rather than to wherever the system puts it.
        val leavesWithFocus = server.isDefault && binding.cardUseDefault.hasFocus()
        binding.cardUseDefault.isVisible = !server.isDefault
        if (leavesWithFocus) binding.cardChangeServer.requestFocus()
    }

    private fun renderCheck(check: ConnectionCheck) {
        val line = connectionStatusOf(check)
        binding.tvConnectionStatus.isVisible = line != null
        if (line == null) return
        binding.tvConnectionStatus.text = line.text.resolve(ContextStringLookup(this))
        binding.tvConnectionStatus.setTextColor(getColor(statusColorOf(line.tone)))
    }

    private companion object {
        const val KEY_TYPED_ADDRESS = "typed_server_address"
    }
}

// Hands the row's chosen value to [onChoice] whenever the host picks another chip.
private fun <T : Any> ChipGroup.onChosen(
    valueOf: (Int?) -> T?,
    onChoice: (T) -> Unit,
) {
    setOnCheckedStateChangeListener { _, checkedIds -> valueOf(checkedIds.firstOrNull())?.let(onChoice) }
}
