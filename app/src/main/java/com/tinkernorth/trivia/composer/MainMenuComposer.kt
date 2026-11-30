// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.composer

import com.tinkernorth.trivia.architecture.abstracts.AbstractComposer
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.core.slideshow.questionIndexOfSlide
import com.tinkernorth.trivia.core.slideshow.slideKindOf
import com.tinkernorth.trivia.source.store.DonatePillStore
import com.tinkernorth.trivia.source.store.SessionStore
import com.tinkernorth.trivia.source.support.SupporterStatus
import com.tinkernorth.trivia.source.update.UpdateNoticePhase
import com.tinkernorth.trivia.source.update.UpdateNoticeStatus
import com.tinkernorth.trivia.source.update.UpdateNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the main menu shows beyond its fixed entries: the trivia kept for later, when there is one, and the
 * support reminder's inputs, which the screen weighs against its clock as it is made: when the host last
 * put the reminder off (0 when never) and whether they hold a monthly support plan; and where the update
 * check stands, which only the GitHub build runs.
 */
data class MainMenuState(
    val kept: KeptTrivia? = null,
    val reminderDismissedAtMs: Long = 0,
    val supporter: Boolean = false,
    val update: UpdateNoticeStatus = NO_UPDATES,
)

// What a build without update checks reports.
private val NO_UPDATES = UpdateNoticeStatus(phase = UpdateNoticePhase.Disabled, checksEnabled = false)

/**
 * A trivia kept for later, as its snapshot has it: its pack, the question it stands on (from 1) of how
 * many, whether that question's answer is showing, and how far the trivia got.
 */
data class KeptTrivia(
    val packTitle: String,
    val questionNumber: Int,
    val questionCount: Int,
    val onAnswer: Boolean,
    val progress: KeptProgress,
    val movieStartsAtMs: Long? = null,
)

/** How far a kept trivia got. */
enum class KeptProgress {
    // Prepared, and still on its ready card.
    NotStarted,

    // Started, and paused where it stands: it comes back paused even if the app closed while it played.
    Paused,

    // Past its last slide, on the end screen.
    Finished,
}

/**
 * The main menu's state. The trivia kept for later comes from the session store alone: every session on the
 * go keeps a snapshot there from the moment it is ready, so the menu knows whether and where a trivia is kept
 * without reading the session back from its folder. The support reminder's inputs come from its store and
 * from the build's supporter status, and the update notice from the build's update notices.
 */
@Singleton
class MainMenuComposer internal constructor(
    private val snapshots: StateFlow<SessionSnapshot?>,
    scope: CoroutineScope,
    private val reminderDismissedAt: StateFlow<Long> = MutableStateFlow(0L),
    private val supporter: StateFlow<Boolean> = MutableStateFlow(false),
    private val updates: StateFlow<UpdateNoticeStatus> = MutableStateFlow(NO_UPDATES),
) : AbstractComposer<MainMenuState>(
        scope,
        mainMenuStateOf(snapshots.value, reminderDismissedAt.value, supporter.value, updates.value),
    ) {
    @Inject
    constructor(
        sessions: SessionStore,
        reminder: DonatePillStore,
        supporter: SupporterStatus,
        updates: UpdateNotices,
        scope: CoroutineScope,
    ) : this(sessions.state, scope, reminder.state, supporter.active, updates.status)

    override fun upstream(): Flow<MainMenuState> =
        combine(snapshots, reminderDismissedAt, supporter, updates, ::mainMenuStateOf).distinctUntilChanged()
}

/** The main menu's state with the kept [snapshot], or with none, the support reminder's inputs and the update check. */
fun mainMenuStateOf(
    snapshot: SessionSnapshot?,
    reminderDismissedAtMs: Long = 0,
    supporter: Boolean = false,
    update: UpdateNoticeStatus = NO_UPDATES,
): MainMenuState = MainMenuState(snapshot?.let(::keptTriviaOf), reminderDismissedAtMs, supporter, update)

private fun keptTriviaOf(snapshot: SessionSnapshot): KeptTrivia =
    KeptTrivia(
        packTitle = snapshot.packTitle,
        questionNumber = questionIndexOfSlide(snapshot.slideIndex) + 1,
        questionCount = snapshot.questionCount,
        onAnswer = slideKindOf(snapshot.slideIndex) == SlideKind.Answer,
        movieStartsAtMs = snapshot.movieStartsAtMs,
        progress =
            when (snapshot.status) {
                SessionStatus.Ready -> KeptProgress.NotStarted
                SessionStatus.Playing, SessionStatus.Paused -> KeptProgress.Paused
                SessionStatus.Finished -> KeptProgress.Finished
            },
    )
