// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import androidx.annotation.ColorRes
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.net.DEFAULT_SERVER_ADDRESS
import com.tinkernorth.trivia.source.store.ServerState
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.dotJoined
import com.tinkernorth.trivia.ui.common.shortUrlOf
import com.tinkernorth.trivia.ui.packs.catalogProblemMessageOf

/** The server in use as the Change server card shows it: its address, marked when it is the default one. */
fun serverLineOf(server: ServerState): UiText =
    if (server.isDefault) UiText.Res(R.string.settings_server_default, listOf(server.address)) else UiText.Verbatim(server.address)

/** The card that goes back to the default server, naming it the short way: trivia.tinkernorth.com. */
fun useDefaultServerLine(): UiText = UiText.Res(R.string.settings_use_default_server, listOf(shortUrlOf(DEFAULT_SERVER_ADDRESS)))

/** The version at the foot of Settings: "1.2.3 · build 10203". */
fun versionLineOf(
    versionName: String,
    versionCode: Int,
): UiText = dotJoined(listOf(UiText.Verbatim(versionName), UiText.Res(R.string.settings_version_build, listOf(versionCode))))

/** How a status line reads: muted while something is under way, then in the colour of how it went. */
enum class StatusTone {
    Pending,
    Success,
    Failure,
}

/** A Seconds per slide chip's choice: [seconds] for every slide, or null for each pack's own seconds. */
data class SecondsChoice(
    val seconds: Int?,
)

/** A line that reports how something went, such as the answer to Check connection. */
data class StatusLine(
    val text: UiText,
    val tone: StatusTone,
)

/**
 * The line under Check connection, or null before the host asks. A server that cannot be reached or
 * read is described in the words the pack list uses for it.
 */
fun connectionStatusOf(check: ConnectionCheck): StatusLine? =
    when (check) {
        ConnectionCheck.Idle -> null
        ConnectionCheck.Checking -> StatusLine(UiText.Res(R.string.settings_checking), StatusTone.Pending)
        is ConnectionCheck.Connected -> StatusLine(connectedLineOf(check.packs), StatusTone.Success)
        is ConnectionCheck.Failed -> StatusLine(catalogProblemMessageOf(check.problem), StatusTone.Failure)
    }

private fun connectedLineOf(packs: Int): UiText =
    if (packs == 0) UiText.Res(R.string.settings_connected_no_packs) else UiText.Plural(R.plurals.settings_connected, packs)

/** The colour a status line is set in: muted while under way, the success green, or the red that reads as text. */
@ColorRes
fun statusColorOf(tone: StatusTone): Int =
    when (tone) {
        StatusTone.Pending -> R.color.colorMuted
        StatusTone.Success -> R.color.colorSuccess
        StatusTone.Failure -> R.color.colorErrorText
    }
