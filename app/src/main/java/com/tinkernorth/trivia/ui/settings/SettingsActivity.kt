// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ActivitySettingsBinding
import com.tinkernorth.trivia.source.store.ServerState
import com.tinkernorth.trivia.source.system.LOCAL_NETWORK_PERMISSION
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint

/**
 * Settings, reached from the main menu and from the pack list. SERVER shows the server in use, opens the
 * server dialog to change it, goes back to the default server while another is in use, and checks that
 * the server answers, saying how it went on the card itself.
 *
 * The focus starts on Change server. A server elsewhere on the local network needs the host's permission
 * on Android 17 and later, so Check connection asks for it first, as the pack list does before loading.
 */
@AndroidEntryPoint
class SettingsActivity : BaseScreenActivity() {
    private val viewModel: SettingsViewModel by viewModels()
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
