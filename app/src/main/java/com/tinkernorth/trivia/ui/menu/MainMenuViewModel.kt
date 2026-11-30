// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tinkernorth.trivia.composer.MainMenuComposer
import com.tinkernorth.trivia.source.session.SessionCoordinator
import com.tinkernorth.trivia.source.store.DonatePillStore
import com.tinkernorth.trivia.source.update.UpdateNotices
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject

/**
 * The main menu's state, MainMenuComposer's as mainMenuUiStateOf shows it, and its commands. Those for the
 * trivia kept for later go straight to the session coordinator, which reads a kept session back from its
 * folder first when the app was closed since; the screen then opens the player on it. The support reminder
 * is decided on the wall clock ([nowMs]) whenever the state is made, so a menu made a day after Not now
 * asks again, as Dish's screens do when they attach their pill.
 */
@HiltViewModel
class MainMenuViewModel internal constructor(
    composer: MainMenuComposer,
    private val coordinator: SessionCoordinator,
    private val reminder: DonatePillStore,
    private val updates: UpdateNotices,
    private val nowMs: () -> Long,
) : ViewModel() {
    @Inject
    constructor(
        composer: MainMenuComposer,
        coordinator: SessionCoordinator,
        reminder: DonatePillStore,
        updates: UpdateNotices,
    ) : this(composer, coordinator, reminder, updates, System::currentTimeMillis)

    private val clockChanged = MutableStateFlow(nowMs())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MainMenuUiState> =
        combine(composer.state, clockChanged) { state, _ -> state }
            .transformLatest { state ->
                var now = nowMs()
                emit(mainMenuUiStateOf(state, now))
                val deadline = state.kept?.movieStartsAtMs
                while (deadline != null && now < deadline) {
                    delay(deadline - now)
                    now = nowMs()
                    emit(mainMenuUiStateOf(state, now))
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), mainMenuUiStateOf(composer.state.value, nowMs()))

    fun onClockChanged() {
        clockChanged.value = nowMs()
    }

    /** Resume: a paused trivia plays on from where it stood; one not started shows its ready card. */
    fun resume() = coordinator.resume()

    /** Start over, confirmed: the kept trivia plays again from its first question. */
    fun startOver() = coordinator.startOver()

    /** Stop trivia, confirmed: the kept trivia goes, with its snapshot and its folder. */
    fun stop() = coordinator.stop()

    /** Not now on the support reminder: it stays away for a day. */
    fun putOffSupportReminder() = reminder.dismiss(nowMs())

    /** Skip this version on the update notice: that release is no longer offered. */
    fun skipUpdate() = updates.skipAvailableVersion()

    private companion object {
        // Long enough to outlast a screen being made again, short enough to stop soon after it goes.
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
