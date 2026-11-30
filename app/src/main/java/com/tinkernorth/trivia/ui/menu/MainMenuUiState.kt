// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.composer.KeptProgress
import com.tinkernorth.trivia.composer.KeptTrivia
import com.tinkernorth.trivia.composer.MainMenuState
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.dotJoined
import com.tinkernorth.trivia.ui.donate.donatePillShown
import com.tinkernorth.trivia.ui.update.UpdatePillCopy
import com.tinkernorth.trivia.ui.update.updatePillCopy

/**
 * What the main menu shows: the Resume card when a trivia is kept for later, with Start over beside it
 * and Stop trivia further down; Start new trivia, Settings and Support always; the support reminder row
 * when Dish's rule says so; and the update notice while a newer release is on offer.
 */
data class MainMenuUiState(
    val resume: ResumeCard? = null,
    val supportReminder: Boolean = false,
    val update: UpdatePillCopy? = null,
)

/** The pack, playback state and current slide shown separately on the Resume card. */
data class ResumeCard(
    val packTitle: String,
    val status: UiText,
    val position: UiText?,
    val canStartOver: Boolean = true,
)

/** The main menu for [state], with the support reminder decided at [nowMs] on the wall clock. */
fun mainMenuUiStateOf(
    state: MainMenuState,
    nowMs: Long,
): MainMenuUiState =
    MainMenuUiState(
        resume = state.kept?.let { resumeCardOf(it, nowMs) },
        supportReminder = donatePillShown(state.reminderDismissedAtMs, state.supporter, nowMs),
        update = updatePillCopy(state.update),
    )

private fun resumeCardOf(
    kept: KeptTrivia,
    nowMs: Long,
): ResumeCard? {
    kept.movieStartsAtMs?.let { deadline ->
        if (deadline <= nowMs || kept.progress == KeptProgress.Finished) return null
        return ResumeCard(
            kept.packTitle,
            UiText.Res(progressWordOf(kept.progress)),
            UiText.Res(R.string.menu_movie_at, listOf(UiText.ClockTime(deadline))),
            canStartOver = false,
        )
    }
    val position = UiText.Res(R.string.menu_resume_position, listOf(kept.questionNumber, kept.questionCount))
    val slide =
        when {
            kept.progress != KeptProgress.Paused -> null
            kept.onAnswer -> dotJoined(listOf(position, UiText.Res(R.string.menu_resume_answer)))
            else -> position
        }
    return ResumeCard(kept.packTitle, UiText.Res(progressWordOf(kept.progress)), slide)
}

private fun progressWordOf(progress: KeptProgress): Int =
    when (progress) {
        KeptProgress.NotStarted -> R.string.menu_resume_ready
        KeptProgress.Paused -> R.string.menu_resume_paused
        KeptProgress.Finished -> R.string.menu_resume_finished
    }
