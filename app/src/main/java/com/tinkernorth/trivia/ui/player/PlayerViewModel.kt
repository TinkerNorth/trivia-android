// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.di.MonotonicClock
import com.tinkernorth.trivia.source.session.PreparationCoordinator
import com.tinkernorth.trivia.source.session.SessionCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The player screen's state: the session coordinator's state and the preparation's progress mapped by
 * playerUiStateOf. The show itself lives in the coordinator, so a screen made again (a display-mode
 * switch on a TV) only draws it again; the commands go straight through to it.
 */
@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        private val coordinator: SessionCoordinator,
        private val preparation: PreparationCoordinator,
        private val clock: MonotonicClock,
    ) : ViewModel() {
        init {
            // A kept session is read back before the first state below is made: otherwise that state
            // says nothing is on, and the screen closes on a session it was opened to show.
            coordinator.restoreIfNeeded()
        }

        val uiState: StateFlow<PlayerUiState> =
            combine(coordinator.state, preparation.progress) { model, progress ->
                playerUiStateOf(model, progress, clock.nowMs())
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), currentState())

        /** The state as it stands this instant, for a key that has to act on it before the next frame. */
        fun currentState(): PlayerUiState = playerUiStateOf(coordinator.state.value, preparation.progress.value, clock.nowMs())

        fun start() = coordinator.startPrepared()

        fun retry() = coordinator.retry()

        fun cancelPreparation() = coordinator.cancelPreparation()

        /** The player went out of sight (Home, another app, the TV turned off): the show pauses where it is. */
        fun onHostStopped() = coordinator.onHostStopped()

        private companion object {
            // Long enough to outlast a screen being made again, short enough to stop soon after it goes.
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
