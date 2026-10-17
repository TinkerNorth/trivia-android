// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class LimitsTest {
    @Test
    fun `the byte and pixel limits are the documented ones`() {
        assertEquals(2_097_152, MAX_DOCUMENT_BYTES)
        assertEquals(8_388_608, MAX_IMAGE_BYTES)
        assertEquals(2_097_152, MAX_FONT_BYTES)
        assertEquals(26_214_400, MAX_AUDIO_BYTES)
        assertEquals(262_144_000L, MAX_PACK_DOWNLOAD_BYTES)
        assertEquals(52_428_800L, FREE_SPACE_MARGIN_BYTES)
        assertEquals(4096, MAX_IMAGE_SIDE_PX)
        assertEquals(16_000_000, MAX_IMAGE_PIXELS)
        assertEquals(2048, MAX_URL_LENGTH)
        assertEquals(5, MAX_REDIRECTS)
    }

    @Test
    fun `the count limits are the documented ones`() {
        assertEquals(listOf(200, 32, 32, 500), listOf(MAX_PACK_ENTRIES, MAX_CATALOG_THEMES, MAX_CATALOG_AUDIO_TRACKS, MAX_QUESTIONS))
        assertEquals(listOf(2, 4, 1, 3, 1, 8), listOf(MIN_OPTIONS, MAX_OPTIONS, MIN_CLUES, MAX_CLUES, MIN_EMOJI_IMAGES, MAX_EMOJI_IMAGES))
        assertEquals(listOf(4, 50), listOf(MAX_DECORATIONS, MAX_CREDITS))
    }

    @Test
    fun `the text limits are the documented ones`() {
        val required =
            listOf(
                MAX_PROMPT_LENGTH,
                MAX_STATEMENT_LENGTH,
                MAX_LINE_LENGTH,
                MAX_OPTION_LENGTH,
                MAX_ANSWER_LENGTH,
                MAX_NAME_LENGTH,
                MAX_CLUE_LENGTH,
                MAX_EMOJI_LENGTH,
                MAX_ENTRY_TITLE_LENGTH,
                MAX_MIXED_UP_TITLE_CHARACTERS,
                MAX_MIXED_UP_TITLE_WORDS,
            )
        assertEquals(listOf(200, 200, 200, 60, 60, 60, 120, 64, 60, 32, 5), required)
        val optional =
            listOf(
                MAX_FUN_FACT_LENGTH,
                MAX_REVEAL_LENGTH,
                MAX_HINT_LENGTH,
                MAX_FULL_LINE_LENGTH,
                MAX_SPEAKER_LENGTH,
                MAX_MOVIE_LENGTH,
                MAX_PACK_TITLE_LENGTH,
                MAX_THEME_NAME_LENGTH,
                MAX_AUDIO_TEXT_LENGTH,
                MAX_ATTRIBUTION_LENGTH,
                MAX_DESCRIPTION_LENGTH,
                MAX_AUDIENCE_LENGTH,
                MAX_CREDIT_LENGTH,
                MAX_PORTRAIT_CREDIT_LENGTH,
            )
        assertEquals(listOf(240, 120, 120, 260, 60, 60, 60, 60, 60, 240, 200, 40, 200, 200), optional)
        assertEquals(35, MAX_LANGUAGE_TAG_LENGTH)
    }
}
