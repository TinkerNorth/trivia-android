// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import androidx.annotation.IdRes
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.slideshow.EndBehaviour
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice

// SLIDESHOW's rows of chips and the choices they stand for, both ways, in the shape of the store's values.

// The Seconds per slide chips in the order they stand, each with the seconds it picks.
internal val SECONDS_CHIPS: List<Pair<Int, SecondsChoice>> =
    listOf(
        R.id.chipSecondsPack to SecondsChoice(null),
        R.id.chipSeconds15 to SecondsChoice(15),
        R.id.chipSeconds20 to SecondsChoice(20),
        R.id.chipSeconds30 to SecondsChoice(30),
        R.id.chipSeconds45 to SecondsChoice(45),
        R.id.chipSeconds60 to SecondsChoice(60),
    )

// Each mapper from a chip id answers null for an id that is not one of its row's chips, which a group
// can briefly hand over as an empty selection while the screen is made again.

@IdRes
fun chipForMusic(level: MusicLevel): Int =
    when (level) {
        MusicLevel.Off -> R.id.chipMusicOff
        MusicLevel.Low -> R.id.chipMusicLow
        MusicLevel.Medium -> R.id.chipMusicMedium
        MusicLevel.High -> R.id.chipMusicHigh
    }

fun musicForChip(
    @IdRes chipId: Int?,
): MusicLevel? = MusicLevel.entries.firstOrNull { chipForMusic(it) == chipId }

/** The chip for [seconds] per slide; a number Settings does not offer shows as the pack's own. */
@IdRes
fun chipForSeconds(seconds: Int?): Int {
    val chip = SECONDS_CHIPS.firstOrNull { (_, choice) -> choice.seconds == seconds }
    return chip?.first ?: R.id.chipSecondsPack
}

fun secondsForChip(
    @IdRes chipId: Int?,
): SecondsChoice? = SECONDS_CHIPS.firstOrNull { (id, _) -> id == chipId }?.second

@IdRes
fun chipForEnd(behaviour: EndBehaviour): Int =
    when (behaviour) {
        EndBehaviour.ShowEnd -> R.id.chipEndShow
        EndBehaviour.StartOver -> R.id.chipEndStartOver
    }

fun endForChip(
    @IdRes chipId: Int?,
): EndBehaviour? = EndBehaviour.entries.firstOrNull { chipForEnd(it) == chipId }

@IdRes
fun chipForTheme(choice: SlideThemeChoice): Int =
    when (choice) {
        SlideThemeChoice.PackDefault -> R.id.chipThemePack
        SlideThemeChoice.TinkerNorthDark -> R.id.chipThemeDark
        SlideThemeChoice.TinkerNorthLight -> R.id.chipThemeLight
    }

fun themeForChip(
    @IdRes chipId: Int?,
): SlideThemeChoice? = SlideThemeChoice.entries.firstOrNull { chipForTheme(it) == chipId }
