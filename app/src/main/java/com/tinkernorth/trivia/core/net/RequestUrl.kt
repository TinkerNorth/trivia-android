// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import java.net.MalformedURLException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** A URL the HTTP client may request, or why it may not. */
internal sealed interface RequestUrl {
    data class Usable(
        val url: URL,
    ) : RequestUrl

    data class Refused(
        val failure: FetchFailure,
    ) : RequestUrl
}

/**
 * [text] as a URL the client may request, checked the same way at every redirect (docs/api.md,
 * "Usable URLs"): an absolute https URL, or http where [allowCleartext], with a host and no user name or
 * password, in at most 2048 characters of the contract's URL syntax. Another scheme is
 * [FetchFailure.SchemeNotAllowed]; anything else wrong is [FetchFailure.InvalidUrl].
 */
internal fun requestUrlOf(
    text: String,
    allowCleartext: Boolean,
): RequestUrl {
    val parts = splitUriReference(text)
    val scheme = parts.scheme?.lowercase()
    val authority = parts.authority.orEmpty()
    val hasUsableHost = hostOf(authority) != null && '@' !in authority && isWellFormedAuthority(authority)
    val isWellFormed = text.length <= MAX_URL_LENGTH && isContractUrlSyntax(text, allowCleartext)
    return when {
        scheme == null -> RequestUrl.Refused(FetchFailure.InvalidUrl)
        !isAllowedScheme(scheme, allowCleartext) -> RequestUrl.Refused(FetchFailure.SchemeNotAllowed)
        !hasUsableHost || !isWellFormed -> RequestUrl.Refused(FetchFailure.InvalidUrl)
        else -> javaUrlOf(parts.copy(scheme = scheme))?.let(RequestUrl::Usable) ?: RequestUrl.Refused(FetchFailure.InvalidUrl)
    }
}

/** Where a redirect's [location] points: resolved against [current], the URL that answered, as RFC 3986 section 5 describes. */
internal fun redirectTarget(
    current: String,
    location: String,
): String = resolveReference(splitUriReference(current), splitUriReference(location)).toUriString()

/** True for a redirect from https to http, which the app never follows (docs/api.md, "Redirects"). */
internal fun isDowngrade(
    from: String,
    to: String,
): Boolean =
    splitUriReference(from).scheme.equals(SECURE_SCHEME, ignoreCase = true) &&
        splitUriReference(to).scheme.equals(CLEARTEXT_SCHEME, ignoreCase = true)

/** [url] without its query and fragment, for the log: a query can carry something private. */
internal fun loggableUrl(url: String): String = splitUriReference(url).copy(query = null, fragment = null).toUriString()

// java.net.URI takes "[" and "]" only around an IPv6 host, while the contract's URL rule allows them
// anywhere, so the path carries them percent-encoded, which is how RFC 3986 writes them outside a
// host. (The URL(String) constructor takes them as they are, but it is deprecated.) The fragment stays
// behind: it never goes to a server.
private fun javaUrlOf(parts: UriParts): URL? {
    val path = parts.path.replace("[", "%5B").replace("]", "%5D")
    return try {
        URI(parts.copy(path = path, fragment = null).toUriString()).toURL()
    } catch (_: URISyntaxException) {
        null
    } catch (_: MalformedURLException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private const val SECURE_SCHEME = "https"
private const val CLEARTEXT_SCHEME = "http"
