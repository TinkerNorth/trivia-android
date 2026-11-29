// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.contract

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.content.parseAudioTrackDocument
import com.tinkernorth.trivia.core.content.parseCatalog
import com.tinkernorth.trivia.core.content.parsePack
import com.tinkernorth.trivia.core.content.parseThemeDocument
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.ParseReport
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.RoundKey
import com.tinkernorth.trivia.core.model.SkipReason
import com.tinkernorth.trivia.core.model.SkippedItem
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.model.parseAppVersion
import com.tinkernorth.trivia.core.portrait.preferredMode
import com.tinkernorth.trivia.di.AppModule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The parser's side of the contract (test B). Every fixture and every sample document goes through the
 * production parser, from the final URL api/fixtures/expected.json gives it, and the outcome must be
 * exactly the one recorded there: outcome and reason, counts, disabled entries, skipped items, defaulted,
 * clamped and shortened fields, portrait modes and resolved URLs. scripts/check_trivia_server.py replays
 * the same file with its own copy of the rules, so the app and the checker cannot drift apart.
 */
class ApiFixtureParityTest {
    private val apiDir = System.getProperty(API_DIR_PROPERTY)?.let(::File) ?: File(appModuleDir().parentFile, "api")
    private val expected = Json.parseToJsonElement(File(apiDir, "fixtures/expected.json").readText()).jsonObject
    private val appVersion = checkNotNull(parseAppVersion(expected.text("appVersion")))
    private val allowCleartext = expected.getValue("allowCleartext").jsonPrimitive.boolean
    private val json = AppModule.provideJson()

    private val cases: List<Case> =
        listOf(FIXTURES to File(apiDir, "fixtures"), SAMPLE to File(apiDir, "sample")).flatMap { (section, root) ->
            expected.getValue(section).jsonArray.map { entry ->
                val fields = entry.jsonObject
                val file = File(root, fields.text("file"))
                val baseUrl =
                    (
                        fields["baseUrl"] ?: expected
                            .getValue(
                                "baseUrls",
                            ).jsonObject
                            .getValue(fields.text("kind"))
                    ).jsonPrimitive.content
                Case(
                    "$section/${fields.text("file")}",
                    fields.text("kind"),
                    file,
                    baseUrl,
                    fields.getValue("client").jsonObject,
                    fields.flag("schemaValid"),
                )
            }
        }

    // ── What the parser makes of a document ─────────────────────────────────

    private fun evaluate(case: Case): Evaluation {
        val bytes = case.file.readBytes()
        return when (case.kind) {
            "catalog" -> parsed(parseCatalog(bytes, case.baseUrl, appVersion, json, allowCleartext))
            "pack" -> parsed(parsePack(bytes, case.baseUrl, json, allowCleartext))
            "theme" -> standalone(parseThemeDocument(bytes, case.baseUrl, TINKERNORTH_SLIDE_THEME, json, allowCleartext))
            "audio" -> standalone(parseAudioTrackDocument(bytes, case.baseUrl, json, allowCleartext))
            else -> error("${case.name}: unknown kind ${case.kind}")
        }
    }

    private fun parsed(result: Parsed<*>): Evaluation =
        when (result) {
            is Parsed.Rejected -> Evaluation(outcome = "Rejected", reason = result.reason.name)
            is Parsed.Ok -> Evaluation(outcome = "Ok", model = result.model, report = result.report)
        }

    // Theme and audio fixtures are single objects as a catalog lists them; each must stand as an item.
    private fun standalone(result: Parsed.Ok<*>?): Evaluation =
        if (result == null) Evaluation(outcome = "Rejected", reason = "an unusable id or url") else parsed(result)

    private fun countsOf(model: Any?): Map<String, Int> =
        when (model) {
            is Catalog -> mapOf("packs" to model.packs.size, "themes" to model.themes.size, "audio" to model.audio.size)
            is Pack -> mapOf("questions" to model.questions.size)
            else -> emptyMap()
        }

    private fun portraitsOf(model: Any?): Map<String, String> =
        (model as? Pack)
            ?.questions
            ?.filterIsInstance<Question.MysteryStar>()
            ?.associate { it.id to it.portrait.preferredMode().name }
            .orEmpty()

    private fun disabledOf(model: Any?): List<String> =
        (model as? Catalog)
            ?.packs
            ?.filter { it.disabled }
            ?.map { it.id }
            .orEmpty()

    // ── Compared with expected.json ─────────────────────────────────────────

    private fun differences(case: Case): List<String> {
        val actual = evaluate(case)
        val client = case.client
        val report = actual.report
        val found =
            mapOf(
                "outcome" to (client.text("outcome") to actual.outcome),
                "reason" to (client["reason"]?.jsonPrimitive?.content to actual.reason),
                "disabled" to (client.texts("disabled").sorted() to disabledOf(actual.model).sorted()),
                "skipped" to (client.skips() to report.skips()),
                "defaulted" to (client.texts("defaulted").sorted() to report.defaulted.sorted()),
                "clamped" to (client.texts("clamped").sorted() to report.clamped.sorted()),
                "truncated" to (client.texts("truncated").sorted() to report.truncated.sorted()),
                "portraits" to (client.portraits() to portraitsOf(actual.model)),
            ) +
                COUNT_KEYS.filter { it in client }.associateWith { key ->
                    client.getValue(key).jsonPrimitive.int to
                        countsOf(actual.model)[key]
                } +
                client.urls().mapKeys { (pointer, _) -> "resolvedUrls $pointer" }.mapValues { (key, url) ->
                    url to resolvedUrlAt(case, actual, key.removePrefix("resolvedUrls "))
                }
        return found
            .filter { (_, pair) ->
                pair.first != pair.second
            }.map { (what, pair) ->
                "${case.name} $what: expected ${pair.first}, got ${pair.second}"
            }
    }

    // A pointer names a field of the document as sent; the model holds kept items only, so each item
    // is found by the id the document gives it, never by its position.
    private fun resolvedUrlAt(
        case: Case,
        actual: Evaluation,
        pointer: String,
    ): String? {
        val document = Json.parseToJsonElement(case.file.readText()).jsonObject
        val steps = pointer.split('/').drop(1)
        return when (val model = actual.model) {
            is Catalog -> catalogUrlAt(model, document, actual.report, steps)
            is Pack -> packUrlAt(model, document, steps)
            is SlideTheme -> themeUrlAt(model, document, actual.report, "", steps)
            is AudioTrack -> model.url.takeIf { steps == listOf("url") } ?: unsupported(pointer)
            else -> null
        }
    }

    private fun catalogUrlAt(
        catalog: Catalog,
        document: JsonObject,
        report: ParseReport,
        steps: List<String>,
    ): String? {
        val (list, index) = steps
        val item = document.getValue(list).jsonArray[index.toInt()].jsonObject
        val id = item.text("id")
        val rest = steps.drop(2)
        return when (list) {
            "packs" -> catalog.packs.first { it.id == id }.let { if (rest == listOf("url")) it.url else it.cover }
            "themes" -> themeUrlAt(catalog.themes.getValue(id), item, report, "/themes/$index", rest)
            "audio" -> catalog.audio.getValue(id).url
            else -> unsupported(steps.joinToString("/"))
        }
    }

    private fun packUrlAt(
        pack: Pack,
        document: JsonObject,
        steps: List<String>,
    ): String? {
        val id =
            document
                .getValue("questions")
                .jsonArray[steps[1].toInt()]
                .jsonObject
                .text("id")
        val question = pack.questions.first { it.id == id }
        val rest = steps.drop(2)
        return when (rest.first()) {
            "image" -> question.common.image
            "images" -> (question as Question.Emoji).images[rest[1].toInt()]
            "portrait" -> (question as Question.MysteryStar).portrait.let { portrait -> portraitUrl(portrait, rest[1]) }
            else -> unsupported(steps.joinToString("/"))
        }
    }

    // Decorations drop unusable items, so an item's place in the model counts only the items kept before it.
    private fun themeUrlAt(
        theme: SlideTheme,
        document: JsonObject,
        report: ParseReport,
        prefix: String,
        steps: List<String>,
    ): String? =
        when (steps.first()) {
            "fonts" -> if (steps[1] == "display") theme.fonts.display else theme.fonts.body
            "backgrounds" -> backgroundUrl(theme, steps[1])
            "decorations" -> {
                val index = steps[1].toInt()
                val items = document.getValue("decorations").jsonArray
                val dropped = (0 until index).count { items[it] is JsonNull || "$prefix/decorations/$it" in report.defaulted }
                theme.decorations[index - dropped]
            }
            else -> unsupported(steps.joinToString("/"))
        }

    private fun portraitUrl(
        portrait: PortraitSources,
        field: String,
    ): String? =
        when (field) {
            "silhouette" -> portrait.silhouette
            "cutout" -> portrait.cutout
            "original" -> portrait.original
            else -> unsupported("portrait/$field")
        }

    private fun backgroundUrl(
        theme: SlideTheme,
        key: String,
    ): String? =
        when (key) {
            "default" -> theme.backgrounds.default
            "question" -> theme.backgrounds.question
            "answer" -> theme.backgrounds.answer
            else -> theme.backgrounds.rounds[RoundKey.entries.first { it.wireName == key }]
        }

    private fun unsupported(pointer: String): Nothing = error("expected.json names $pointer, which this test cannot look up yet")

    // ── Tests ───────────────────────────────────────────────────────────────

    @Test
    fun `the fixtures and the sample are all read, so an empty sweep cannot pass by accident`() {
        assertTrue("too few documents were read", cases.size >= MIN_DOCUMENTS)
        assertEquals(setOf("catalog", "pack", "theme", "audio"), cases.map { it.kind }.toSet())
    }

    @Test
    fun `every fixture and sample document gets exactly the outcome expected json records`() {
        assertEquals(emptyList<String>(), cases.flatMap(::differences))
    }

    // Parity: the schemas describe what a server should send, the app accepts more. A schema-valid
    // document is never refused, loses only questions of unknown types and later copies of an id (JSON
    // Schema cannot require unique ids). Dates and scrambles have additional semantic checks.
    @Test
    fun `a document valid against the schemas is never rejected and loses nothing else`() {
        val tolerated = setOf(SkipReason.UnknownType, SkipReason.DuplicateId)
        val broken =
            cases.filter { it.schemaValid }.mapNotNull { case ->
                val actual = evaluate(case)
                val report = actual.report
                val allowedDefaults =
                    when (case.name) {
                        "fixtures/valid/catalog-impossible-date.json" -> setOf("/packs/0/updated")
                        "fixtures/valid/pack-scramble-mismatch.json" -> setOf("/questions/0/scrambled")
                        else -> emptySet()
                    }
                val repairs = (report.defaulted - allowedDefaults) + report.clamped + report.truncated
                val expectedLoss =
                    if (case.name == "fixtures/valid/catalog-unusable-resolved-length.json") {
                        SkippedItem("/packs/0", "long-path", SkipReason.MissingField)
                    } else {
                        null
                    }
                val lost = report.skipped.filterNot { it.reason in tolerated || it == expectedLoss }
                val isWhole = actual.outcome == "Ok" && lost.isEmpty() && repairs.isEmpty()
                if (isWhole) null else "${case.name}: ${actual.outcome} ${actual.reason.orEmpty()} lost $lost repaired $repairs"
            }
        assertTrue("too few schema-valid documents", cases.count { it.schemaValid } >= MIN_SCHEMA_VALID)
        assertEquals(emptyList<String>(), broken)
    }
}

private class Case(
    val name: String,
    val kind: String,
    val file: File,
    val baseUrl: String,
    val client: JsonObject,
    val schemaValid: Boolean,
)

private data class Evaluation(
    val outcome: String,
    val reason: String? = null,
    val model: Any? = null,
    val report: ParseReport = ParseReport(),
)

private const val API_DIR_PROPERTY = "trivia.apiDir"
private const val FIXTURES = "fixtures"
private const val SAMPLE = "sample"
private const val MIN_DOCUMENTS = 58
private const val MIN_SCHEMA_VALID = 18
private val COUNT_KEYS = listOf("packs", "themes", "audio", "questions")

private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

private fun JsonObject.flag(key: String): Boolean = getValue(key).jsonPrimitive.boolean

private fun JsonObject.texts(key: String): List<String> = this[key]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

private fun JsonObject.urls(): Map<String, String> =
    this["resolvedUrls"]
        ?.jsonObject
        ?.mapValues {
            it.value.jsonPrimitive.content
        }.orEmpty()

private fun JsonObject.portraits(): Map<String, String> =
    this["portraits"]
        ?.jsonObject
        ?.mapValues {
            it.value.jsonPrimitive.content
        }.orEmpty()

// Skipped items compare as "at id reason" lines, absent ids as null, in sorted order.
private fun JsonObject.skips(): List<String> =
    (this["skipped"] as? JsonArray)
        .orEmpty()
        .map { skip -> skip.jsonObject.let { "${it.text("at")} ${it["id"]?.jsonPrimitive?.content} ${it.text("reason")}" } }
        .sorted()

private fun ParseReport.skips(): List<String> = skipped.map { "${it.at} ${it.id} ${it.reason.name}" }.sorted()
