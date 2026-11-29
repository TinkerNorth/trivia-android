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

        assertEquals(
            listOf("q-file.png", "bat-file.png", "fish-file.png"),
            pictureFilesOf(question, SlideKind.Question, theme, assets).map(SlidePicture::name),
        )
        assertEquals(
            listOf("a-file.png", "bat-file.png"),
            pictureFilesOf(question, SlideKind.Answer, theme, assets).map(SlidePicture::name),
        )
    }

    @Test
    fun `emoji pictures show on both slides`() {
        val question = emoji("e1", media("a.png"), media("b.png"))

        assertEquals(
            listOf("q-file.png", "bat-file.png", "a-file.png", "b-file.png"),
            pictureFilesOf(question, SlideKind.Question, theme, assets).map(SlidePicture::name),
        )
    }

    @Test
    fun `the emoji row exposes its length and kind for sizing, and falls back to text when incomplete`() {
        val question = emoji("e1", media("a.png"), media("b.png"))
        val slots = pictureFilesOf(question, SlideKind.Answer, theme, assets).filter { it.slot is PictureSlot.Emoji }
        val size = PictureSlot.Emoji(SlideKind.Answer, 2)
        assertEquals(listOf(SlidePicture("a-file.png", size), SlidePicture("b-file.png", size)), slots)
        val partial = assets.copy(files = assets.files - media("b.png"))
        assertEquals(
            emptyList<SlidePicture>(),
            pictureFilesOf(question, SlideKind.Question, theme, partial).filter {
                it.slot is PictureSlot.Emoji
            },
        )
    }

    @Test
    fun `an emoji file that arrived as audio makes the entire row fall back to text`() {
        val question = emoji("e1", media("a.png"), media("b.png"))
        val mixed = assets.copy(files = assets.files + (media("b.png") to "actually-audio.ogg"))
        val slots = pictureFilesOf(question, SlideKind.Question, theme, mixed)
        assertEquals(emptyList<SlidePicture>(), slots.filter { it.slot is PictureSlot.Emoji })
    }

    @Test
    fun `a portrait shows its shape on the question and its reveal on the answer`() {
        val question = star("star-ride", PortraitSources(original = media("o.jpg")))

        assertEquals(
            listOf("moon-file.png", "bat-file.png", "mask-file.png"),
            pictureFilesOf(question, SlideKind.Question, theme, assets).map(SlidePicture::name),
        )
        assertEquals(
            listOf("moon-file.png", "bat-file.png", "reveal-file.png"),
            pictureFilesOf(question, SlideKind.Answer, theme, assets).map(SlidePicture::name),
        )
    }

    @Test
    fun `pictures that did not arrive are left out`() {
        val question = trueFalse("q1", image = media("lost.png"))

        assertEquals(emptyList<SlidePicture>(), pictureFilesOf(question, SlideKind.Question, TINKERNORTH_SLIDE_THEME, assets))
    }

    private companion object {
        val assets =
            SessionAssets(
                packUrl = "${BASE}packs/night.json",
                theme = themeDocumentOf(TINKERNORTH_SLIDE_THEME),
                files =
                    mapOf(
                        media("q.png") to "q-file.png",
                        media("a.png") to "a-file.png",
                        media("bg.png") to "bg-file.png",
                        media("moon.png") to "moon-file.png",
                        media("bat.png") to "bat-file.png",
                        media("fish.png") to "fish-file.png",
                        media("b.png") to "b-file.png",
                    ),
                portraits = mapOf("star-ride" to StoredPortrait(PortraitMode.OnDevice, mask = "mask-file.png", reveal = "reveal-file.png")),
            )
    }
}
