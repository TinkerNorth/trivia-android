// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.os.Bundle
import android.view.MenuItem
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.view.children
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityPackListBinding
import com.tinkernorth.trivia.source.media.CoverLoader
import com.tinkernorth.trivia.source.system.LOCAL_NETWORK_PERMISSION
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Choose a pack, then a movie start time. The starter and saved questions stay usable during a server refresh. */
@AndroidEntryPoint
class PackListActivity : BaseScreenActivity() {
    @Inject lateinit var covers: CoverLoader

    private val viewModel: PackListViewModel by viewModels()
    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivityPackListBinding
    private lateinit var packs: PackAdapter
    private lateinit var defaultServer: MenuItem
    private var listFocused = false
    private var replaceDialog: AlertDialog? = null

    // Whatever the host answers, the list loads: refused, it says why and how to allow it.
    private val localNetworkPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityPackListBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        // AppCompat gives the title a single line. Let long translations use the toolbar's full height.
        binding.toolbar.children
            .filterIsInstance<TextView>()
            .firstOrNull { it.text == binding.toolbar.title }
            ?.setSingleLine(false)
        bindList()
        bindButtons()
        supportFragmentManager.setFragmentResultListener(MovieTimeDialog.RESULT, this) { _, result ->
            handleStart(viewModel.start(MovieTimeDialog.request(result)))
        }
        // A process-restored screen also needs to open the disk catalog if its source is new.
        if (savedInstanceState == null || viewModel.uiState.value.content == PackListContent.Loading) viewModel.refresh()
        observeWhileStarted(viewModel.uiState, ::render)
    }

    override fun onDestroy() {
        // The question is state and comes back with the screen; only its window goes with this one.
        replaceDialog?.dismiss()
        super.onDestroy()
    }

    private fun bindList() {
        packs = PackAdapter(ContextStringLookup(this), covers, lifecycleScope, ::pick)
        binding.packList.layoutManager = LinearLayoutManager(this)
        binding.packList.adapter = packs
    }

    private fun bindButtons() {
        defaultServer = binding.toolbar.menu.add(R.string.action_use_default_server)
        defaultServer.setOnMenuItemClickListener {
            viewModel.useDefaultServer()
            true
        }
        binding.btnRetry.setOnClickListener { loadPacks() }
        binding.btnOpenSettings.setOnClickListener { nav.toSettings() }
    }

    private fun loadPacks() {
        if (viewModel.serverNeedsLocalNetworkPermission && !hasLocalNetworkPermission(this)) {
            localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            viewModel.refresh()
        }
    }

    private fun pick(card: PackCard) {
        if (supportFragmentManager.findFragmentByTag(MovieTimeDialog.RESULT) == null) {
            MovieTimeDialog.forPack(card).show(supportFragmentManager, MovieTimeDialog.RESULT)
        }
    }

    private fun handleStart(result: StartResult) {
        when (result) {
            StartResult.Started -> nav.toPlayer()
            StartResult.Confirm -> Unit
            StartResult.Expired -> Toast.makeText(this, R.string.movie_time_passed, Toast.LENGTH_LONG).show()
            StartResult.Unavailable -> Toast.makeText(this, R.string.pack_changed, Toast.LENGTH_LONG).show()
        }
    }

    private fun render(state: PackListUiState) {
        val strings = ContextStringLookup(this)
        val failed = state.content as? PackListContent.Failed
        val stale = (state.content as? PackListContent.Ready)?.stale == true || (state.content as? PackListContent.Empty)?.stale == true
        binding.tvSource.text = state.source.resolve(strings)
        binding.tvProblem.text = state.problem?.resolve(strings)
        binding.tvProblem.isVisible = state.problem != null
        defaultServer.isVisible = failed?.canUseDefault == true
        binding.recovery.isVisible = failed != null || stale || state.content is PackListContent.Empty
        binding.btnRetry.isVisible = failed?.canRetry ?: true
        packs.submitList(state.cards) {
            if (!listFocused) {
                listFocused = true
                focusFirstCard()
            }
        }
        if (state.content is PackListContent.Ready) {
            lifecycleScope.launch { covers.retain(state.content.cards.mapNotNull(PackCard::cover)) }
        }
        renderReplace(state.replace)
    }

    private fun renderReplace(request: ReplaceRequest?) {
        if (request == null) {
            replaceDialog?.dismiss()
            replaceDialog = null
        } else if (replaceDialog?.isShowing != true) {
            replaceDialog = showReplaceDialog(request.keptTitle, { handleStart(viewModel.confirmReplace()) }, viewModel::keepCurrent)
        }
    }

    // The cards are laid out a frame after the list arrives, so the first one may not exist yet.
    private fun focusFirstCard() {
        val list = binding.packList
        val first = list.layoutManager?.findViewByPosition(0)
        if (first != null) {
            first.requestFocus()
        } else {
            list.doOnNextLayout { list.layoutManager?.findViewByPosition(0)?.requestFocus() }
        }
    }
}
