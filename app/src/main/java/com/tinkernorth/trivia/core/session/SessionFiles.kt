// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import java.security.MessageDigest

// What a session's folder holds, by name. The names are a format: a kept session is read back by
// them after the app restarts, so add names, never rename one.

/** The pack document exactly as it was downloaded, so the session can be read again after a restart. */
const val PACK_FILE = "pack.json"

/** What preparation made of the pack: where each file went, how each portrait is drawn, what degraded. */
const val ASSETS_FILE = "assets.json"

/** The name of the file that holds the media at [url]: the SHA-256 of the URL, then [extension]. */
fun mediaFileName(
    url: String,
    extension: String,
): String = "${mediaBaseName(url)}.$extension"

/** The SHA-256 of [url], which names its file before its first bytes say what it is. */
fun mediaBaseName(url: String): String = sha256Hex(url.toByteArray())

/** [bytes]' SHA-256 in lower-case hex. */
fun sha256Hex(bytes: ByteArray): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }
