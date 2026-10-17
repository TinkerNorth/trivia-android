// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

/**
 * Why a request brought back nothing the app can use, as a kind rather than words: the caller retries,
 * degrades a slide or turns it into a message in the host's language.
 */
sealed interface FetchFailure {
    // Connecting took longer than the connect timeout, or the server went quiet for longer than the
    // read timeout.
    data object Timeout : FetchFailure

    // No secure connection: a certificate the device does not trust, a name it was not issued for, or
    // a failed handshake.
    data object Tls : FetchFailure

    // The connection failed or broke: no network, an unknown host, a refused or reset connection, a
    // body cut short.
    data object Io : FetchFailure

    // A status the request has no use for: anything but 200, and 304 to a request that sent an ETag.
    data class Http(
        val status: Int,
    ) : FetchFailure

    // The body is longer than the caller's limit, by its Content-Length or as it streamed in.
    data object TooLarge : FetchFailure

    // A scheme the app never fetches (anything but https, and http where cleartext is allowed), or a
    // redirect from https to http.
    data object SchemeNotAllowed : FetchFailure

    // More redirects than the contract's 5.
    data object TooManyRedirects : FetchFailure

    // Not a URL the app can request: relative, without a host, with a user name or password, with a
    // port that is not a port, or with characters a URL cannot hold.
    data object InvalidUrl : FetchFailure
}

/**
 * True for a failure that may pass if the request is made again (docs/api.md, "Responses"): a 408, a
 * 429, any 5xx, a timeout or a dropped connection.
 */
val FetchFailure.isTransient: Boolean
    get() =
        when (this) {
            FetchFailure.Timeout, FetchFailure.Io -> true
            is FetchFailure.Http -> status == HTTP_REQUEST_TIMEOUT || status == HTTP_TOO_MANY_REQUESTS || status in SERVER_ERRORS
            FetchFailure.Tls,
            FetchFailure.TooLarge,
            FetchFailure.SchemeNotAllowed,
            FetchFailure.TooManyRedirects,
            FetchFailure.InvalidUrl,
            -> false
        }

private const val HTTP_REQUEST_TIMEOUT = 408
private const val HTTP_TOO_MANY_REQUESTS = 429
private val SERVER_ERRORS = 500..599
