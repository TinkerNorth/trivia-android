// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.contract

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.model.AudioTrackDto
import com.tinkernorth.trivia.core.model.CatalogDefaultsDto
import com.tinkernorth.trivia.core.model.CatalogDto
import com.tinkernorth.trivia.core.model.EmojiDto
import com.tinkernorth.trivia.core.model.FinishTheLineDto
import com.tinkernorth.trivia.core.model.MixedUpTitleDto
import com.tinkernorth.trivia.core.model.MultipleChoiceDto
import com.tinkernorth.trivia.core.model.MysteryStarDto
import com.tinkernorth.trivia.core.model.PackDto
import com.tinkernorth.trivia.core.model.PackEntryDto
import com.tinkernorth.trivia.core.model.PortraitDto
import com.tinkernorth.trivia.core.model.RoundColorsDto
import com.tinkernorth.trivia.core.model.ThemeBackgroundsDto
import com.tinkernorth.trivia.core.model.ThemeColorsDto
import com.tinkernorth.trivia.core.model.ThemeDto
import com.tinkernorth.trivia.core.model.ThemeFontsDto
import com.tinkernorth.trivia.core.model.TrueFalseDto
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The DTOs and the schemas name the same fields (test C). The parser only sees a field its DTO
 * declares, so a field the schema documents but no DTO declares would be ignored without a trace,
 * and a DTO field the schema lacks would read something no server is told to send. Each DTO is
 * compared with the properties of its schema object in both directions.
 */
class DtoSchemaDescriptorTest {
    private val apiDir = System.getProperty(API_DIR_PROPERTY)?.let(::File) ?: File(appModuleDir().parentFile, "api")

    private fun schemaObject(location: String): JsonObject {
        val (file, pointer) = location.split('#')
        var node = Json.parseToJsonElement(File(apiDir, "schema/$file").readText()).jsonObject
        for (step in pointer.split('/').filter { it.isNotEmpty() }) {
            node = node.getValue(step).jsonObject
        }
        return node
    }

    private fun schemaProperties(locations: List<String>): Set<String> =
        locations.flatMap { schemaObject(it).getValue("properties").jsonObject.keys }.toSet()

    private fun descriptorNames(serializer: KSerializer<*>): Set<String> =
        serializer.descriptor.let { descriptor -> (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet() }

    @Test
    fun `every DTO declares exactly the properties of its schema object`() {
        val mismatches =
            DTO_SCHEMAS.mapNotNull { (serializer, locations) ->
                val declared = descriptorNames(serializer)
                val documented = schemaProperties(locations)
                val name = serializer.descriptor.serialName.substringAfterLast('.')
                if (declared ==
                    documented
                ) {
                    null
                } else {
                    "$name: only in the DTO ${declared - documented}, only in the schema ${documented - declared}"
                }
            }
        assertEquals(emptyList<String>(), mismatches)
    }

    @Test
    fun `every DTO in core model is compared with a schema`() {
        val modelDir = File(appModuleDir(), "src/main/java/com/tinkernorth/trivia/core/model")
        val declared =
            modelDir
                .listFiles()
                .orEmpty()
                .flatMap { file -> DTO_DECLARATION.findAll(file.readText()).map { it.groupValues[1] }.toList() }
                .toSet()
        val compared = DTO_SCHEMAS.map { (serializer, _) -> serializer.descriptor.serialName.substringAfterLast('.') }.toSet()
        assertTrue("no DTO was found, so the sweep would pass by accident", declared.size >= MIN_DTOS)
        assertEquals(declared, compared)
    }

    // Documented exception: PortraitDto keeps `focus` as raw JSON, because a focus counts only as a
    // whole (both numbers in 0..1), and the parser reads its two keys by name.
    @Test
    fun `a portrait focus has exactly the x and y the parser reads`() {
        assertEquals(setOf("x", "y"), schemaProperties(listOf("portrait.schema.json#/properties/focus")))
    }
}

private const val API_DIR_PROPERTY = "trivia.apiDir"
private const val MIN_DTOS = 17
private val DTO_DECLARATION = Regex("""data class (\w+Dto)\(""")
private const val COMMON_QUESTION = "question.schema.json#/\$defs/common"

private val DTO_SCHEMAS: List<Pair<KSerializer<*>, List<String>>> =
    listOf(
        CatalogDto.serializer() to listOf("catalog.schema.json#"),
        CatalogDefaultsDto.serializer() to listOf("catalog.schema.json#/\$defs/defaults"),
        PackEntryDto.serializer() to listOf("catalog.schema.json#/\$defs/packEntry"),
        AudioTrackDto.serializer() to listOf("audio.schema.json#"),
        PackDto.serializer() to listOf("pack.schema.json#"),
        MultipleChoiceDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/multipleChoice"),
        TrueFalseDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/trueFalse"),
        FinishTheLineDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/finishTheLine"),
        MixedUpTitleDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/mixedUpTitle"),
        EmojiDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/emoji"),
        MysteryStarDto.serializer() to listOf(COMMON_QUESTION, "question.schema.json#/\$defs/mysteryStar"),
        PortraitDto.serializer() to listOf("portrait.schema.json#"),
        ThemeDto.serializer() to listOf("theme.schema.json#"),
        ThemeColorsDto.serializer() to listOf("theme.schema.json#/\$defs/colors"),
        RoundColorsDto.serializer() to listOf("theme.schema.json#/\$defs/rounds"),
        ThemeFontsDto.serializer() to listOf("theme.schema.json#/properties/fonts"),
        ThemeBackgroundsDto.serializer() to listOf("theme.schema.json#/properties/backgrounds"),
    )
