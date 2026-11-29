// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeFonts
import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PackMediaTest {
    private val plainTheme = TINKERNORTH_SLIDE_THEME

    @Test
    fun `each question's pictogram, emoji pictures and portrait pictures are fetched in pack order`() {
        val portrait = PortraitSources(silhouette = media("s.png"), cutout = media("c.png"), original = media("o.jpg"))
        val night = pack(trueFalse("q1", image = media("fish.png")), emoji("q2", media("a.png"), media("b.png")), star("q3", portrait))

        val expected =
            listOf(
                MediaFile(media("fish.png"), MediaKind.Image),
                MediaFile(media("a.png"), MediaKind.Image),
                MediaFile(media("b.png"), MediaKind.Image),
                MediaFile(media("s.png"), MediaKind.Image, needsAlpha = true),
                MediaFile(media("c.png"), MediaKind.Image, needsAlpha = true),
                MediaFile(media("o.jpg"), MediaKind.Image),
            )
        assertEquals(expected, mediaOf(night, plainTheme, music = null))
    }

    @Test
    fun `a url used twice is fetched once, needing transparency if any use does`() {
        val portrait = PortraitSources(cutout = media("shared.png"))
        val night = pack(trueFalse("q1", image = media("shared.png")), star("q2", portrait, image = media("shared.png")))

        assertEquals(listOf(MediaFile(media("shared.png"), MediaKind.Image, needsAlpha = true)), mediaOf(night, plainTheme, null))
    }

    @Test
    fun `the theme's fonts, backgrounds and decorations follow the questions, then the pack's own track`() {
        val theme =
            plainTheme.copy(
                fonts = ThemeFonts(display = media("display.ttf"), body = media("body.otf")),
                backgrounds =
                    ThemeBackgrounds(
                        default = media("bg.png"),
                        question = media("q.png"),
                        answer = media("a.png"),
                        rounds = mapOf(RoundKey.MysteryStar to media("moon.png")),
                    ),
                decorations = listOf(media("bat.png")),
            )

        val files = mediaOf(pack(trueFalse("q1")), theme, track("chime"))

        val expected =
            listOf(
                MediaFile(media("display.ttf"), MediaKind.Font),
                MediaFile(media("body.otf"), MediaKind.Font),
                MediaFile(media("bg.png"), MediaKind.Image),
                MediaFile(media("q.png"), MediaKind.Image),
                MediaFile(media("a.png"), MediaKind.Image),
                MediaFile(media("moon.png"), MediaKind.Image),
                MediaFile(media("bat.png"), MediaKind.Image),
                MediaFile(media("chime.ogg"), MediaKind.Audio),
            )
        assertEquals(expected, files)
    }

    @Test
    fun `a pack of text questions in the plain theme with the bundled track downloads nothing`() {
        assertEquals(emptyList<MediaFile>(), mediaOf(pack(trueFalse("q1"), emoji("q2")), plainTheme, null))
    }

    @Test
    fun `the estimate counts every file at its limit`() {
        val files = listOf(MediaFile("i", MediaKind.Image), MediaFile("f", MediaKind.Font), MediaFile("a", MediaKind.Audio))

        assertEquals(1_000L + (8 + 2 + 25) * BYTES_PER_MB, preparationEstimateBytes(1_000, files))
    }

    @Test
    fun `the estimate never passes the 250 MB a pack may download`() {
        val pictures = List(40) { MediaFile("i$it", MediaKind.Image) }

        assertEquals(250L * BYTES_PER_MB, preparationEstimateBytes(2 * BYTES_PER_MB.toLong(), pictures))
    }

    @Test
    fun `emoji questions without pictures, or with one that failed, show their emoji as text`() {
        val whole = emoji("whole", media("a.png"), media("b.png"))
        val broken = emoji("broken", media("a.png"), media("lost.png"))
        val plain = emoji("plain")
        val night = pack(whole, broken, plain, trueFalse("q4"))

        assertEquals(listOf(broken, plain), emojiWithoutPictures(night, keptUrls = setOf(media("a.png"), media("b.png"))))
    }

    // ── The 250 MB budget ───────────────────────────────────────────────────

    @Test
    fun `three downloads wait for outstanding reservations before accepting a smaller grant`() =
        runTest {
            val budget = DownloadBudget(20)
            val first = budget.reserve(8)
            val second = budget.reserve(8)
            val third = async(start = CoroutineStart.UNDISPATCHED) { budget.reserve(8) }
            assertFalse(third.isCompleted)
            budget.settle(first, writtenBytes = 2)
            assertEquals(8, third.await())
            budget.settle(second, writtenBytes = 3)
            budget.settle(8, writtenBytes = 8)
            assertEquals(7, budget.leftBytes)
            assertEquals(7, budget.reserve(8))
        }

    @Test
    fun `what a download did not use goes back`() =
        runTest {
            val budget = DownloadBudget(10)
            val reserved = budget.reserve(8)

            budget.settle(reserved, writtenBytes = 3)

            assertEquals(7, budget.leftBytes)
            assertEquals(7, budget.reserve(25))
        }

    @Test
    fun `a failed download gives everything back and a count past its reservation gives nothing`() =
        runTest {
            val budget = DownloadBudget(10)
            budget.settle(budget.reserve(4), writtenBytes = 0)
            budget.settle(budget.reserve(4), writtenBytes = 9)

            assertEquals(6, budget.leftBytes)
        }
}
