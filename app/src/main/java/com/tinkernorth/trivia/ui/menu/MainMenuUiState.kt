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

/** The Resume card: the kept trivia's pack, for the confirmations, and the [line] under "Resume". */
data class ResumeCard(
    val packTitle: String,
    val line: UiText,
)

/** The main menu for [state], with the support reminder decided at [nowMs] on the wall clock. */
fun mainMenuUiStateOf(
    state: MainMenuState,
    nowMs: Long,
): MainMenuUiState =
    MainMenuUiState(
        resume = state.kept?.let { ResumeCard(it.packTitle, resumeLineOf(it)) },
        supportReminder = donatePillShown(state.reminderDismissedAtMs, state.supporter, nowMs),
        update = updatePillCopy(state.update),
    )

/**
 * Where the kept trivia stands, under "Resume": "<pack> · Question 12 of 60 · Paused", with "Answer"
 * after the question while its answer slide shows. A trivia not started yet is "<pack> · Ready to
 * start", and one at its end "<pack> · Finished".
 */
fun resumeLineOf(kept: KeptTrivia): UiText {
    val paused = kept.progress == KeptProgress.Paused
    return dotJoined(
        listOfNotNull(
            UiText.Verbatim(kept.packTitle),
            UiText.Res(R.string.menu_resume_position, listOf(kept.questionNumber, kept.questionCount)).takeIf { paused },
            UiText.Res(R.string.menu_resume_answer).takeIf { paused && kept.onAnswer },
            UiText.Res(progressWordOf(kept.progress)),
        ),
    )
}

private fun progressWordOf(progress: KeptProgress): Int =
    when (progress) {
        KeptProgress.NotStarted -> R.string.menu_resume_ready
        KeptProgress.Paused -> R.string.menu_resume_paused
        KeptProgress.Finished -> R.string.menu_resume_finished
    }
