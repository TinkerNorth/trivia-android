// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import com.tinkernorth.trivia.core.slideshow.EndBehaviour
import com.tinkernorth.trivia.core.slideshow.MusicLevel
import com.tinkernorth.trivia.core.slideshow.SECONDS_PER_SLIDE_CHOICES
import com.tinkernorth.trivia.core.slideshow.SlideThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class SlideshowPreferencesStoreTest {
    @Test
    fun `a fresh install plays medium music for each pack's own seconds, ends on the end screen and uses the pack's theme`() {
        val (context, _) = mapBackedPrefs()

        val preferences = SlideshowPreferencesStore(context).state.value

        assertEquals(SlideshowPreferences(MusicLevel.Medium, null, EndBehaviour.ShowEnd, SlideThemeChoice.PackDefault), preferences)
        verifyOnlyPrefsFile(context, USER_PREFERENCES_FILE)
    }

    @Test
    fun `every choice is published, saved and read back after a restart`() {
        val (context, _) = mapBackedPrefs()
        val store = SlideshowPreferencesStore(context)
        val chosen = SlideshowPreferences(MusicLevel.Low, 45, EndBehaviour.StartOver, SlideThemeChoice.TinkerNorthLight)

        store.setMusicLevel(chosen.musicLevel)
        store.setSecondsPerSlide(chosen.secondsPerSlide)
        store.setEndBehaviour(chosen.endBehaviour)
        store.setSlideTheme(chosen.slideTheme)

        assertEquals(chosen, store.state.value)
        assertEquals(chosen, SlideshowPreferencesStore(context).state.value)
    }

    @Test
    fun `the stored values are fixed strings and numbers`() {
        val (context, backing) = mapBackedPrefs()
        val store = SlideshowPreferencesStore(context)

        store.setMusicLevel(MusicLevel.High)
        store.setSecondsPerSlide(20)
        store.setEndBehaviour(EndBehaviour.StartOver)
        store.setSlideTheme(SlideThemeChoice.TinkerNorthDark)

        val expected =
            mapOf(
                "slideshow_music_level" to "high",
                "slideshow_seconds_per_slide" to 20,
                "slideshow_end_behaviour" to "start_over",
                "slideshow_slide_theme" to "tinkernorth",
            )
        assertEquals(expected, backing.toMap())
    }

    @Test
    fun `each level, ending and theme has its own stored value`() {
        assertEquals(listOf("off", "low", "medium", "high"), MusicLevel.entries.map { it.toStorageValue() })
        assertEquals(listOf("show_end", "start_over"), EndBehaviour.entries.map { it.toStorageValue() })
        assertEquals(listOf("pack", "tinkernorth", "tinkernorth-light"), SlideThemeChoice.entries.map { it.storageValue })
        for (level in MusicLevel.entries) assertEquals(level, musicLevelFromStorage(level.toStorageValue()))
        for (ending in EndBehaviour.entries) assertEquals(ending, endBehaviourFromStorage(ending.toStorageValue()))
        for (theme in SlideThemeChoice.entries) assertEquals(theme, slideThemeFromStorage(theme.storageValue))
    }

    @Test
    fun `going back to each pack's own seconds removes the stored number`() {
        val (context, backing) = mapBackedPrefs()
        val store = SlideshowPreferencesStore(context)
        store.setSecondsPerSlide(60)

        store.setSecondsPerSlide(null)

        assertEquals(null, store.state.value.secondsPerSlide)
        assertFalse(backing.containsKey(SlideshowPreferencesStore.KEY_SECONDS_PER_SLIDE))
    }

    @Test
    fun `only the offered seconds can be chosen`() {
        val (context, _) = mapBackedPrefs()
        val store = SlideshowPreferencesStore(context)

        for (seconds in listOf(5, 25, 300)) {
            assertThrows("$seconds", IllegalArgumentException::class.java) { store.setSecondsPerSlide(seconds) }
        }
        for (seconds in SECONDS_PER_SLIDE_CHOICES) store.setSecondsPerSlide(seconds)
    }

    @Test
    fun `values this build does not know read as each choice's default`() {
        val unknown =
            mutableMapOf<String, Any?>(
                SlideshowPreferencesStore.KEY_MUSIC_LEVEL to "loud",
                SlideshowPreferencesStore.KEY_SECONDS_PER_SLIDE to 25,
                SlideshowPreferencesStore.KEY_END_BEHAVIOUR to "rewind",
                SlideshowPreferencesStore.KEY_SLIDE_THEME to "halloween",
            )
        val (context, _) = mapBackedPrefs(unknown)

        assertEquals(SlideshowPreferences(), SlideshowPreferencesStore(context).state.value)
    }

    @Test
    fun `values of another type read as each choice's default`() {
        val damaged =
            mutableMapOf<String, Any?>(
                SlideshowPreferencesStore.KEY_MUSIC_LEVEL to 3,
                SlideshowPreferencesStore.KEY_SECONDS_PER_SLIDE to "45",
                SlideshowPreferencesStore.KEY_END_BEHAVIOUR to true,
                SlideshowPreferencesStore.KEY_SLIDE_THEME to 1L,
            )
        val (context, _) = mapBackedPrefs(damaged)

        assertEquals(SlideshowPreferences(), SlideshowPreferencesStore(context).state.value)
    }
}
