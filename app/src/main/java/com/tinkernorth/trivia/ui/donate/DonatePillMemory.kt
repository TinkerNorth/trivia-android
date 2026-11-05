// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

/** How long "Not now" keeps the support reminder away: a day, then it asks again. */
internal const val DONATE_PILL_DISMISS_WINDOW_MS = 24L * 60L * 60L * 1000L

/**
 * Whether the support reminder shows at [nowMs], by Dish's rule: always, unless the host put it off within
 * the last day ([dismissedAtMs], 0 when never) or holds a monthly support plan ([supporter]). The screen
 * decides as it is made, as Dish does when it attaches its pill.
 */
fun donatePillShown(
    dismissedAtMs: Long,
    supporter: Boolean,
    nowMs: Long,
): Boolean = !supporter && nowMs - dismissedAtMs >= DONATE_PILL_DISMISS_WINDOW_MS
