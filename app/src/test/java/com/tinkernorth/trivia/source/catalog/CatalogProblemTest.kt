// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.RejectReason
import com.tinkernorth.trivia.core.net.FetchFailure
import org.junit.Assert.assertEquals
import org.junit.Test

// The response table of docs/api.md ("Responses"), row by row, as the host is told it.
class CatalogProblemTest {
    @Test
    fun `every response the contract names maps to its message`() {
        val table =
            mapOf(
                FetchFailure.Http(404) to CatalogProblem.NoTriviaFound,
                FetchFailure.Http(410) to CatalogProblem.NoTriviaFound,
                FetchFailure.Http(401) to CatalogProblem.AccessRefused,
                FetchFailure.Http(403) to CatalogProblem.AccessRefused,
                FetchFailure.Http(408) to CatalogProblem.Unreachable,
                FetchFailure.Http(429) to CatalogProblem.Unreachable,
                FetchFailure.Http(500) to CatalogProblem.Unreachable,
                FetchFailure.Http(503) to CatalogProblem.Unreachable,
                FetchFailure.Timeout to CatalogProblem.Unreachable,
                FetchFailure.Io to CatalogProblem.Unreachable,
                FetchFailure.Tls to CatalogProblem.InsecureConnection,
                FetchFailure.TooLarge to CatalogProblem.NotACatalog,
            )
        table.forEach { (failure, problem) -> assertEquals("$failure", problem, problemOf(failure)) }
    }

    @Test
    fun `any other answer is an unexpected response`() {
        val others =
            listOf(
                FetchFailure.Http(304),
                FetchFailure.Http(400),
                FetchFailure.Http(418),
                FetchFailure.Http(302),
                FetchFailure.TooManyRedirects,
                FetchFailure.SchemeNotAllowed,
                FetchFailure.InvalidUrl,
            )
        others.forEach { failure -> assertEquals("$failure", CatalogProblem.UnexpectedResponse, problemOf(failure)) }
    }

    @Test
    fun `a catalog from a newer contract asks for a newer app, any other unreadable one is not a catalog`() {
        assertEquals(CatalogProblem.NeedsNewerApp, problemOf(Parsed.Rejected(RejectReason.UnsupportedSchemaVersion, needsNewerApp = true)))
        for (reason in RejectReason.entries) {
            assertEquals("$reason", CatalogProblem.NotACatalog, problemOf(Parsed.Rejected(reason)))
        }
    }
}
