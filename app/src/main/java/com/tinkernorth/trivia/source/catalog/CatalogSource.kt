// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import com.tinkernorth.trivia.architecture.abstracts.AbstractStateSource
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.source.store.ServerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the screens can show of the current server's catalog. */
sealed interface CatalogState {
    // Nothing has asked for the catalog yet.
    data object Idle : CatalogState

    data object Loading : CatalogState

    /**
     * The catalog to show. With [staleBecause], the server failed that way and this is the last catalog
     * read from it, which the pack list shows as possibly out of date.
     */
    data class Ready(
        val catalog: Catalog,
        val staleBecause: CatalogProblem? = null,
    ) : CatalogState {
        val stale: Boolean get() = staleBecause != null
    }

    // Nothing to show, and why.
    data class Failed(
        val problem: CatalogProblem,
    ) : CatalogState
}

/**
 * The current server's catalog, for the pack list and the connection check. Nothing loads until
 * [refresh] asks; switching servers drops what was shown and loads the new server's catalog at once,
 * cancelling any load still running for the old one.
 */
@Singleton
class CatalogSource
    @Inject
    constructor(
        private val serverStore: ServerStore,
        private val gateway: CatalogGateway,
        private val scope: CoroutineScope,
    ) : AbstractStateSource<CatalogState>(CatalogState.Idle) {
        private val lock = Any()
        private var load: Job? = null

        init {
            // Subscribed before the constructor returns, so no switch made straight after it is missed.
            // The first value is the server already in use, which waits for a refresh like any other.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                serverStore.state
                    .map { it.catalogUrl }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { catalogUrl -> startLoad(catalogUrl) }
            }
        }

        /** Loads the current server's catalog, unless a load is already under way. */
        fun refresh() {
            val isLoading = synchronized(lock) { load?.isActive == true }
            if (!isLoading) startLoad(serverStore.state.value.catalogUrl)
        }

        private fun startLoad(catalogUrl: String) {
            synchronized(lock) {
                load?.cancel()
                setState(CatalogState.Loading)
                load = scope.launch { publish(gateway.fetchCatalog(catalogUrl)) }
            }
        }

        // A load the host has moved on from was cancelled under the same lock that started its
        // replacement, so one whose fetch returned at that very moment, on another thread, stops here
        // rather than showing the server the host just left.
        private fun CoroutineScope.publish(fetch: CatalogFetch) {
            synchronized(lock) {
                if (isActive) setState(stateOf(fetch))
            }
        }
    }

private fun stateOf(fetch: CatalogFetch): CatalogState =
    when (fetch) {
        is CatalogFetch.Fresh -> CatalogState.Ready(fetch.catalog)
        is CatalogFetch.Stale -> CatalogState.Ready(fetch.catalog, staleBecause = fetch.problem)
        is CatalogFetch.Failed -> CatalogState.Failed(fetch.problem)
    }
