// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.tinkernorth.trivia.databinding.ActivityPlayerBinding
import com.tinkernorth.trivia.databinding.ViewSlideBackgroundBinding
import com.tinkernorth.trivia.databinding.ViewSlideChromeBinding
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.di.MonotonicClock
import com.tinkernorth.trivia.source.media.BitmapLoader
import com.tinkernorth.trivia.source.media.TypefaceLoader
import com.tinkernorth.trivia.source.music.MusicGateway
import com.tinkernorth.trivia.source.session.SessionPhase
import com.tinkernorth.trivia.ui.common.BaseImmersiveActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

/**
 * The trivia, full screen: a pure view of the session coordinator, drawn from PlayerViewModel's state:
 * the pack being got ready, a failure with Retry, the ready card and its Start, then the slides as the
 * show plays them. The screen stays on while the host is watching something move (getting ready, the ready
 * card, a playing show). Leaving the screen for good (Home, another app, the TV turned off) pauses the
 * show where it is; being made again for a configuration change does not.
 */
@AndroidEntryPoint
class PlayerActivity : BaseImmersiveActivity() {
    @Inject lateinit var music: MusicGateway

    @Inject lateinit var bitmaps: BitmapLoader

    @Inject lateinit var typefaces: TypefaceLoader

    @Inject lateinit var clock: MonotonicClock

    @Inject @IoDispatcher
    lateinit var io: CoroutineDispatcher

    private val viewModel: PlayerViewModel by viewModels()
    private lateinit var binding: ActivityPlayerBinding
    private lateinit var slides: SlideRenderer
    private lateinit var overlays: PlayerOverlays

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setImmersiveContent(ActivityPlayerBinding::inflate)
        // The background and the chrome are merged into the artboard, so they bind to it.
        val background = ViewSlideBackgroundBinding.bind(binding.slideArtboard)
        val chrome = ViewSlideChromeBinding.bind(binding.slideArtboard)
        val media = SlideMedia(lifecycleScope, io, bitmaps, typefaces)
        slides = SlideRenderer(binding.slideCanvas, background, binding.slideContent, chrome, media, clock::nowMs)
        overlays = PlayerOverlays(binding, ContextStringLookup(this))
        bindOverlayButtons()
        onBackPressedDispatcher.addCallback(this) { onBackKey() }
        observeWhileStarted(viewModel.uiState, ::render)
    }

    override fun onStart() {
        super.onStart()
        music.attach(this)
    }

    override fun onStop() {
        music.detach()
        if (!isChangingConfigurations) viewModel.onHostStopped()
        super.onStop()
    }

    // Back gives up on a pack being got ready, and otherwise leaves the screen; the session stays.
    private fun onBackKey() {
        if (playerActionFor(viewModel.currentState(), KeyEvent.KEYCODE_BACK) == PlayerAction.CancelPreparation) {
            cancelPreparation()
        } else {
            finish()
        }
    }

    private fun render(state: PlayerUiState) {
        applyKeepScreenOn(state.keepScreenOn)
        slides.render(state)
        overlays.render(state.overlay)
        // Nothing to show: stopped, or nothing was ever on.
        if (state.phase == SessionPhase.None) finish()
    }

    private fun applyKeepScreenOn(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun bindOverlayButtons() {
        binding.overlayPrepare.btnCancelPreparation.setOnClickListener { cancelPreparation() }
        binding.overlayFailure.btnRetry.setOnClickListener { viewModel.retry() }
        binding.overlayFailure.btnCancelFailure.setOnClickListener { cancelPreparation() }
        binding.overlayReady.btnStart.setOnClickListener { viewModel.start() }
    }

    private fun cancelPreparation() {
        viewModel.cancelPreparation()
        finish()
    }
}
