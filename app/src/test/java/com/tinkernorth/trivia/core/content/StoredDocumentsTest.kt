// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.model.ThemeFonts
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

// A kept session's theme and track go through the parser again on restore, so each must come back
// exactly as it was prepared, whatever the theme sets.
class StoredDocumentsTest {
    @Test
    fun `the built-in theme comes back exactly`() {
        assertRoundTrip(TINKERNORTH_SLIDE_THEME)
    }

    @Test
    fun `a theme that sets every colour, font, background and decoration comes back exactly`() {
        val everything =
            TINKERNORTH_SLIDE_THEME.copy(
                id = "pumpkin",
                name = "Pumpkin patch",
                colors =
                    TINKERNORTH_SLIDE_THEME.colors.copy(
                        background = opaque(0x1F1A24),
                        options = listOf(opaque(0xF28C28), opaque(0x7E57C2), opaque(0x43A047), opaque(0xFDD835)),
                        rounds = RoundKey.entries.associateWith { opaque(0x101010 * (it.ordinal + 1)) },
                    ),
                glowAlpha = 0.3f,
                fonts = ThemeFonts(display = "$BASE/display.ttf", body = "$BASE/body.otf"),
                backgrounds =
                    ThemeBackgrounds(
                        default = "$BASE/night.webp",
                        question = "$BASE/q.webp",
                        answer = "$BASE/a.webp",
                        rounds = RoundKey.entries.associateWith { "$BASE/${it.wireName}.webp" },
                    ),
                decorations = listOf("$BASE/bat.png", "$BASE/moon.png", "$BASE/web.png", "$BASE/hat.png"),
            )

        assertRoundTrip(everything)
    }

    @Test
    fun `the sample server's own theme and track come back exactly`() {
        val bytes = File(apiDir(), "sample/v1/catalog.json").readBytes()
        val catalog = (parseCatalog(bytes, CATALOG_URL, APP_VERSION, APP_JSON, false) as Parsed.Ok).model

        assertRoundTrip(catalog.themes.getValue("sample-space"))
        assertRoundTrip(catalog.audio.getValue("sample-chime"))
    }

    @Test
    fun `a track with nothing but its url comes back exactly`() {
        assertRoundTrip(AudioTrack(id = "plain", url = "$BASE/plain.mp3"))
        assertRoundTrip(AudioTrack(id = "quiet", url = "$BASE/quiet.ogg", gainDb = -7.5f, title = "Quiet", attribution = "Someone"))
    }

    private fun assertRoundTrip(theme: SlideTheme) {
        assertEquals(theme, readStoredTheme(themeDocumentOf(theme), CATALOG_URL, APP_JSON, allowCleartext = false))
    }

    private fun assertRoundTrip(track: AudioTrack) {
        assertEquals(track, readStoredAudioTrack(audioTrackDocumentOf(track), CATALOG_URL, APP_JSON, allowCleartext = false))
    }

    private fun apiDir(): File = System.getProperty("trivia.apiDir")?.let(::File) ?: File(appModuleDir().parentFile, "api")

    private fun opaque(rgb: Int): Int = (0xFF shl 24) or rgb

    private companion object {
        const val BASE = "https://example.com/v1/media"
    }
}
