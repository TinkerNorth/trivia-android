// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

/**
 * Why a whole catalog or pack was refused (docs/api.md, "Rejected documents"), in the order the
 * checks run. The names are the contract's own: api/fixtures/expected.json records them as written.
 */
enum class RejectReason {
    TooLarge,
    NotJson,
    MissingSchemaVersion,
    UnsupportedSchemaVersion,
    PacksNotArray,
    MissingQuestions,
    NoValidQuestions,
}

/** Why one question, catalog entry, theme or audio track was left out (docs/api.md, "Skipped items"). */
enum class SkipReason {
    UnknownType,
    MissingField,
    WrongFieldType,
    InvalidId,
    DuplicateId,
    AnswerOutOfRange,
    OptionCount,
    DuplicateOptions,
    BlankCount,
    TooLong,
    TooManyItems,
    TooFewItems,
}

/**
 * One item left out of a document: where it sits (a JSON Pointer such as `/questions/3`), its `id`
 * when the item had a text one (even an empty or invalid one), and why.
 */
data class SkippedItem(
    val at: String,
    val id: String?,
    val reason: SkipReason,
)

/**
 * What reading an accepted document skipped or repaired. Paths are JSON Pointers into the document
 * as sent, so list indexes count every item, kept or not: the paths check_trivia_server.py prints.
 * Only kept items report their repaired fields.
 */
data class ParseReport(
    val skipped: List<SkippedItem> = emptyList(),
    val defaulted: List<String> = emptyList(),
    val clamped: List<String> = emptyList(),
    val truncated: List<String> = emptyList(),
)

/** A document read from a server: its model and what was repaired, or why it was refused as a whole. */
sealed interface Parsed<out T> {
    data class Ok<out T>(
        val model: T,
        val report: ParseReport,
    ) : Parsed<T>

    data class Rejected(
        val reason: RejectReason,
        // A schemaVersion above 1 means the server is ahead of this app: the host is asked to update the
        // app rather than to retry or change servers.
        val needsNewerApp: Boolean = false,
    ) : Parsed<Nothing>
}
