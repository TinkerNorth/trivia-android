// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.content.audioTrackDocumentOf
import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.portrait.PortraitPlan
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
            report = DegradeReport(unknownTypeQuestions = 1, failedPictures = 1, emojiWithoutGlyphs = 1),
        )

    @Test
    fun `assets read back as they were written`() {
        assertEquals(assets, decodeSessionAssets(encodeSessionAssets(assets, json), json))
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

    @Test
    fun `a prepared portrait draws the silhouette's shape and reveals the cutout`() {
        val stored = storedPortraitOf(PortraitPlan.Prepared(media("s.png"), media("c.png")), files::get)

        assertEquals(StoredPortrait(PortraitMode.Prepared, mask = "s1.png", reveal = "c1.png"), stored)
    }

    @Test
    fun `a derived portrait takes its shape from the cutout`() {
        val stored = storedPortraitOf(PortraitPlan.Derived(media("c.png")), files::get)

        assertEquals(StoredPortrait(PortraitMode.Derived, mask = "c1.png", reveal = "c1.png"), stored)
    }

    @Test
    fun `a portrait cut out on the device names the files it was written to`() {
        val cutOut = StoredPortrait(PortraitMode.OnDevice, mask = "ride-mask.png", reveal = "ride-cutout.png")

        assertEquals(cutOut, storedPortraitOf(PortraitPlan.OnDevice(media("o.jpg"), Focus(0.5f, 0.4f)), files::get, cutOut))
    }

    @Test
    fun `an on-device portrait that was never cut out shows as a placeholder with its original`() {
        val stored = storedPortraitOf(PortraitPlan.OnDevice(media("o.jpg"), Focus(0.5f, 0.4f)), files::get)

        assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = "o1.jpg"), stored)
    }

    @Test
    fun `a placeholder reveals the original when it arrived, else nothing`() {
        val withOriginal = storedPortraitOf(PortraitPlan.Placeholder(media("o.jpg")), files::get)
        val withNothing = storedPortraitOf(PortraitPlan.Placeholder(null), files::get)

        assertEquals(StoredPortrait(PortraitMode.Placeholder, reveal = "o1.jpg"), withOriginal)
        assertEquals(StoredPortrait(PortraitMode.Placeholder), withNothing)
    }
}
