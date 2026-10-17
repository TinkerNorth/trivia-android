// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.AppVersion
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.di.AppModule

// The app's own Json, so the parser is tested with the configuration it runs with.
internal val APP_JSON = AppModule.provideJson()

internal const val PACK_URL = "https://example.com/v1/packs/fixture.json"

// A question every pack test can start from: valid, so a pack holding it is never rejected.
internal const val VALID_QUESTION = """{"id": "ok", "type": "true_false", "statement": "Nemo is a clownfish.", "answer": true}"""

internal fun packText(
    vararg questions: String,
    fields: String = "",
): String = """{"schemaVersion": 1, $fields "questions": [${questions.joinToString(",")}]}"""

internal fun parsePackText(
    text: String,
    allowCleartext: Boolean = false,
): Parsed<Pack> = parsePack(text.toByteArray(), PACK_URL, APP_JSON, allowCleartext)

internal fun Parsed<Pack>.accepted(): Parsed.Ok<Pack> =
    this as? Parsed.Ok ?: throw AssertionError("expected the pack to be accepted, got $this")

/** The pack built from [questions] after the valid one, accepted. */
internal fun acceptedPack(
    vararg questions: String,
    fields: String = "",
): Parsed.Ok<Pack> = parsePackText(packText(VALID_QUESTION, *questions, fields = fields)).accepted()

/** The second question of a pack holding [question] after the valid one. */
internal fun readQuestion(question: String): Question = acceptedPack(question).model.questions[1]

internal const val CATALOG_URL = "https://example.com/v1/catalog.json"

internal val APP_VERSION = AppVersion(1, 0, 0)

internal fun parseCatalogText(text: String): Parsed<Catalog> = parseCatalog(text.toByteArray(), CATALOG_URL, APP_VERSION, APP_JSON, false)

internal fun acceptedCatalog(text: String): Parsed.Ok<Catalog> =
    parseCatalogText(text) as? Parsed.Ok ?: throw AssertionError("expected the catalog to be accepted, got ${parseCatalogText(text)}")
