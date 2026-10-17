// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.ThemeBackgrounds
import com.tinkernorth.trivia.core.slideshow.SlideKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlidePicturesTest {
    private val backgrounds =
        ThemeBackgrounds(
            default = media("bg.png"),
            question = media("q.png"),
            answer = media("a.png"),
            rounds = mapOf(RoundKey.MysteryStar to media("moon.png")),
        )
    private val theme = TINKERNORTH_SLIDE_THEME.copy(backgrounds = backgrounds, decorations = listOf(media("bat.png")))

    @Test
    fun `a slide's background is its round's, else its kind's, else the default`() {
        assertEquals(media("moon.png"), backgroundFor(theme, RoundKey.MysteryStar, SlideKind.Answer))
        assertEquals(media("q.png"), backgroundFor(theme, RoundKey.TrueFalse, SlideKind.Question))
        assertEquals(media("a.png"), backgroundFor(theme, RoundKey.TrueFalse, SlideKind.Answer))
        val plainKinds = theme.copy(backgrounds = backgrounds.copy(question = null, answer = null))
        assertEquals(media("bg.png"), backgroundFor(plainKinds, RoundKey.Emoji, SlideKind.Question))
        assertNull(backgroundFor(TINKERNORTH_SLIDE_THEME, RoundKey.Emoji, SlideKind.Question))
    }

    @Test
    fun `a question slide draws its background, the decorations and the pictogram, and the answer leaves the pictogram out`() {
        val question = trueFalse("q1", image = media("fish.png"))

        assertEquals(listOf("q-file", "bat-file", "fish-file"), pictureFilesOf(question, SlideKind.Question, theme, assets))
        assertEquals(listOf("a-file", "bat-file"), pictureFilesOf(question, SlideKind.Answer, theme, assets))
    }

    @Test
    fun `emoji pictures show on both slides`() {
        val question = emoji("e1", media("a.png"), media("b.png"))

        assertEquals(listOf("q-file", "bat-file", "a-file", "b-file"), pictureFilesOf(question, SlideKind.Question, theme, assets))
    }

    @Test
    fun `a portrait shows its shape on the question and its reveal on the answer`() {
        val question = star("star-ride", PortraitSources(original = media("o.jpg")))

        assertEquals(listOf("moon-file", "bat-file", "mask-file"), pictureFilesOf(question, SlideKind.Question, theme, assets))
        assertEquals(listOf("moon-file", "bat-file", "reveal-file"), pictureFilesOf(question, SlideKind.Answer, theme, assets))
    }

    @Test
    fun `pictures that did not arrive are left out`() {
        val question = trueFalse("q1", image = media("lost.png"))

        assertEquals(emptyList<String>(), pictureFilesOf(question, SlideKind.Question, TINKERNORTH_SLIDE_THEME, assets))
    }

    private companion object {
        val assets =
            SessionAssets(
                packUrl = "${BASE}packs/night.json",
                theme = themeDocumentOf(TINKERNORTH_SLIDE_THEME),
                files =
                    mapOf(
                        media("q.png") to "q-file",
                        media("a.png") to "a-file",
                        media("bg.png") to "bg-file",
                        media("moon.png") to "moon-file",
                        media("bat.png") to "bat-file",
                        media("fish.png") to "fish-file",
                        media("b.png") to "b-file",
                    ),
                portraits = mapOf("star-ride" to StoredPortrait(PortraitMode.OnDevice, mask = "mask-file", reveal = "reveal-file")),
            )
    }
}
