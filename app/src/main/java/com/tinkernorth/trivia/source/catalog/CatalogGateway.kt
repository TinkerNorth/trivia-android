// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.net.FetchFailure
import com.tinkernorth.trivia.core.net.isTransient

/**
 * Why the pack list cannot show a server's catalog as it is now, one case per message the host sees
 * (docs/api.md, "Responses" and "Rejected documents"): a kind rather than words, so the screens can say
 * it in the host's language.
 */
enum class CatalogProblem {
    // 404 or 410: "No trivia found at this address".
    NoTriviaFound,

    // 401 or 403: "The server refused access".
    AccessRefused,

    // A 408, a 429, a 5xx, a timeout or a dropped connection, still there after the automatic retry:
    // the host can try again.
    Unreachable,

    // A TLS failure: "Couldn't make a secure connection".
    InsecureConnection,

    // A schemaVersion above 1: "This server needs a newer version of Trivia".
    NeedsNewerApp,

    // A body that is not a catalog the app can read: over 2 MB, not JSON, or without a packs list.
    NotACatalog,

    // A server on the local network, which Android 17 and later let the app reach only once the host
    // grants the local network permission.
    LocalNetworkPermissionNeeded,

    // Any other answer: another status, or redirects the app will not follow.
    UnexpectedResponse,
}

/** What fetching a catalog came to. */
sealed interface CatalogFetch {
    // The catalog as the server has it now: just read, or the saved copy it confirmed with a 304.
    data class Fresh(
        val catalog: Catalog,
    ) : CatalogFetch

    // The server failed, so the last catalog read from it stands in, with why the server failed.
    data class Stale(
        val catalog: Catalog,
        val problem: CatalogProblem,
    ) : CatalogFetch

    // The server failed and nothing read from it before is saved.
    data class Failed(
        val problem: CatalogProblem,
    ) : CatalogFetch
}

/** The boundary to a server's catalog: fetched, revalidated, or the last good copy when the server fails. */
interface CatalogGateway {
    suspend fun savedCatalog(catalogUrl: String): Catalog? = null

    suspend fun fetchCatalog(catalogUrl: String): CatalogFetch
}

/** What the host is told when the catalog request fails this way (docs/api.md, "Responses"). */
internal fun problemOf(failure: FetchFailure): CatalogProblem =
    when (failure) {
        is FetchFailure.Http -> problemOfStatus(failure.status)
        FetchFailure.Timeout, FetchFailure.Io -> CatalogProblem.Unreachable
        FetchFailure.Tls -> CatalogProblem.InsecureConnection
        FetchFailure.TooLarge -> CatalogProblem.NotACatalog
        FetchFailure.SchemeNotAllowed, FetchFailure.TooManyRedirects, FetchFailure.InvalidUrl -> CatalogProblem.UnexpectedResponse
    }

/** What the host is told when the catalog that arrived cannot be read (docs/api.md, "Rejected documents"). */
internal fun problemOf(rejected: Parsed.Rejected): CatalogProblem =
    if (rejected.needsNewerApp) CatalogProblem.NeedsNewerApp else CatalogProblem.NotACatalog

private fun problemOfStatus(status: Int): CatalogProblem =
    when {
        status == HTTP_NOT_FOUND || status == HTTP_GONE -> CatalogProblem.NoTriviaFound
        status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN -> CatalogProblem.AccessRefused
        FetchFailure.Http(status).isTransient -> CatalogProblem.Unreachable
        else -> CatalogProblem.UnexpectedResponse
    }

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_GONE = 410
