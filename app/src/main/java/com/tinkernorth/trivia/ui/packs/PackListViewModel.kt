// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.source.catalog.CatalogSource
import com.tinkernorth.trivia.source.catalog.CatalogState
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.store.ServerState
import com.tinkernorth.trivia.source.store.ServerStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale
import javax.inject.Inject

/**
 * The pack list's state: the current server's catalog as packListContentOf shows it, in the language
 * the app is shown in. Picking a playable pack starts preparing it in the session coordinator; the
 * screen then opens the player, which shows the preparation.
 */
@HiltViewModel
class PackListViewModel internal constructor(
    private val catalog: CatalogSource,
    private val servers: ServerStore,
    private val coordinator: SessionCoordinator,
    // The language the app is shown in, read when the list is built.
    private val language: () -> Locale,
) : ViewModel() {
    @Inject
    constructor(
        catalog: CatalogSource,
        servers: ServerStore,
        coordinator: SessionCoordinator,
    ) : this(catalog, servers, coordinator, Locale::getDefault)

    val uiState: StateFlow<PackListUiState> =
        combine(catalog.state, servers.state, ::uiStateOf)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), uiStateOf(catalog.state.value, servers.state.value))

    /** Loads the current server's packs, unless a load is already under way. */
    fun refresh() = catalog.refresh()

    /** Starts preparing the pack with [packId] from the list on screen; false when it is not there to play. */
    fun pick(packId: String): Boolean {
        val shown = catalog.state.value as? CatalogState.Ready ?: return false
        val entry = shown.catalog.packs.firstOrNull { it.id == packId && !it.disabled } ?: return false
        coordinator.start(entry, shown.catalog)
        return true
    }

    /** Switches to trivia.tinkernorth.com, whose packs then load by themselves. */
    fun useDefaultServer() = servers.resetToDefault()

    private fun uiStateOf(
        state: CatalogState,
        server: ServerState,
    ): PackListUiState = PackListUiState(packListContentOf(state, server.isDefault, language()))

    private companion object {
        // Long enough to outlast a screen being made again, short enough to stop soon after it goes.
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
