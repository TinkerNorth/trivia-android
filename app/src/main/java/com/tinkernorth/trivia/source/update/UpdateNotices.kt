// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.update

/**
 * What the screens see of update notices. A build that cannot tell the host about a newer release says
 * it is not supported, and the screens then show nothing update-related at all, Settings' UPDATES
 * section included.
 */
interface UpdateNotices {
    val supported: Boolean
}
