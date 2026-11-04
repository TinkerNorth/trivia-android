// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.update

import javax.inject.Inject

/**
 * No update notices: Google Play updates a Play-distributed app itself, and the GitHub build has no
 * update check yet, so no screen shows anything about updates.
 */
class NoUpdateNotices
    @Inject
    constructor() : UpdateNotices {
        override val supported: Boolean = false
    }
