// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.tinkernorth.trivia.architecture.abstracts.AbstractStateSource
import com.tinkernorth.trivia.core.slideshow.EndBehaviour
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SECONDS_PER_SLIDE_CHOICES
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The SLIDESHOW section of Settings. */
data class SlideshowPreferences(
    val musicLevel: MusicLevel = MusicLevel.Medium,
    // One of SECONDS_PER_SLIDE_CHOICES for every slide, or null for each pack's own seconds.
    val secondsPerSlide: Int? = null,
    val endBehaviour: EndBehaviour = EndBehaviour.ShowEnd,
    val slideTheme: SlideThemeChoice = SlideThemeChoice.PackDefault,
)

/**
 * The host's slideshow choices, kept in the cloud-backed user preferences so they come back with a
 * restored device. Each is stored as a fixed string or number; a value this build does not know (one a
 * newer build wrote, or a damaged file) reads as that choice's default.
 */
@Singleton
class SlideshowPreferencesStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : AbstractStateSource<SlideshowPreferences>(
            initialState = readSlideshowPreferences(context),
        ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun setMusicLevel(level: MusicLevel) {
            prefs.edit { putString(KEY_MUSIC_LEVEL, level.toStorageValue()) }
            setState { it.copy(musicLevel = level) }
        }

        /** Every slide shows for [seconds], one of SECONDS_PER_SLIDE_CHOICES; null goes back to each pack's own. */
        fun setSecondsPerSlide(seconds: Int?) {
            require(seconds == null || seconds in SECONDS_PER_SLIDE_CHOICES) { "not a seconds per slide choice" }
            prefs.edit { if (seconds == null) remove(KEY_SECONDS_PER_SLIDE) else putInt(KEY_SECONDS_PER_SLIDE, seconds) }
            setState { it.copy(secondsPerSlide = seconds) }
        }

        fun setEndBehaviour(behaviour: EndBehaviour) {
            prefs.edit { putString(KEY_END_BEHAVIOUR, behaviour.toStorageValue()) }
            setState { it.copy(endBehaviour = behaviour) }
        }

        fun setSlideTheme(choice: SlideThemeChoice) {
            prefs.edit { putString(KEY_SLIDE_THEME, choice.storageValue) }
            setState { it.copy(slideTheme = choice) }
        }

        companion object {
            // Storage keys and values are user-facing through cloud backup of user_preferences.xml;
            // renaming one is a schema migration. Add values, do not rename existing ones.
            const val PREFS_NAME = "user_preferences"
            const val KEY_MUSIC_LEVEL = "slideshow_music_level"
            const val KEY_SECONDS_PER_SLIDE = "slideshow_seconds_per_slide"
            const val KEY_END_BEHAVIOUR = "slideshow_end_behaviour"
            const val KEY_SLIDE_THEME = "slideshow_slide_theme"
        }
    }

internal fun MusicLevel.toStorageValue(): String =
    when (this) {
        MusicLevel.Off -> "off"
        MusicLevel.Low -> "low"
        MusicLevel.Medium -> "medium"
        MusicLevel.High -> "high"
    }

internal fun musicLevelFromStorage(value: String?): MusicLevel =
    MusicLevel.entries.firstOrNull { it.toStorageValue() == value } ?: MusicLevel.Medium

internal fun EndBehaviour.toStorageValue(): String =
    when (this) {
        EndBehaviour.ShowEnd -> "show_end"
        EndBehaviour.StartOver -> "start_over"
    }

internal fun endBehaviourFromStorage(value: String?): EndBehaviour =
    EndBehaviour.entries.firstOrNull { it.toStorageValue() == value } ?: EndBehaviour.ShowEnd

internal fun slideThemeFromStorage(value: String?): SlideThemeChoice =
    SlideThemeChoice.entries.firstOrNull { it.storageValue == value } ?: SlideThemeChoice.PackDefault

internal fun secondsPerSlideFromStorage(value: Int?): Int? = value?.takeIf { it in SECONDS_PER_SLIDE_CHOICES }

private fun readSlideshowPreferences(context: Context): SlideshowPreferences {
    val prefs = context.getSharedPreferences(SlideshowPreferencesStore.PREFS_NAME, Context.MODE_PRIVATE)
    return SlideshowPreferences(
        musicLevel = musicLevelFromStorage(prefs.textOrNull(SlideshowPreferencesStore.KEY_MUSIC_LEVEL)),
        secondsPerSlide = secondsPerSlideFromStorage(prefs.numberOrNull(SlideshowPreferencesStore.KEY_SECONDS_PER_SLIDE)),
        endBehaviour = endBehaviourFromStorage(prefs.textOrNull(SlideshowPreferencesStore.KEY_END_BEHAVIOUR)),
        slideTheme = slideThemeFromStorage(prefs.textOrNull(SlideshowPreferencesStore.KEY_SLIDE_THEME)),
    )
}

// A value of another type under a key, which only a damaged file can hold, makes the typed read throw.
private fun SharedPreferences.textOrNull(key: String): String? =
    try {
        getString(key, null)
    } catch (_: ClassCastException) {
        null
    }

private fun SharedPreferences.numberOrNull(key: String): Int? =
    try {
        if (contains(key)) getInt(key, 0) else null
    } catch (_: ClassCastException) {
        null
    }
