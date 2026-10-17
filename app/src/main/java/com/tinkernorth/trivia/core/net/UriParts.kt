// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

// RFC 3986 reference resolution, written out because java.net.URI does not follow it closely enough
// for the contract: its resolve() keeps "../" segments that climb above the root and resolves "?q"
// against the base's directory (RFC 2396), and its parser refuses "[" and "]" in paths and queries,
// which the contract's URL rule allows.

/**
 * A URI reference split as RFC 3986 appendix B does. Every part but the path may be absent (null),
 * which differs from empty: "https://h/?" has an empty query.
 */
internal data class UriParts(
    val scheme: String?,
    val authority: String?,
    val path: String,
    val query: String?,
    val fragment: String?,
)

internal fun splitUriReference(text: String): UriParts {
    // Every part of the expression is optional, so it matches any text.
    val groups = URI_REFERENCE.matchEntire(text)?.groups ?: error("the RFC 3986 split matches any text")
    return UriParts(
        scheme = groups[SCHEME]?.value,
        authority = groups[AUTHORITY]?.value,
        path = groups[PATH]?.value.orEmpty(),
        query = groups[QUERY]?.value,
        fragment = groups[FRAGMENT]?.value,
    )
}

/** [reference] resolved against [base] (RFC 3986 section 5.2.2, strict), without a fragment. */
internal fun resolveReference(
    base: UriParts,
    reference: UriParts,
): UriParts =
    when {
        reference.scheme != null -> reference.copy(path = removeDotSegments(reference.path), fragment = null)
        reference.authority != null ->
            reference.copy(scheme = base.scheme, path = removeDotSegments(reference.path), fragment = null)
        reference.path.isEmpty() -> base.copy(query = reference.query ?: base.query, fragment = null)
        reference.path.startsWith('/') ->
            base.copy(path = removeDotSegments(reference.path), query = reference.query, fragment = null)
        else -> base.copy(path = removeDotSegments(mergePaths(base, reference.path)), query = reference.query, fragment = null)
    }

internal fun UriParts.toUriString(): String =
    buildString {
        scheme?.let { append(it).append(':') }
        authority?.let { append("//").append(it) }
        append(path)
        query?.let { append('?').append(it) }
        fragment?.let { append('#').append(it) }
    }

/**
 * The host of [authority]: after any user info and before any port, inside the brackets of an IPv6
 * literal. Null when it is empty or a bracket has no partner.
 */
internal fun hostOf(authority: String): String? {
    val hostAndPort = authority.substringAfterLast('@')
    val isBracketed = hostAndPort.startsWith('[')
    val close = hostAndPort.indexOf(']')
    val host =
        when {
            isBracketed && close > 0 -> hostAndPort.substring(1, close)
            isBracketed || close >= 0 -> ""
            else -> hostAndPort.substringBefore(':')
        }
    return host.ifEmpty { null }
}

/**
 * Whether [authority] reads as a host and port: brackets only around a whole IPv6 host, and a port, if
 * any, that is a number from 0 to 65535 (an empty port counts as none).
 */
internal fun isWellFormedAuthority(authority: String): Boolean {
    val hostAndPort = authority.substringAfterLast('@')
    val isBracketed = hostAndPort.startsWith('[')
    val close = hostAndPort.indexOf(']')
    val bracketsPair = if (isBracketed) close > 0 else close < 0
    val afterHost = if (isBracketed) hostAndPort.substring(close + 1) else hostAndPort
    val port = afterHost.substringAfter(':', missingDelimiterValue = "")
    val isPortNumber = port.all { it in '0'..'9' }
    val portNumber = if (isPortNumber) port.toIntOrNull() else null
    val portIsValid = port.isEmpty() || (portNumber != null && portNumber <= MAX_PORT)
    val nothingBeforePort = !isBracketed || afterHost.isEmpty() || afterHost.startsWith(':')
    return bracketsPair && portIsValid && nothingBeforePort && '[' !in hostAndPort.drop(1)
}

// RFC 3986 section 5.2.3: the base path up to its last "/", or "/" for an authority with no path.
private fun mergePaths(
    base: UriParts,
    referencePath: String,
): String =
    when {
        base.authority != null && base.path.isEmpty() -> "/$referencePath"
        '/' in base.path -> base.path.substring(0, base.path.lastIndexOf('/') + 1) + referencePath
        else -> referencePath
    }

// RFC 3986 section 5.2.4, step by step. Every step consumes input, so the loop ends.
internal fun removeDotSegments(path: String): String {
    val output = StringBuilder()
    var input = path
    while (input.isNotEmpty()) {
        input =
            when {
                input.startsWith("../") -> input.substring(PARENT_PREFIX.length)
                input.startsWith("./") || input.startsWith("/./") -> input.substring(CURRENT_PREFIX.length)
                input == "/." -> "/"
                input.startsWith("/../") -> input.substring(PARENT_PREFIX.length).also { output.dropLastSegment() }
                input == "/.." -> "/".also { output.dropLastSegment() }
                input == "." || input == ".." -> ""
                else -> input.moveFirstSegmentTo(output)
            }
    }
    return output.toString()
}

private fun StringBuilder.dropLastSegment() {
    setLength(lastIndexOf("/").coerceAtLeast(0))
}

// Moves the first segment, with its leading "/" if any, and returns what is left.
private fun String.moveFirstSegmentTo(output: StringBuilder): String {
    val end = indexOf('/', startIndex = 1).takeIf { it >= 0 } ?: length
    output.append(this, 0, end)
    return substring(end)
}

private val URI_REFERENCE = Regex("""(?:([^:/?#]+):)?(?://([^/?#]*))?([^?#]*)(?:\?([^#]*))?(?:#(.*))?""", RegexOption.DOT_MATCHES_ALL)
private const val SCHEME = 1
private const val AUTHORITY = 2
private const val PATH = 3
private const val QUERY = 4
private const val FRAGMENT = 5
private const val PARENT_PREFIX = "../"
private const val CURRENT_PREFIX = "./"
private const val MAX_PORT = 65_535
