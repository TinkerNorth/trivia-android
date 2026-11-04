// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.content.audioTrackDocumentOf
import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.di.AppModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionAssetsTest {
    private val json = AppModule.provideJson()
    private val files = mapOf(media("s.png") to "s1.png", media("c.png") to "c1.png", media("o.jpg") to "o1.jpg")

    private val assets =
        SessionAssets(
            packUrl = "${BASE}packs/night.json",
            theme = themeDocumentOf(TINKERNORTH_SLIDE_THEME),
            music = audioTrackDocumentOf(track("chime")),
            files = files,
            portraits = mapOf("star-ride" to StoredPortrait(PortraitMode.Placeholder, reveal = "o1.jpg")),
            emojiWithoutGlyphs = listOf("pooh-emoji"),
            report = DegradeReport(unknownTypeQuestions = 1, failedPictures = 1, emojiWithoutGlyphs = 1, portraitsNotCutOut = 1),
        )

    @Test
    fun `assets read back as they were written`() {
        assertEquals(assets, decodeSessionAssets(encodeSessionAssets(assets, json), json))
    }

    @Test
    fun `assets written before portraits left uncut were counted read with none`() {
        val older = encodeSessionAssets(assets, json).decodeToString().replace(",\"portraitsNotCutOut\":1", "")

        val report = decodeSessionAssets(older.toByteArray(), json)?.report
        assertEquals(DegradeReport(unknownTypeQuestions = 1, failedPictures = 1, emojiWithoutGlyphs = 1), report)
    }

    @Test
    fun `assets in another layout read as nothing`() {
        val newer = encodeSessionAssets(assets.copy(formatVersion = ASSETS_FORMAT_VERSION + 1), json)

        assertNull(decodeSessionAssets(newer, json))
    }

    @Test
    fun `damaged assets read as nothing`() {
        val whole = encodeSessionAssets(assets, json)

        assertNull(decodeSessionAssets(whole.copyOf(whole.size / 2), json))
        assertNull(decodeSessionAssets("""{"formatVersion": 1}""".toByteArray(), json))
        assertNull(decodeSessionAssets("""{"formatVersion": 1, "packUrl": 7, "theme": {"id": "x"}}""".toByteArray(), json))
        assertNull(decodeSessionAssets(ByteArray(0), json))
    }
}
