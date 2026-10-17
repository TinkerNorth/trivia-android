// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.AppVersion
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.SkippedItem
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogParsingTest {
    private fun catalogText(
        vararg packs: String,
        fields: String = "",
    ): String = """{"schemaVersion": 1, $fields "packs": [${packs.joinToString(",")}]}"""

    private fun entry(
        id: String,
        extra: String = "",
    ): String = """{"id": "$id", "title": "Pack $id", "url": "packs/$id.json" $extra}"""

    private fun skipsOf(vararg packs: String): List<Pair<String, SkipReason>> =
        acceptedCatalog(catalogText(*packs)).report.skipped.map { it.at to it.reason }

    @Test
    fun `a catalog without a packs list is refused, whatever else it holds`() {
        assertEquals(Parsed.Rejected(RejectReason.PacksNotArray), parseCatalogText("""{"schemaVersion": 1}"""))
        assertEquals(Parsed.Rejected(RejectReason.PacksNotArray), parseCatalogText("""{"schemaVersion": 1, "packs": {"a": {}}}"""))
        assertEquals(Parsed.Rejected(RejectReason.MissingSchemaVersion), parseCatalogText("""{"packs": []}"""))
        assertEquals(
            Parsed.Rejected(RejectReason.UnsupportedSchemaVersion, needsNewerApp = true),
            parseCatalogText("""{"schemaVersion": 2, "packs": []}"""),
        )
        assertEquals(Parsed.Rejected(RejectReason.NotJson), parseCatalogText("<html>Not Found</html>"))
    }

    @Test
    fun `an empty catalog is accepted with no packs`() {
        assertEquals(emptyList<PackEntry>(), acceptedCatalog(catalogText()).model.packs)
    }

    @Test
    fun `an entry is resolved against the catalog's final url`() {
        val entry = acceptedCatalog(catalogText(entry("family-night"))).model.packs.single()
        assertEquals(
            PackEntry(id = "family-night", title = "Pack family-night", url = "https://example.com/v1/packs/family-night.json"),
            entry,
        )
    }

    @Test
    fun `entries are skipped for the documented reasons, in the documented order`() {
        val skips =
            skipsOf(
                entry("ok"),
                """{"id": "no-url", "title": "No url"}""",
                """{"id": "script", "title": "Script", "url": "javascript:alert(1)"}""",
                """{"id": "Bad Id", "title": "Bad id", "url": "x.json"}""",
                """{"id": 2026, "title": "Number id", "url": "x.json"}""",
                """{"title": "No id", "url": "x.json"}""",
                """{"id": "long", "title": "${"T".repeat(61)}", "url": "x.json"}""",
                """{"id": "untitled", "url": "x.json"}""",
                """{"id": "url-number", "title": "T", "url": 7}""",
                "\"not an object\"",
                entry("ok"),
            )
        val expected =
            listOf(
                "/packs/1" to SkipReason.MissingField,
                "/packs/2" to SkipReason.MissingField,
                "/packs/3" to SkipReason.InvalidId,
                "/packs/4" to SkipReason.WrongFieldType,
                "/packs/5" to SkipReason.MissingField,
                "/packs/6" to SkipReason.TooLong,
                "/packs/7" to SkipReason.MissingField,
                "/packs/8" to SkipReason.WrongFieldType,
                "/packs/9" to SkipReason.WrongFieldType,
                "/packs/10" to SkipReason.DuplicateId,
            )
        assertEquals(expected, skips)
    }

    @Test
    fun `a title of exactly 60 characters is kept`() {
        assertEquals(1, acceptedCatalog(catalogText("""{"id": "a", "title": "${"T".repeat(60)}", "url": "x.json"}""")).model.packs.size)
    }

    @Test
    fun `entries past the 200th, and themes and tracks past the 32nd, are too many`() {
        val packs = (1..201).map { entry("p$it") }.toTypedArray()
        val themes = (1..33).joinToString(",") { """{"id": "t$it"}""" }
        val audio = (1..33).joinToString(",") { """{"id": "a$it", "url": "a$it.ogg"}""" }
        val result = acceptedCatalog(catalogText(*packs, fields = """"themes": [$themes], "audio": [$audio],"""))
        assertEquals(listOf(200, 32, 32), listOf(result.model.packs.size, result.model.themes.size, result.model.audio.size))
        val expected =
            listOf(
                SkippedItem("/packs/200", "p201", SkipReason.TooManyItems),
                SkippedItem("/themes/32", "t33", SkipReason.TooManyItems),
                SkippedItem("/audio/32", "a33", SkipReason.TooManyItems),
            )
        assertEquals(expected.toSet(), result.report.skipped.toSet())
    }

    @Test
    fun `an entry newer than the app is listed, disabled`() {
        val packs =
            listOf("0.9.12", "1.0.0", "1.0.1", "1.10.0", "2.0")
                .mapIndexed { index, version -> entry("p$index", """, "minAppVersion": "$version"""") }
        val result = acceptedCatalog(catalogText(*packs.toTypedArray()))
        assertEquals(listOf(false, false, true, true, false), result.model.packs.map { it.disabled })
        assertEquals(AppVersion(1, 10, 0), result.model.packs[3].minAppVersion)
        assertNull(result.model.packs[4].minAppVersion)
        assertEquals(listOf("/packs/4/minAppVersion"), result.report.defaulted)
    }

    @Test
    fun `invalid optional entry fields are dropped and long ones shortened`() {
        val fields =
            """, "description": "${"d".repeat(201)}", "questionCount": -1, "language": "english", "audience": "${"a".repeat(41)}", """ +
                """"cover": "ftp://example.com/c.png", "theme": "Pumpkin", "audio": "spooky-loop", "updated": "16 Oct 2026""""
        val result = acceptedCatalog(catalogText(entry("p", fields)))
        val kept = result.model.packs.single()
        assertEquals(listOf(null, null, null, null, null), listOf(kept.questionCount, kept.language, kept.cover, kept.theme, kept.updated))
        assertEquals("spooky-loop", kept.audio)
        assertEquals(200, kept.description?.codePointLength())
        val defaulted = listOf("questionCount", "language", "cover", "theme", "updated").map { "/packs/0/$it" }
        assertEquals(defaulted.toSet(), result.report.defaulted.toSet())
        assertEquals(setOf("/packs/0/description", "/packs/0/audience"), result.report.truncated.toSet())
    }

    @Test
    fun `an updated date must be a real calendar day`() {
        val dates = listOf("2028-02-29", "2026-02-29", "1900-02-29", "2000-02-29", "2026-04-31", "2026-12-31", "0000-01-01", "2026-13-01")
        val packs = dates.mapIndexed { index, date -> entry("p$index", """, "updated": "$date"""") }
        val updated = acceptedCatalog(catalogText(*packs.toTypedArray())).model.packs.map { it.updated }
        assertEquals(listOf("2028-02-29", null, null, "2000-02-29", null, "2026-12-31", null, null), updated)
    }

    @Test
    fun `language tags are two or three letters and optional parts, 35 characters at most`() {
        val longest = "en" + "-abcdefgh".repeat(3) + "-abcde"
        val tags = listOf("en", "fr-CA", "pt-BR", "zh-Hant-TW", longest, "${longest}g", "e", "english", "en_CA", "en-")
        val packs = tags.mapIndexed { index, tag -> entry("p$index", """, "language": "$tag"""") }
        val languages = acceptedCatalog(catalogText(*packs.toTypedArray())).model.packs.map { it.language }
        assertEquals(35, longest.length)
        assertEquals(listOf("en", "fr-CA", "pt-BR", "zh-Hant-TW", longest, null, null, null, null, null), languages)
    }

    @Test
    fun `defaults name a theme and a track only by valid id`() {
        val result = acceptedCatalog(catalogText(fields = """"defaults": {"theme": "Spooky Theme", "audio": "sneaky-snitch"},"""))
        assertNull(result.model.defaultTheme)
        assertEquals("sneaky-snitch", result.model.defaultAudio)
        assertEquals(listOf("/defaults/theme"), result.report.defaulted)
    }

    @Test
    fun `catalog themes merge over the built-in theme, even one that takes a built-in id`() {
        val themes = """"themes": [{"id": "tinkernorth", "colors": {"accent": "#F28C28"}}, {"id": "plain"}],"""
        val result = acceptedCatalog(catalogText(fields = themes)).model.themes
        assertEquals(TINKERNORTH_SLIDE_THEME.copy(id = "plain", name = null), result["plain"])
        assertEquals(0xFFF28C28.toInt(), result["tinkernorth"]?.colors?.accent)
    }

    @Test
    fun `audio tracks need a usable url and clamp their gain`() {
        val audio =
            """"audio": [{"id": "a", "url": "../audio/a.ogg", "gainDb": -30, "title": "A"}, """ +
                """{"id": "b"}, {"id": "c", "url": "file:///c.ogg"}],"""
        val result = acceptedCatalog(catalogText(fields = audio))
        assertEquals(mapOf("a" to AudioTrack("a", "https://example.com/audio/a.ogg", title = "A", gainDb = -20f)), result.model.audio)
        assertEquals(
            listOf("/audio/1" to SkipReason.MissingField, "/audio/2" to SkipReason.MissingField),
            result.report.skipped.map {
                it.at to
                    it.reason
            },
        )
        assertEquals(listOf("/audio/0/gainDb"), result.report.clamped)
    }

    @Test
    fun `lists of the wrong type are ignored, not the catalog`() {
        val result = acceptedCatalog(catalogText(entry("p"), fields = """"themes": "pumpkin", "audio": {}, "defaults": [],"""))
        assertTrue(result.model.themes.isEmpty() && result.model.audio.isEmpty())
        assertEquals(setOf("/themes", "/audio", "/defaults"), result.report.defaulted.toSet())
        assertFalse(result.model.packs.isEmpty())
    }
}
