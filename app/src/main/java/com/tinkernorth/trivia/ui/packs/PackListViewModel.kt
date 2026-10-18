// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.source.catalog.CatalogSource
import com.tinkernorth.trivia.source.catalog.CatalogState
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.store.ServerState
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.source.store.SessionStore
import com.tinkernorth.trivia.source.system.needsLocalNetworkPermission
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import javax.inject.Inject

/**
 * The pack list's state: the current server's catalog as packListContentOf shows it, in the language
 * the app is shown in, and the replace question while one is asked. Picking a playable pack starts
 * preparing it in the session coordinator, after the host agrees when a trivia is kept for later (it
 * stays until the new one is ready); the screen then opens the player, which shows the preparation.
 * The question is state rather than a one-off event, so a screen made again asks it again.
 */
@HiltViewModel
class PackListViewModel internal constructor(
    private val catalog: CatalogSource,
    private val servers: ServerStore,
    private val sessions: SessionStore,
    private val coordinator: SessionCoordinator,
    // The language the app is shown in, read when the list is built.
    private val language: () -> Locale,
) : ViewModel() {
    @Inject
    constructor(
        catalog: CatalogSource,
        servers: ServerStore,
        sessions: SessionStore,
        coordinator: SessionCoordinator,
    ) : this(catalog, servers, sessions, coordinator, Locale::getDefault)

    private val replace = MutableStateFlow<ReplaceRequest?>(null)

    val uiState: StateFlow<PackListUiState> =
        combine(catalog.state, servers.state, replace, ::uiStateOf)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), currentState())

    /**
     * True when the server is elsewhere on the local network, which Android 17 and later let the app
     * reach only once the host allows it.
     */
    val serverNeedsLocalNetworkPermission: Boolean get() = needsLocalNetworkPermission(servers.state.value.catalogUrl)

    /** Loads the current server's packs, unless a load is already under way. */
    fun refresh() = catalog.refresh()

    /**
     * Starts preparing the pack with [packId] from the list on screen, and says whether it did. With a
     * trivia kept for later it asks first instead, and starts nothing yet.
     */
    fun pick(packId: String): Boolean {
        val (entry, shown) = playable(packId) ?: return false
        val kept = sessions.state.value
        if (kept != null) {
            replace.value = ReplaceRequest(packId, kept.packTitle)
            return false
        }
        coordinator.start(entry, shown)
        return true
    }

    /** Replace: the pack asked about starts preparing; false when it has gone from the list meanwhile. */
    fun confirmReplace(): Boolean {
        val request = replace.value ?: return false
        replace.value = null
        val (entry, shown) = playable(request.packId) ?: return false
        coordinator.start(entry, shown)
        return true
    }

    /** Keep it (or Back on the question): the trivia kept for later stays, and nothing starts. */
    fun keepCurrent() {
        replace.value = null
    }

    /** Switches to trivia.tinkernorth.com, whose packs then load by themselves. */
    fun useDefaultServer() = servers.resetToDefault()

    private fun playable(packId: String): Pair<PackEntry, Catalog>? {
        val shown = catalog.state.value as? CatalogState.Ready ?: return null
        val entry = shown.catalog.packs.firstOrNull { it.id == packId && !it.disabled } ?: return null
        return entry to shown.catalog
    }

    private fun currentState(): PackListUiState = uiStateOf(catalog.state.value, servers.state.value, replace.value)

    private fun uiStateOf(
        state: CatalogState,
        server: ServerState,
        request: ReplaceRequest?,
    ): PackListUiState = PackListUiState(packListContentOf(state, server.isDefault, language()), request)

    private companion object {
        // Long enough to outlast a screen being made again, short enough to stop soon after it goes.
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
