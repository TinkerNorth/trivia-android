// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the device's network reaches the internet, as it changes, for the update check: it asks GitHub only
 * then, so a device offline never sends a request a captive portal could answer. Dish's NetworkStateObserver
 * also tells Wi-Fi from cellular for screens of its own; the update check needs only yes or no. The system
 * callback is registered while [online] is collected, which the update check does only while the app is on
 * screen.
 */
@Singleton
class NetworkReachability internal constructor(
    private val connectivity: ConnectivityManager?,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(context.getSystemService(ConnectivityManager::class.java))

    val online: Flow<Boolean> =
        callbackFlow {
            val manager = connectivity
            if (manager == null) {
                // Nothing to ask: the check goes ahead, and its request finds out.
                trySend(true)
                awaitClose()
                return@callbackFlow
            }
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(manager.reachesInternet())
                    }

                    override fun onLost(network: Network) {
                        trySend(manager.reachesInternet())
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        trySend(manager.reachesInternet())
                    }
                }
            trySend(manager.reachesInternet())
            // A device that refuses another callback still has the answer above.
            runCatching { manager.registerDefaultNetworkCallback(callback) }
                .onFailure { Log.w(TAG, "network callback refused", it) }
            awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
        }.distinctUntilChanged()

    private companion object {
        const val TAG = "NetworkReachability"
    }
}

private fun ConnectivityManager.reachesInternet(): Boolean {
    val capabilities = activeNetwork?.let(::getNetworkCapabilities) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
