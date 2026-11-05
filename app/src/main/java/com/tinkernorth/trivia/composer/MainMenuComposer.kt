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
 * put the reminder off (0 when never) and whether they hold a monthly support plan.
 */
data class MainMenuState(
    val kept: KeptTrivia? = null,
    val reminderDismissedAtMs: Long = 0,
    val supporter: Boolean = false,
)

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
 * from the build's supporter status.
 */
@Singleton
class MainMenuComposer internal constructor(
    private val snapshots: StateFlow<SessionSnapshot?>,
    scope: CoroutineScope,
    private val reminderDismissedAt: StateFlow<Long> = MutableStateFlow(0L),
    private val supporter: StateFlow<Boolean> = MutableStateFlow(false),
) : AbstractComposer<MainMenuState>(scope, mainMenuStateOf(snapshots.value, reminderDismissedAt.value, supporter.value)) {
    @Inject
    constructor(
        sessions: SessionStore,
        reminder: DonatePillStore,
        supporter: SupporterStatus,
        scope: CoroutineScope,
    ) : this(sessions.state, scope, reminder.state, supporter.active)

    override fun upstream(): Flow<MainMenuState> =
        combine(snapshots, reminderDismissedAt, supporter, ::mainMenuStateOf).distinctUntilChanged()
}

/** The main menu's state with the kept [snapshot], or with none, and the support reminder's inputs. */
fun mainMenuStateOf(
    snapshot: SessionSnapshot?,
    reminderDismissedAtMs: Long = 0,
    supporter: Boolean = false,
): MainMenuState = MainMenuState(snapshot?.let(::keptTriviaOf), reminderDismissedAtMs, supporter)

private fun keptTriviaOf(snapshot: SessionSnapshot): KeptTrivia =
    KeptTrivia(
        packTitle = snapshot.packTitle,
        questionNumber = questionIndexOfSlide(snapshot.slideIndex) + 1,
        questionCount = snapshot.questionCount,
        onAnswer = slideKindOf(snapshot.slideIndex) == SlideKind.Answer,
        progress =
            when (snapshot.status) {
                SessionStatus.Ready -> KeptProgress.NotStarted
                SessionStatus.Playing, SessionStatus.Paused -> KeptProgress.Paused
                SessionStatus.Finished -> KeptProgress.Finished
            },
    )
