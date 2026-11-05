// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.system

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Whether the update check may ask GitHub, as the system reports the network.
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkReachabilityTest {
    private val manager = mockk<ConnectivityManager>(relaxed = true)
    private val network = mockk<Network>()
    private val capabilities = mockk<NetworkCapabilities>()

    private fun connected(reachesInternet: Boolean) {
        every { manager.activeNetwork } returns network
        every { manager.getNetworkCapabilities(network) } returns capabilities
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns reachesInternet
    }

    @Test
    fun `a network that reaches the internet is online, and one that does not or none at all is offline`() =
        runTest {
            connected(reachesInternet = true)
            assertTrue(NetworkReachability(manager).online.first())

            connected(reachesInternet = false)
            assertFalse(NetworkReachability(manager).online.first())

            every { manager.activeNetwork } returns null
            assertFalse(NetworkReachability(manager).online.first())
        }

    @Test
    fun `the answer follows the network while collected, and the system callback goes after`() =
        runTest {
            val callback = slot<ConnectivityManager.NetworkCallback>()
            every { manager.registerDefaultNetworkCallback(capture(callback)) } just Runs
            every { manager.activeNetwork } returns null
            val seen = mutableListOf<Boolean>()
            val reachability = NetworkReachability(manager)
            val collecting = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { reachability.online.toList(seen) }
            runCurrent()

            connected(reachesInternet = true)
            callback.captured.onAvailable(network)
            callback.captured.onCapabilitiesChanged(network, capabilities)
            every { manager.activeNetwork } returns null
            callback.captured.onLost(network)
            runCurrent()
            collecting.cancel()
            runCurrent()

            assertEquals(listOf(false, true, false), seen)
            verify { manager.unregisterNetworkCallback(callback.captured) }
        }

    @Test
    fun `without a connectivity service the check goes ahead`() =
        runTest {
            assertTrue(NetworkReachability(null).online.first())
        }
}
