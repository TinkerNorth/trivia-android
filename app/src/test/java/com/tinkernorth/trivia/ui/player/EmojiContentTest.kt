// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class EmojiContentTest {
    private val cars =
        Question.Emoji(
            QuestionCommon("cars-emoji", funFact = "The race car at the heart of the film is called Lightning McQueen."),
            emoji = "🏎️⚡",
            images = listOf(CAR_URL, BOLT_URL),
            answer = "Cars",
        )
    private val arrived = mapOf(CAR_URL to File(FOLDER, "car-file.png"), BOLT_URL to File(FOLDER, "bolt-file.png"))

    @Test
    fun `the pack's pictures show, in order, when every one of them arrived`() {
        val files = listOf(File(FOLDER, "car-file.png"), File(FOLDER, "bolt-file.png"))
        assertEquals(EmojiRow.Pictures(files, cars.emoji), emojiRowOf(cars, arrived::get))
    }

    @Test
    fun `one missing picture shows the emoji as text instead`() {
        assertEquals(EmojiRow.Text("🏎️⚡"), emojiRowOf(cars) { url -> arrived[url].takeIf { url == CAR_URL } })
    }

    @Test
    fun `a question without pictures shows its emoji as text`() {
        assertEquals(EmojiRow.Text("🐻🍯🎈"), emojiRowOf(cars.copy(emoji = "🐻🍯🎈", images = emptyList()), arrived::get))
    }

    @Test
    fun `the answer shows the row again, the film's title and the fun fact`() {
        assertEquals(EmojiRow.Pictures(arrived.values.toList(), cars.emoji), emojiQuestionOf(cars, arrived::get).row)
        assertEquals(
            SlideContent.EmojiAnswer(EmojiRow.Pictures(arrived.values.toList(), cars.emoji), "Cars", cars.common.funFact),
            emojiAnswerOf(cars, arrived::get),
        )
    }

    @Test
    fun `pictures are squares as large as the row allows, centred both ways`() {
        // Two pictures in a 600 by 100 row: the height limits them.
        assertEquals(listOf(EmojiSlot(188f, 0f, 100f), EmojiSlot(312f, 0f, 100f)), emojiSlotsOf(2, width = 600f, height = 100f, gap = 24f))
        // Eight pictures in a 400 by 100 row: the width limits them.
        val narrow = emojiSlotsOf(8, width = 400f, height = 100f, gap = 24f)
        assertEquals(29f, narrow.first().size, 0.01f)
        assertEquals(35.5f, narrow.first().top, 0.01f)
        assertEquals(400f, narrow.last().left + narrow.last().size, 0.01f)
    }

    @Test
    fun `no pictures need no places`() {
        assertEquals(emptyList<EmojiSlot>(), emojiSlotsOf(0, width = 600f, height = 100f, gap = 24f))
    }

    private companion object {
        const val CAR_URL = "https://example.com/v1/media/emoji/1f3ce.png"
        const val BOLT_URL = "https://example.com/v1/media/emoji/26a1.png"
    }
}
