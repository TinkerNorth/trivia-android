// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.support

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * The GitHub build's tips and sponsorships go through other sites, so it never knows of a monthly
 * supporter: the support reminder keeps to its day away alone.
 */
class NoSupporterStatus
    @Inject
    constructor() : SupporterStatus {
        override val active: StateFlow<Boolean> = MutableStateFlow(false)
    }
