// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.QuestionCommon
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.ui.common.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class StarContentTest {
    private val fileNamed: (String) -> File? = { name -> File(FOLDER, name) }

    private fun question(portrait: StoredPortrait?) = starQuestionOf(ARMSTRONG, portrait, fileNamed)

    private fun answer(portrait: StoredPortrait?) = starAnswerOf(ARMSTRONG, portrait, fileNamed)

    // ── The question's words ────────────────────────────────────────────────

    @Test
    fun `the clues are numbered from 1, hardest first, under a line that counts them`() {
        val content = question(null)

        assertEquals(UiText.Res(R.string.slide_star_lead_three), content.lead)
        assertEquals(listOf("1", "2", "3"), content.clues.map(Clue::number))
        assertEquals(ARMSTRONG.clues, content.clues.map(Clue::text))
    }

    @Test
    fun `the line says one or two clues when there are fewer`() {
        val one = ARMSTRONG.copy(clues = listOf("I commanded Apollo 11."))
        val two = ARMSTRONG.copy(clues = ARMSTRONG.clues.take(2))

        assertEquals(UiText.Res(R.string.slide_star_lead_one), starQuestionOf(one, null, fileNamed).lead)
        assertEquals(UiText.Res(R.string.slide_star_lead_two), starQuestionOf(two, null, fileNamed).lead)
        assertEquals(listOf(Clue("1", "I commanded Apollo 11.")), starQuestionOf(one, null, fileNamed).clues)
    }

    // ── The four portrait modes ─────────────────────────────────────────────

    @Test
    fun `a prepared portrait shows its silhouette, then its cutout`() {
        val prepared = StoredPortrait(PortraitMode.Prepared, mask = MASK, reveal = CUTOUT)

        assertEquals(StarPicture.Silhouette(File(FOLDER, MASK), FOCUS), question(prepared).picture)
        assertEquals(StarPicture.Cutout(File(FOLDER, CUTOUT), FOCUS), answer(prepared).picture)
    }

    @Test
    fun `a derived portrait shows the silhouette made from its cutout, then the cutout`() {
        val derived = StoredPortrait(PortraitMode.Derived, mask = MASK, reveal = CUTOUT)

        assertEquals(StarPicture.Silhouette(File(FOLDER, MASK), FOCUS), question(derived).picture)
        assertEquals(StarPicture.Cutout(File(FOLDER, CUTOUT), FOCUS), answer(derived).picture)
    }

    @Test
    fun `a portrait cut out on the device shows its own mask, then its own cutout`() {
        val cutOut = StoredPortrait(PortraitMode.OnDevice, mask = MASK, reveal = "star-armstrong.cutout.png")

        assertEquals(StarPicture.Silhouette(File(FOLDER, MASK), FOCUS), question(cutOut).picture)
        assertEquals(StarPicture.Cutout(File(FOLDER, "star-armstrong.cutout.png"), FOCUS), answer(cutOut).picture)
    }

    @Test
    fun `a placeholder with its original photo asks with a question mark and answers with the photo`() {
        // How an on-device portrait plays until this device can cut one out.
        val placeholder = StoredPortrait(PortraitMode.Placeholder, reveal = ORIGINAL)

        assertEquals(StarPicture.Unknown, question(placeholder).picture)
        assertEquals(StarPicture.Photo(File(FOLDER, ORIGINAL), FOCUS), answer(placeholder).picture)
    }

    @Test
    fun `a placeholder with no picture at all asks with a question mark and answers with the initials`() {
        val placeholder = StoredPortrait(PortraitMode.Placeholder)

        assertEquals(StarPicture.Unknown, question(placeholder).picture)
        assertEquals(StarPicture.Initials("NA"), answer(placeholder).picture)
    }

    @Test
    fun `a star the session has no portrait for plays as a placeholder with nothing to reveal`() {
        assertEquals(StarPicture.Unknown, question(null).picture)
        assertEquals(StarPicture.Initials("NA"), answer(null).picture)
    }

    @Test
    fun `a cut-out portrait whose mask is not named asks with a question mark but still reveals the cutout`() {
        val maskless = StoredPortrait(PortraitMode.Prepared, mask = null, reveal = CUTOUT)

        assertEquals(StarPicture.Unknown, question(maskless).picture)
        assertEquals(StarPicture.Cutout(File(FOLDER, CUTOUT), FOCUS), answer(maskless).picture)
    }

    @Test
    fun `a focus outside the picture centres the medallion where a face usually is`() {
        val lost = ARMSTRONG.copy(portrait = ARMSTRONG.portrait.copy(focus = Focus(1.5f, 0.3f)))
        val prepared = StoredPortrait(PortraitMode.Prepared, mask = MASK, reveal = CUTOUT)

        assertEquals(StarPicture.Silhouette(File(FOLDER, MASK), DEFAULT_FOCUS), starQuestionOf(lost, prepared, fileNamed).picture)
        assertEquals(StarPicture.Cutout(File(FOLDER, CUTOUT), DEFAULT_FOCUS), starAnswerOf(lost, prepared, fileNamed).picture)
    }

    // ── The answer's words ──────────────────────────────────────────────────

    @Test
    fun `the answer names the star with the reveal line, the fun fact and the credit`() {
        val content = answer(StoredPortrait(PortraitMode.Placeholder))

        assertEquals("Neil Armstrong", content.name)
        assertEquals("He stepped onto the Moon in July 1969.", content.reveal)
        assertEquals("His boot prints are still on the Moon.", content.funFact)
        assertEquals("Photo: NASA, public domain, via Wikimedia Commons", content.credit)
    }

    @Test
    fun `an answer without a reveal line, a fun fact or a credit leaves them out`() {
        val bare = ARMSTRONG.copy(common = QuestionCommon("star-armstrong"), reveal = null, portrait = PortraitSources())

        val content = starAnswerOf(bare, null, fileNamed)

        assertNull(content.reveal)
        assertNull(content.funFact)
        assertNull(content.credit)
    }

    // ── Initials ────────────────────────────────────────────────────────────

    @Test
    fun `initials are the first letters of the first two words, in capitals`() {
        assertEquals("NA", initialsOf("Neil Armstrong"))
        assertEquals("NA", initialsOf("Neil Alden Armstrong, the first person to walk upon the Moon"))
        assertEquals("MJ", initialsOf("  mae   jemison "))
        assertEquals("LM", initialsOf("Lin-Manuel Miranda"))
        assertEquals("Z", initialsOf("Zendaya"))
    }

    @Test
    fun `initials skip what is not a letter or digit, keep accents and whole characters`() {
        assertEquals("5C", initialsOf("50 Cent"))
        assertEquals("ÉZ", initialsOf("émile Zola"))
        assertEquals("DS", initialsOf("“Dr. Seuss”"))
        val fraktur = String(Character.toChars(FRAKTUR_A))
        assertEquals(fraktur + "B", initialsOf("${fraktur}lice Bell"))
    }

    @Test
    fun `a name of neither letters nor digits has no initials`() {
        assertEquals("", initialsOf(""))
        assertEquals("", initialsOf("!!! ???"))
    }

    @Test
    fun `each picture names the file it draws`() {
        val file = File(FOLDER, MASK)

        assertEquals(file, StarPicture.Silhouette(file, FOCUS).file)
        assertEquals(file, StarPicture.Cutout(file, FOCUS).file)
        assertEquals(file, StarPicture.Photo(file, FOCUS).file)
        assertNull(StarPicture.Unknown.file)
        assertNull(StarPicture.Initials("NA").file)
    }

    private companion object {
        const val MASK = "star-armstrong.mask.png"
        const val CUTOUT = "cutout-file.png"
        const val ORIGINAL = "original-file.jpg"

        // MATHEMATICAL FRAKTUR CAPITAL A, a letter outside the Basic Multilingual Plane.
        const val FRAKTUR_A = 0x1D504
        val FOCUS = Focus(0.45f, 0.3f)

        val ARMSTRONG =
            Question.MysteryStar(
                QuestionCommon("star-armstrong", funFact = "His boot prints are still on the Moon."),
                "Neil Armstrong",
                listOf("I flew the X-15 rocket plane.", "I commanded Apollo 11.", "In 1969 I walked on the Moon."),
                reveal = "He stepped onto the Moon in July 1969.",
                portrait =
                    PortraitSources(
                        cutout = "https://example.com/v1/media/armstrong-cutout.png",
                        credit = "Photo: NASA, public domain, via Wikimedia Commons",
                        focus = FOCUS,
                    ),
            )
    }
}
