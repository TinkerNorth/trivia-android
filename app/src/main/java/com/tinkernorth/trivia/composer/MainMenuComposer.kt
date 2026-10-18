// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.composer

import com.tinkernorth.trivia.architecture.abstracts.AbstractComposer
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.SlideKind
import com.tinkernorth.trivia.core.slideshow.questionIndexOfSlide
import com.tinkernorth.trivia.core.slideshow.slideKindOf
import com.tinkernorth.trivia.source.store.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** What the main menu shows beyond its fixed entries: the trivia kept for later, when there is one. */
data class MainMenuState(
    val kept: KeptTrivia? = null,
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
 * The main menu's state, from the session store alone: every session on the go keeps a snapshot there
 * from the moment it is ready, so the menu knows whether and where a trivia is kept without reading the
 * session back from its folder.
 */
@Singleton
class MainMenuComposer internal constructor(
    private val snapshots: StateFlow<SessionSnapshot?>,
    scope: CoroutineScope,
) : AbstractComposer<MainMenuState>(scope, mainMenuStateOf(snapshots.value)) {
    @Inject
    constructor(
        sessions: SessionStore,
        scope: CoroutineScope,
    ) : this(sessions.state, scope)

    override fun upstream(): Flow<MainMenuState> = snapshots.map(::mainMenuStateOf).distinctUntilChanged()
}

/** The main menu's state with the kept [snapshot], or with none. */
fun mainMenuStateOf(snapshot: SessionSnapshot?): MainMenuState = MainMenuState(snapshot?.let(::keptTriviaOf))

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
