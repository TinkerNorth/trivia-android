// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.support

import kotlinx.coroutines.flow.StateFlow

/**
 * Whether the host holds a monthly support plan: the one thing that keeps the support reminder away for
 * good, since a one-time tip does not. Each build binds its own: the Google Play build knows of the plan
 * Google Play sold, and the GitHub build, whose tips go through other sites, never knows of one.
 */
interface SupporterStatus {
    val active: StateFlow<Boolean>
}
