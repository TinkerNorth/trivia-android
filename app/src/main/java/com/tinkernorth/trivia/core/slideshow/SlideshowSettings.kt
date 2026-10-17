// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.slideshow

import com.tinkernorth.trivia.core.model.TINKERNORTH_LIGHT_THEME_ID
import com.tinkernorth.trivia.core.model.TINKERNORTH_THEME_ID

/** How loud the music plays (Settings, Music): the player's volume before the track's own gain. */
enum class MusicLevel(
    val volume: Float,
) {
    Off(0f),
    Low(0.35f),
    Medium(0.6f),
    High(1f),
}

/**
 * The slide theme the host picked in Settings: the pack's own, or one of the app's two, which then
 * wins over whatever the pack asks for. [storageValue] is what a session's snapshot records as its
 * theme choice: a schema, so add values, never rename one.
 */
enum class SlideThemeChoice(
    val storageValue: String,
    // The built-in theme the choice stands for; null for the pack's own.
    val themeId: String?,
) {
    PackDefault("pack", null),
    TinkerNorthDark("tinkernorth", TINKERNORTH_THEME_ID),
    TinkerNorthLight("tinkernorth-light", TINKERNORTH_LIGHT_THEME_ID),
}

/** The seconds per slide Settings offers besides each pack's own. */
val SECONDS_PER_SLIDE_CHOICES: List<Int> = listOf(15, 20, 30, 45, 60)
