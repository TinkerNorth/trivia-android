// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.end

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.store.DonatePillStore
import com.tinkernorth.trivia.source.support.SupporterStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * The end screen's state, endUiStateOf over the session coordinator, the support reminder's store and the
 * build's supporter status, and its commands. A finished trivia kept from an earlier run is read back first,
 * so the screen can show its credits. The support reminder is decided on the wall clock ([nowMs]) whenever
 * the state is made.
 */
@HiltViewModel
class EndViewModel internal constructor(
    private val coordinator: SessionCoordinator,
    private val reminder: DonatePillStore,
    supporter: SupporterStatus,
    private val nowMs: () -> Long,
) : ViewModel() {
    @Inject
    constructor(
        coordinator: SessionCoordinator,
        reminder: DonatePillStore,
        supporter: SupporterStatus,
    ) : this(coordinator, reminder, supporter, System::currentTimeMillis)

    init {
        coordinator.restoreIfNeeded()
    }

    val uiState: StateFlow<EndUiState> =
        combine(coordinator.state, reminder.state, supporter.active) { model, dismissedAt, isSupporter ->
            endUiStateOf(model, dismissedAt, isSupporter, nowMs())
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            endUiStateOf(coordinator.state.value, reminder.state.value, supporter.active.value, nowMs()),
        )

    /** Play again: the trivia plays once more from its first question. */
    fun playAgain() = coordinator.startOver()

    /** Main menu: the trivia ends, and its session goes with its folder. */
    fun mainMenu() = coordinator.stop()

    /** Not now on the support reminder: it stays away for a day. */
    fun putOffSupportReminder() = reminder.dismiss(nowMs())

    private companion object {
        // Long enough to outlast a screen being made again, short enough to stop soon after it goes.
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
