// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.debug

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.net.ServerAddress
import com.tinkernorth.trivia.databinding.ActivityDebugLaunchBinding
import com.tinkernorth.trivia.source.catalog.CatalogSource
import com.tinkernorth.trivia.source.catalog.CatalogState
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug builds only: sets the server and starts a pack straight from adb, the way the pack list does,
 * for trying a server and for automation; the menus are the way in otherwise.
 *
 *     adb shell am start -n com.tinkernorth.trivia/.debug.DebugLaunchActivity \
 *         --es server http://127.0.0.1:8787 --es pack sample-movie-night
 *
 * `server`, when given, becomes the app's server, as Settings would set it. `pack` is the id of the
 * catalog entry to prepare; the player then opens on its preparation. Without `pack` the player opens
 * on the trivia in progress, read back if the app was closed, or with `--ez menu true` the main menu
 * opens instead. Local network hosts are not asked about here: a server that needs the permission
 * fails, and the player says so.
 *
 * Marker: lint's splash screen check goes by the class name, and "Launch" reads to it as a launch
 * screen. This is an adb entry point in debug builds that never shows a splash, under the name the
 * documented adb command uses.
 */
@SuppressLint("CustomSplashScreen")
@AndroidEntryPoint
class DebugLaunchActivity : BaseScreenActivity() {
    @Inject lateinit var servers: ServerStore

    @Inject lateinit var catalog: CatalogSource

    @Inject lateinit var coordinator: SessionCoordinator

    private lateinit var binding: ActivityDebugLaunchBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityDebugLaunchBinding::inflate)
        // Made again (the screen turned): the launch it was asked for is already under way.
        if (savedInstanceState != null) return
        val server = intent.getStringExtra(EXTRA_SERVER)
        if (server != null && servers.setAddress(server) !is ServerAddress.Valid) {
            report(getString(R.string.debug_launch_bad_server, server))
            return
        }
        val packId = intent.getStringExtra(EXTRA_PACK)
        if (packId == null) {
            if (intent.getBooleanExtra(EXTRA_MENU, false)) TriviaNavigator(this).toMainMenu() else openPlayer()
            return
        }
        binding.tvStatus.setText(R.string.debug_launch_loading)
        catalog.refresh()
        lifecycleScope.launch { startPack(packId) }
    }

    private suspend fun startPack(packId: String) {
        when (val loaded = catalog.state.first(::isLoaded)) {
            is CatalogState.Ready -> {
                val entry = loaded.catalog.packs.firstOrNull { it.id == packId && !it.disabled }
                if (entry == null) {
                    report(getString(R.string.debug_launch_no_pack, packId))
                } else {
                    coordinator.start(entry, loaded.catalog)
                    openPlayer()
                }
            }
            is CatalogState.Failed -> report(getString(R.string.debug_launch_catalog_failed, loaded.problem.name))
            CatalogState.Idle, CatalogState.Loading -> Unit
        }
    }

    // The catalog as the server has it now, not one still being read again.
    private fun isLoaded(state: CatalogState): Boolean = (state is CatalogState.Ready && !state.refreshing) || state is CatalogState.Failed

    private fun openPlayer() {
        TriviaNavigator(this).toPlayer()
        finish()
    }

    private fun report(status: String) {
        Log.w(TAG, status)
        binding.tvStatus.text = status
    }

    companion object {
        const val EXTRA_SERVER = "server"
        const val EXTRA_PACK = "pack"
        const val EXTRA_MENU = "menu"
        private const val TAG = "DebugLaunchActivity"
    }
}
