// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.os.Bundle
import android.view.View
import android.widget.TextView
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

/**
 * The current server's trivia packs, reached from Start new trivia on the main menu. Opening it fetches
 * the list afresh; the cards, or the spinner, or a message with what to do instead, follow
 * PackListViewModel's state. Picking a pack opens the player on its preparation (after asking, when a
 * trivia is kept for later), and leaving the player while it prepares comes back here.
 *
 * A server elsewhere on the local network needs the host's permission on Android 17 and later, so it
 * is asked for before the list loads and again on Retry; refused, the list says how to allow it.
 *
 * The focus goes where the state that just came up puts it: the first card once the list first shows,
 * Retry when the list cannot load (or the first button left when trying again cannot help), and Open
 * settings when the server lists nothing.
 */
@AndroidEntryPoint
class PackListActivity : BaseScreenActivity() {
    @Inject lateinit var covers: CoverLoader

    private val viewModel: PackListViewModel by viewModels()
    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivityPackListBinding
    private lateinit var packs: PackAdapter
    private var shownContent: Class<out PackListContent>? = null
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
        // Opened rather than made again: the list is fetched afresh (revalidated, so usually a 304).
        if (savedInstanceState == null) loadPacks()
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
        binding.btnRetry.setOnClickListener { loadPacks() }
        binding.btnUseDefault.setOnClickListener { viewModel.useDefaultServer() }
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
        if (viewModel.pick(card.id)) nav.toPlayer()
    }

    private fun replace() {
        if (viewModel.confirmReplace()) nav.toPlayer()
    }

    private fun render(state: PackListUiState) {
        val content = state.content
        val cameUp = content.javaClass != shownContent
        shownContent = content.javaClass
        binding.stateLoading.isVisible = content is PackListContent.Loading
        binding.packList.isVisible = content is PackListContent.Ready
        binding.stateMessage.isVisible = content is PackListContent.Failed || content is PackListContent.Empty
        binding.tvStale.isVisible = isStale(content)
        when (content) {
            PackListContent.Loading -> Unit
            is PackListContent.Ready -> renderReady(content, cameUp)
            is PackListContent.Empty -> renderEmpty(cameUp)
            is PackListContent.Failed -> renderFailed(content, cameUp)
        }
        renderReplace(state.replace)
    }

    private fun renderReplace(request: ReplaceRequest?) {
        if (request == null) {
            replaceDialog?.dismiss()
            replaceDialog = null
        } else if (replaceDialog?.isShowing != true) {
            replaceDialog = showReplaceDialog(request.keptTitle, ::replace, viewModel::keepCurrent)
        }
    }

    private fun renderReady(
        ready: PackListContent.Ready,
        cameUp: Boolean,
    ) {
        packs.submitList(ready.cards) { if (cameUp) focusFirstCard() }
        // The covers of packs no longer listed go, and the ones that failed are tried again.
        lifecycleScope.launch { covers.retain(ready.cards.mapNotNull(PackCard::cover)) }
    }

    private fun renderEmpty(cameUp: Boolean) {
        binding.tvMessageTitle.setText(R.string.packs_empty_title)
        binding.tvMessageBody.setText(R.string.packs_empty_message)
        binding.btnRetry.isVisible = false
        binding.btnUseDefault.isVisible = false
        if (cameUp) binding.btnOpenSettings.requestFocus()
    }

    private fun renderFailed(
        failed: PackListContent.Failed,
        cameUp: Boolean,
    ) {
        binding.tvMessageTitle.setText(R.string.packs_failed_title)
        binding.tvMessageBody.text = failed.message.resolve(ContextStringLookup(this))
        binding.btnRetry.isVisible = failed.canRetry
        binding.btnUseDefault.isVisible = failed.canUseDefault
        if (cameUp) firstShown(binding.btnRetry, binding.btnUseDefault, binding.btnOpenSettings).requestFocus()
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

private fun isStale(content: PackListContent): Boolean =
    when (content) {
        is PackListContent.Ready -> content.stale
        is PackListContent.Empty -> content.stale
        PackListContent.Loading, is PackListContent.Failed -> false
    }

private fun firstShown(vararg views: View): View = views.first { it.isVisible }
