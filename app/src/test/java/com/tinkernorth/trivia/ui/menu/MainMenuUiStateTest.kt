// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.menu

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.composer.KeptProgress
import com.tinkernorth.trivia.composer.KeptTrivia
import com.tinkernorth.trivia.composer.MainMenuState
import com.tinkernorth.trivia.source.update.UpdateNoticePhase
import com.tinkernorth.trivia.source.update.UpdateNoticeStatus
import com.tinkernorth.trivia.ui.common.EnglishStrings
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.update.PillLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The main menu's Resume card, read as the host reads it.
class MainMenuUiStateTest {
    private val english = EnglishStrings()

    private fun lineOf(kept: KeptTrivia): String = resumeLineOf(kept).resolve(english)

    @Test
    fun `without a kept trivia there is no Resume card`() {
        assertNull(mainMenuUiStateOf(MainMenuState(), NOW_MS).resume)
    }

    @Test
    fun `the Resume card names the kept trivia's pack`() {
        val card = mainMenuUiStateOf(MainMenuState(kept(progress = KeptProgress.Paused)), NOW_MS).resume

        assertEquals("Movie night", card?.packTitle)
        assertEquals("Movie night · $POSITION · Paused", card?.line?.resolve(english))
    }

    @Test
    fun `a paused trivia says where it stands, and that the answer shows when it does`() {
        assertEquals("Movie night · $POSITION · Paused", lineOf(kept(progress = KeptProgress.Paused)))
        assertEquals("Movie night · $POSITION · Answer · Paused", lineOf(kept(progress = KeptProgress.Paused, onAnswer = true)))
    }

    @Test
    fun `the position and ready to start are unbreakable phrases, so a wrapped line never splits them`() {
        assertEquals(POSITION, english.string(R.string.menu_resume_position, 12, 60))
        assertTrue(lineOf(kept(progress = KeptProgress.Paused)).contains(POSITION))
        assertEquals("Ready${NBSP}to${NBSP}start", english.string(R.string.menu_resume_ready))
    }

    @Test
    fun `a trivia not started yet is ready to start, wherever its snapshot points`() {
        assertEquals("Movie night · Ready${NBSP}to${NBSP}start", lineOf(kept(progress = KeptProgress.NotStarted, onAnswer = true)))
    }

    @Test
    fun `a trivia at its end has finished`() {
        assertEquals("Movie night · Finished", lineOf(kept(progress = KeptProgress.Finished, onAnswer = true)))
    }

    @Test
    fun `the support reminder shows on a menu that was never told not now`() {
        assertTrue(mainMenuUiStateOf(MainMenuState(), NOW_MS).supportReminder)
    }

    @Test
    fun `not now keeps the reminder off the menu for a day, by the clock the menu is made with`() {
        val putOff = MainMenuState(reminderDismissedAtMs = NOW_MS)

        assertFalse(mainMenuUiStateOf(putOff, NOW_MS + DAY_MS - 1).supportReminder)
        assertTrue(mainMenuUiStateOf(putOff, NOW_MS + DAY_MS).supportReminder)
    }

    @Test
    fun `the update notice shows only while a release is on offer`() {
        assertNull(mainMenuUiStateOf(MainMenuState(), NOW_MS).update)
        assertNull(mainMenuUiStateOf(MainMenuState(update = UpdateNoticeStatus(phase = UpdateNoticePhase.UpToDate)), NOW_MS).update)

        val offered = UpdateNoticeStatus(phase = UpdateNoticePhase.Available, availableVersion = "1.2.0", downloadUrl = RELEASE_PAGE)
        val copy = mainMenuUiStateOf(MainMenuState(update = offered), NOW_MS).update

        assertEquals(PillLine.WithVersion(R.string.update_pill_headline, "1.2.0"), copy?.headline)
        assertTrue(copy?.dismissible == true)
    }

    @Test
    fun `a monthly supporter's menu never shows the reminder`() {
        assertFalse(mainMenuUiStateOf(MainMenuState(supporter = true), NOW_MS).supportReminder)
    }
}

// Built from the character itself: the formatter turns an escape in a test input into the character.
private val NBSP = Char(0xA0)
private const val NOW_MS = 1_790_000_000_000L
private const val RELEASE_PAGE = "https://example.invalid"
private const val DAY_MS = 24L * 60 * 60 * 1000
private val POSITION = "Question${NBSP}12${NBSP}of${NBSP}60"

private fun kept(
    progress: KeptProgress,
    onAnswer: Boolean = false,
): KeptTrivia = KeptTrivia("Movie night", questionNumber = 12, questionCount = 60, onAnswer = onAnswer, progress = progress)
