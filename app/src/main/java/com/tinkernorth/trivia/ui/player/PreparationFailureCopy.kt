// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.source.session.PreparationFailure
import com.tinkernorth.trivia.ui.common.UiText

fun failureTitleOf(failure: PreparationFailure): UiText =
    UiText.Res(if (failure == PreparationFailure.MovieStarted) R.string.player_movie_time else R.string.player_failed_title)

/** Why the pack could not be got ready, in the words the failure card shows. */
fun failureMessageOf(failure: PreparationFailure): UiText =
    when (failure) {
        PreparationFailure.MovieStarted -> UiText.Res(R.string.movie_time_passed)
        PreparationFailure.AccessRefused -> UiText.Res(R.string.player_failed_access_refused)
        PreparationFailure.Unreachable -> UiText.Res(R.string.player_failed_unreachable)
        PreparationFailure.InsecureConnection -> UiText.Res(R.string.player_failed_insecure)
        PreparationFailure.NeedsNewerApp -> UiText.Res(R.string.player_failed_needs_newer_app)
        is PreparationFailure.Unreadable -> UiText.Res(unreadableMessageOf(failure.reason))
        PreparationFailure.LocalNetworkPermissionNeeded -> UiText.Res(R.string.player_failed_local_network)
        is PreparationFailure.NotEnoughSpace -> UiText.Res(R.string.player_failed_no_space, listOf(UiText.FileSize(failure.neededBytes)))
        PreparationFailure.UnexpectedResponse -> UiText.Res(R.string.player_failed_unexpected)
        PreparationFailure.StorageFailed -> UiText.Res(R.string.player_failed_storage)
    }

/** Whether retrying this request could still get the show started. */
fun canRetry(failure: PreparationFailure): Boolean =
    failure != PreparationFailure.NeedsNewerApp && failure != PreparationFailure.MovieStarted

private fun unreadableMessageOf(reason: RejectReason): Int =
    when (reason) {
        RejectReason.TooLarge -> R.string.player_failed_too_large
        RejectReason.NoValidQuestions -> R.string.player_failed_no_questions
        RejectReason.NotJson,
        RejectReason.MissingSchemaVersion,
        RejectReason.UnsupportedSchemaVersion,
        RejectReason.PacksNotArray,
        RejectReason.MissingQuestions,
        -> R.string.player_failed_unreadable
    }
