// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.media.ImageFormat
import com.tinkernorth.trivia.core.media.ImageHeader
import com.tinkernorth.trivia.core.model.ParseReport
import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.SkippedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DegradeReportTest {
    private val opaque = ImageHeader(ImageFormat.Jpeg, 640, 480, hasAlpha = false)
    private val clear = ImageHeader(ImageFormat.Png, 480, 600, hasAlpha = true)

    @Test
    fun `skipped questions are split into unknown types and the rest`() {
        val parse =
            ParseReport(
                skipped =
                    listOf(
                        SkippedItem("/questions/3", "castle", SkipReason.UnknownType),
                        SkippedItem("/questions/5", "long", SkipReason.TooLong),
                        SkippedItem("/questions/7", "twice", SkipReason.DuplicateId),
                    ),
            )

        val report = degradeReportOf(parse, emptyList(), emptyMap(), emojiWithoutGlyphs = 0)

        assertEquals(1, report.unknownTypeQuestions)
        assertEquals(2, report.unreadableQuestions)
    }

    @Test
    fun `a picture that did not arrive counts once, and so does a silhouette without transparency`() {
        val files =
            listOf(
                MediaFile(media("lost.png"), MediaKind.Image),
                MediaFile(media("opaque-silhouette.png"), MediaKind.Image, needsAlpha = true),
                MediaFile(media("photo.jpg"), MediaKind.Image),
                MediaFile(media("cutout.png"), MediaKind.Image, needsAlpha = true),
            )
        val outcomes =
            mapOf(
                media("lost.png") to MediaOutcome.Missing,
                media("opaque-silhouette.png") to MediaOutcome.Kept("s.png", opaque),
                media("photo.jpg") to MediaOutcome.Kept("p.jpg", opaque),
                media("cutout.png") to MediaOutcome.Kept("c.png", clear),
            )

        val report = degradeReportOf(ParseReport(), files, outcomes, emojiWithoutGlyphs = 0)

        assertEquals(2, report.failedPictures)
        assertFalse(report.musicFailed)
        assertFalse(report.fontsFailed)
    }

    @Test
    fun `a file without an outcome did not arrive`() {
        val report = degradeReportOf(ParseReport(), listOf(MediaFile(media("never.png"), MediaKind.Image)), emptyMap(), 0)

        assertEquals(1, report.failedPictures)
    }

    @Test
    fun `the track and the fonts are reported apart from pictures`() {
        val files = listOf(MediaFile(media("chime.ogg"), MediaKind.Audio), MediaFile(media("display.ttf"), MediaKind.Font))

        val report = degradeReportOf(ParseReport(), files, emptyMap(), emojiWithoutGlyphs = 2)

        assertTrue(report.musicFailed)
        assertTrue(report.fontsFailed)
        assertEquals(0, report.failedPictures)
        assertEquals(2, report.emojiWithoutGlyphs)
    }

    @Test
    fun `portraits the device could not cut out are reported as the caller counted them`() {
        val report = degradeReportOf(ParseReport(), emptyList(), emptyMap(), emojiWithoutGlyphs = 0, portraitsNotCutOut = 2)

        assertEquals(DegradeReport(portraitsNotCutOut = 2), report)
    }

    @Test
    fun `a whole pack makes no ready line parts`() {
        assertEquals(emptyList<ReadyLinePart>(), readyLineParts(DegradeReport(emojiWithoutGlyphs = 3)))
    }

    // What only the device can find out stays off the Ready line, which check_trivia_server.py mirrors.
    @Test
    fun `portraits left uncut make no ready line part`() {
        assertEquals(emptyList<ReadyLinePart>(), readyLineParts(DegradeReport(portraitsNotCutOut = 2)))
    }

    @Test
    fun `the ready line parts come in the documented order`() {
        val report = DegradeReport(3, 1, 2, musicFailed = true, fontsFailed = true)

        val expected =
            listOf(
                ReadyLinePart.NeedNewerApp(3),
                ReadyLinePart.Unreadable(1),
                ReadyLinePart.PicturesMissing(2),
                ReadyLinePart.MusicMissing,
                ReadyLinePart.FontsMissing,
            )
        assertEquals(expected, readyLineParts(report))
    }

    @Test
    fun `only the parts that apply are named`() {
        val report = DegradeReport(unknownTypeQuestions = 1, failedPictures = 1)

        assertEquals(listOf(ReadyLinePart.NeedNewerApp(1), ReadyLinePart.PicturesMissing(1)), readyLineParts(report))
    }
}
