// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityPlayerBinding
import com.tinkernorth.trivia.databinding.ViewSlideArtboardBinding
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
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.observeWhileStarted
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

/**
 * The trivia, full screen: a pure view of the session coordinator, drawn from PlayerViewModel's state.
 * The remote drives it through the key table (playerActionFor), Back through the back dispatcher, and a
 * tap pauses or resumes. The screen stays on while the host is watching something move (getting ready, a
 * playing show) and may sleep while nothing does (the ready card, a paused show). Leaving the screen for good
 * (Home, another app, the TV turned off) pauses the show where it is; being made again for a
 * configuration change does not. When the show ends, the end screen takes its place.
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
    private var leaveDialog: AlertDialog? = null
    private var startOverDialog: AlertDialog? = null

    private val clockChanges =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) = viewModel.onClockChanged()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setImmersiveContent(ActivityPlayerBinding::inflate)
        // The slide's layers go into the artboard at the default text size, and the background and
        // the chrome, merged into it with them, bind to it.
        val artboardInflater = LayoutInflater.from(artboardContextOf(this, R.style.Theme_Trivia_Overlay))
        val layers = ViewSlideArtboardBinding.inflate(artboardInflater, binding.slideArtboard)
        val background = ViewSlideBackgroundBinding.bind(binding.slideArtboard)
        val chrome = ViewSlideChromeBinding.bind(binding.slideArtboard)
        val media = SlideMedia(lifecycleScope, io, bitmaps, typefaces)
        slides = SlideRenderer(binding.slideCanvas, background, layers.slideContent, chrome, media, clock::nowMs)
        overlays = PlayerOverlays(binding, ContextStringLookup(this))
        bindOverlayButtons()
        bindTaps()
        onBackPressedDispatcher.addCallback(this) { onBackKey() }
        observeWhileStarted(viewModel.uiState, ::render)
    }

    override fun onStart() {
        super.onStart()
        music.attach(this)
        ContextCompat.registerReceiver(this, clockChanges, IntentFilter(Intent.ACTION_TIME_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (viewModel.onHostStarted()) TriviaNavigator(this).toMainMenu()
    }

    override fun onStop() {
        unregisterReceiver(clockChanges)
        music.detach()
        if (!isChangingConfigurations) viewModel.onHostStopped()
        super.onStop()
    }

    override fun onDestroy() {
        // The leave dialog is state and comes back with the screen; only its window goes with this one.
        leaveDialog?.dismiss()
        startOverDialog?.dismiss()
        super.onDestroy()
    }

    // Keys act on their first press only, before the views see them, so the D-pad drives the show
    // while it plays and moves the focus between an overlay's buttons while it does not. Back goes
    // through the back dispatcher instead, where the system sends it.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isTableKey = event.keyCode != KeyEvent.KEYCODE_BACK && isFirstPress(event.action, event.repeatCount)
        val action = if (isTableKey) playerActionFor(viewModel.currentState(), event.keyCode) else null
        if (action == null) return super.dispatchKeyEvent(event)
        perform(action)
        return true
    }

    private fun onBackKey() {
        perform(playerActionFor(viewModel.currentState(), KeyEvent.KEYCODE_BACK) ?: PlayerAction.Close)
    }

    private fun perform(action: PlayerAction) {
        when (action) {
            PlayerAction.Pause -> viewModel.pause()
            PlayerAction.Resume -> viewModel.resume()
            PlayerAction.Next -> viewModel.next()
            PlayerAction.Previous -> viewModel.previous()
            PlayerAction.Start -> viewModel.start()
            is PlayerAction.Leave -> viewModel.askToLeave(action.fromPlaying)
            PlayerAction.CancelPreparation -> cancelPreparation()
            PlayerAction.Close -> finish()
        }
    }

    private fun render(state: PlayerUiState) {
        applyKeepScreenOn(state.keepScreenOn)
        slides.render(state)
        overlays.render(state.overlay)
        renderLeaveDialog(state.leave)
        when (state.phase) {
            // Nothing to show: stopped, or nothing was ever on.
            SessionPhase.None -> finish()
            SessionPhase.Finished -> showEnd()
            else -> Unit
        }
    }

    // The show is over: the end screen takes the player's place, once, and the music has already stopped.
    private fun showEnd() {
        if (isFinishing) return
        TriviaNavigator(this).toEnd()
        finish()
    }

    private fun applyKeepScreenOn(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun renderLeaveDialog(leave: LeaveRequest?) {
        if (leave == null) {
            leaveDialog?.dismiss()
            leaveDialog = null
        } else if (leaveDialog?.isShowing != true) {
            leaveDialog = showLeaveDialog(::pauseForLater, viewModel::stay, ::stop)
        }
    }

    private fun bindOverlayButtons() {
        binding.overlayPrepare.btnCancelPreparation.setOnClickListener { cancelPreparation() }
        binding.overlayFailure.btnRetry.setOnClickListener { viewModel.retry() }
        binding.overlayFailure.btnCancelFailure.setOnClickListener { cancelPreparation() }
        binding.overlayReady.btnStart.setOnClickListener { viewModel.start() }
        binding.overlayPause.btnResume.setOnClickListener { viewModel.resume() }
        binding.overlayPause.btnPrevious.setOnClickListener { viewModel.previous() }
        binding.overlayPause.btnNext.setOnClickListener { viewModel.next() }
        binding.overlayPause.btnStartOver.setOnClickListener { confirmStartOver() }
        binding.overlayPause.btnLeave.setOnClickListener { viewModel.askToLeave(fromPlaying = false) }
    }

    // A tap on the slide pauses or plays on, and a tap on the pause overlay outside its buttons plays
    // on. Both stay out of the D-pad's focus order: a click listener makes a view focusable from API 26.
    private fun bindTaps() {
        binding.slideCanvas.setOnClickListener { viewModel.togglePause() }
        binding.slideCanvas.isFocusable = false
        binding.overlayPause.root.setOnClickListener { viewModel.resume() }
        binding.overlayPause.root.isFocusable = false
        binding.overlayPause.pauseContent.setOnClickListener { viewModel.resume() }
        binding.overlayPause.pauseContent.isFocusable = false
    }

    private fun confirmStartOver() {
        startOverDialog = showStartOverDialog(viewModel::startOver)
    }

    private fun cancelPreparation() {
        viewModel.cancelPreparation()
        finish()
    }

    // Pause for later and Stop land on the main menu, where the Resume card shows the trivia kept for later
    // or is gone with the one stopped.
    private fun pauseForLater() {
        viewModel.pauseForLater()
        TriviaNavigator(this).toMainMenu()
    }

    private fun stop() {
        viewModel.stop()
        TriviaNavigator(this).toMainMenu()
    }
}
