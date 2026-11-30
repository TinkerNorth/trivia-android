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
     * read from it, which the pack list shows as possibly out of date. [refreshing] while it is being
     * read again: it stays on show meanwhile, rather than giving way to Loading.
     */
    data class Ready(
        val catalog: Catalog,
        val staleBecause: CatalogProblem? = null,
        val refreshing: Boolean = false,
    ) : CatalogState {
        val stale: Boolean get() = staleBecause != null
    }

    // Nothing to show, and why.
    data class Failed(
        val problem: CatalogProblem,
    ) : CatalogState
}

/**
 * True once the server has answered the latest request: a catalog that is not being read again, or a
 * failure. A screen that asks for the catalog and waits for the answer (the connection check) waits for
 * this, since a catalog already on show stays Ready, marked refreshing, while it is read again.
 */
val CatalogState.isSettled: Boolean get() = (this is CatalogState.Ready && !refreshing) || this is CatalogState.Failed

/**
 * The current server's catalog, for the pack list and the connection check. Nothing loads until
 * [refresh] asks; a catalog already on show stays on show while it is read again. Switching servers
 * drops what was shown and loads the new server's catalog at once, cancelling any load still running
 * for the old one.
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

        /**
         * Loads the current server's catalog, unless a load is already under way. A catalog on show is the
         * current server's (a switch drops it), so it stays on show, marked refreshing, until the new one
         * arrives: opening the pack list again revalidates its list rather than hiding it behind a spinner.
         */
        fun refresh() {
            val isLoading = synchronized(lock) { load?.isActive == true }
            if (!isLoading) startLoad(serverStore.state.value.catalogUrl, keepShown = true)
        }

        private fun startLoad(
            catalogUrl: String,
            keepShown: Boolean = false,
        ) {
            synchronized(lock) {
                load?.cancel()
                val shown = state.value as? CatalogState.Ready
                setState(if (keepShown && shown != null) shown.copy(refreshing = true) else CatalogState.Loading)
                load =
                    scope.launch {
                        if (state.value == CatalogState.Loading) {
                            gateway.savedCatalog(catalogUrl)?.let { cached ->
                                synchronized(lock) {
                                    if (isActive) setState(CatalogState.Ready(cached, refreshing = true))
                                }
                            }
                        }
                        publish(gateway.fetchCatalog(catalogUrl))
                    }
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
