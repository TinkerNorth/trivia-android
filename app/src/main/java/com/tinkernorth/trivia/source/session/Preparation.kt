// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.net.FetchFailure
import com.tinkernorth.trivia.core.net.isTransient
import com.tinkernorth.trivia.core.session.DegradeReport
import com.tinkernorth.trivia.core.session.SessionAssets
import com.tinkernorth.trivia.core.slideshow.SessionMetadata
import com.tinkernorth.trivia.core.slideshow.Slide
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import java.io.File

/**
 * What a preparation starts from: the pack the host picked, the catalog it is listed in (for the themes
 * and tracks it may name), and the host's Settings: the slide theme, and the seconds per slide (null for
 * the pack's own).
 */
data class PreparationRequest(
    val entry: PackEntry,
    val catalog: Catalog,
    val themeChoice: SlideThemeChoice = SlideThemeChoice.PackDefault,
    val secondsPerSlide: Int? = null,
)

/**
 * A pack prepared for offline play: what it is, its slides, the theme and track it asked for, and what
 * became of its files. Its [folder] stays out of the sweep's reach until whoever takes the session
 * releases it, once the session's snapshot is on the disk.
 */
data class PreparedSession(
    val metadata: SessionMetadata,
    val pack: Pack,
    val slides: List<Slide>,
    val packTheme: SlideTheme,
    // The pack's own track from the catalog; null for the app's bundled one.
    val music: AudioTrack?,
    val assets: SessionAssets,
    val folder: File,
)

sealed interface PreparationResult {
    data class Prepared(
        val session: PreparedSession,
    ) : PreparationResult

    data class Failed(
        val failure: PreparationFailure,
    ) : PreparationResult
}

/**
 * Why a pack could not be prepared at all, one case per message the host sees (docs/api.md, Responses
 * and Rejected documents), as a kind rather than words. Everything short of these degrades instead.
 */
sealed interface PreparationFailure {
    // 401 or 403: "The server refused access".
    data object AccessRefused : PreparationFailure

    // A 408, a 429, a 5xx, a timeout or a dropped connection, still there after the automatic retry.
    data object Unreachable : PreparationFailure

    // A TLS failure: "Couldn't make a secure connection".
    data object InsecureConnection : PreparationFailure

    // A pack whose schemaVersion is above 1: the app needs updating, not the server.
    data object NeedsNewerApp : PreparationFailure

    // A pack the app cannot read, and why: over 2 MB, not JSON, no questions it can play.
    data class Unreadable(
        val reason: RejectReason,
    ) : PreparationFailure

    // A pack on the local network, which Android 17 and later let the app reach only with the permission.
    data object LocalNetworkPermissionNeeded : PreparationFailure

    // The device has less room than the pack may need, [neededBytes] with the 50 MB to spare.
    data class NotEnoughSpace(
        val neededBytes: Long,
    ) : PreparationFailure

    // Any other answer: another status (404 included), or redirects and addresses the app will not follow.
    data object UnexpectedResponse : PreparationFailure

    // The session's files could not be written.
    data object StorageFailed : PreparationFailure
}

/** Where a preparation has got to, kept by the coordinator so a recreated screen shows it at once. */
enum class PreparationStage {
    Idle,
    FetchingPack,
    Downloading,
    CuttingOut,
    Finishing,
    Done,
}

/** [done] of [total] steps of [stage]; once Done, [summary] says what the session lost. */
data class PreparationProgress(
    val stage: PreparationStage = PreparationStage.Idle,
    val done: Int = 0,
    val total: Int = 0,
    val summary: DegradeReport? = null,
)

/** What the host is told when the pack request fails this way: for a pack, a 404 is "any other status". */
internal fun failureOf(fetch: FetchFailure): PreparationFailure =
    when (fetch) {
        is FetchFailure.Http ->
            when {
                fetch.status == HTTP_UNAUTHORIZED || fetch.status == HTTP_FORBIDDEN -> PreparationFailure.AccessRefused
                fetch.isTransient -> PreparationFailure.Unreachable
                else -> PreparationFailure.UnexpectedResponse
            }
        FetchFailure.Timeout, FetchFailure.Io -> PreparationFailure.Unreachable
        FetchFailure.Tls -> PreparationFailure.InsecureConnection
        FetchFailure.TooLarge -> PreparationFailure.Unreadable(RejectReason.TooLarge)
        FetchFailure.SchemeNotAllowed, FetchFailure.TooManyRedirects, FetchFailure.InvalidUrl -> PreparationFailure.UnexpectedResponse
    }

/** What the host is told when the pack that arrived cannot be read. */
internal fun failureOf(rejected: Parsed.Rejected): PreparationFailure =
    if (rejected.needsNewerApp) PreparationFailure.NeedsNewerApp else PreparationFailure.Unreadable(rejected.reason)

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
