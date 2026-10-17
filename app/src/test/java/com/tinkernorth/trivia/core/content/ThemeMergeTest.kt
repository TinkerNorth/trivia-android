// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeMergeTest {
    private val base = TINKERNORTH_SLIDE_THEME
    private val baseColors = base.colors

    private fun merged(
        fields: String,
        over: SlideTheme = base,
    ): Parsed.Ok<SlideTheme> =
        checkNotNull(parseThemeDocument("""{"id": "pumpkin" $fields}""".toByteArray(), THEME_URL, over, APP_JSON, allowCleartext = false))

    @Test
    fun `a theme of only an id is the base theme under its own id and no name`() {
        val theme = merged("").model
        assertEquals(base.copy(id = "pumpkin", name = null), theme)
    }

    @Test
    fun `each colour the theme sets replaces the base's and nothing else`() {
        val theme = merged(""", "colors": {"accent": "#F28C28"}""").model
        assertEquals(baseColors.copy(accent = 0xFFF28C28.toInt()), theme.colors)
    }

    @Test
    fun `an invalid colour keeps the base's and is noted`() {
        val result = merged(""", "colors": {"accent": "#FFF", "muted": 7, "surface": "#123456"}""")
        assertEquals(baseColors.copy(surface = 0xFF123456.toInt()), result.model.colors)
        assertEquals(setOf("/colors/accent", "/colors/muted"), result.report.defaulted.toSet())
    }

    @Test
    fun `options replace the base's only as exactly four valid colours`() {
        val four = merged(""", "colors": {"options": ["#000001", "#000002", "#000003", "#000004"]}""").model
        assertEquals(listOf(1, 2, 3, 4).map { it or (0xFF shl 24) }, four.colors.options)
        val broken =
            listOf(
                "[\"#000001\", \"#000002\", \"#000003\"]",
                "[\"#000001\", \"#000002\", \"#000003\", \"#FFF\"]",
                "[1, 2, 3, 4]",
                "\"#000001\"",
            )
        broken.forEach { options ->
            val result = merged(""", "colors": {"options": $options}""")
            assertEquals(options, baseColors.options, result.model.colors.options)
            assertEquals(options, listOf("/colors/options"), result.report.defaulted)
        }
    }

    @Test
    fun `round colours merge key by key`() {
        val result = merged(""", "colors": {"rounds": {"emoji": "yellow", "mystery_star": "#7E57C2", "picture_round": "#000000"}}""")
        assertEquals(baseColors.rounds + (RoundKey.MysteryStar to 0xFF7E57C2.toInt()), result.model.colors.rounds)
        assertEquals(listOf("/colors/rounds/emoji"), result.report.defaulted)
    }

    @Test
    fun `glow alpha is clamped into 0 to 1, and anything but a number keeps the base's`() {
        assertEquals(1f, merged(""", "glowAlpha": 1.5""").model.glowAlpha)
        assertEquals(listOf("/glowAlpha"), merged(""", "glowAlpha": 1.5""").report.clamped)
        assertEquals(0f, merged(""", "glowAlpha": -0.5""").model.glowAlpha)
        assertEquals(0.3f, merged(""", "glowAlpha": 0.3""").model.glowAlpha)
        assertEquals(base.glowAlpha, merged(""", "glowAlpha": "0.3"""").model.glowAlpha)
        assertEquals(listOf("/glowAlpha"), merged(""", "glowAlpha": "0.3"""").report.defaulted)
    }

    @Test
    fun `fonts and backgrounds resolve against the document and merge key by key`() {
        val result =
            merged(
                """, "fonts": {"display": "fonts/d.ttf"}, """ +
                    """"backgrounds": {"default": "bg.png", "mystery_star": "ftp://x/y.png", "answer": "../a.png"}""",
            )
        assertEquals(ThemeFonts(display = "https://example.com/v1/fonts/d.ttf"), result.model.fonts)
        assertEquals(
            ThemeBackgrounds(default = "https://example.com/v1/bg.png", answer = "https://example.com/a.png"),
            result.model.backgrounds,
        )
        assertEquals(listOf("/backgrounds/mystery_star"), result.report.defaulted)
    }

    @Test
    fun `decorations keep the first four usable urls`() {
        val result = merged(""", "decorations": ["a.png", "ftp://x/b.png", null, "c.png", "d.png"]""")
        assertEquals(listOf("https://example.com/v1/a.png", "https://example.com/v1/c.png"), result.model.decorations)
        assertEquals(listOf("/decorations/1"), result.report.defaulted)
        assertEquals(listOf("/decorations"), result.report.truncated)
    }

    @Test
    fun `objects of the wrong type are ignored whole`() {
        val result = merged(""", "colors": "dark", "fonts": "f.ttf", "backgrounds": [], "decorations": "a.png"""")
        assertEquals(base.copy(id = "pumpkin", name = null), result.model)
        assertEquals(setOf("/colors", "/fonts", "/backgrounds", "/decorations"), result.report.defaulted.toSet())
    }

    @Test
    fun `a theme merges over whichever base it is given`() {
        val dark = merged(""", "colors": {"accent": "#F28C28"}""").model
        val overDark = merged(""", "name": "Night"""", over = dark).model
        assertEquals(0xFFF28C28.toInt(), overDark.colors.accent)
        assertEquals("Night", overDark.name)
    }

    @Test
    fun `a long name is shortened and a theme without a usable id is no theme`() {
        assertEquals("N".repeat(59) + "…", merged(""", "name": "${"N".repeat(61)}"""").model.name)
        listOf("""{"id": "Pumpkin"}""", """{"name": "No id"}""", """["pumpkin"]""", "pumpkin").forEach { text ->
            assertNull(text, parseThemeDocument(text.toByteArray(), THEME_URL, base, APP_JSON, allowCleartext = false))
        }
    }
}

private const val THEME_URL = "https://example.com/v1/catalog.json"
