// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UriPartsTest {
    private fun resolve(reference: String): String =
        resolveReference(splitUriReference(RFC_BASE), splitUriReference(reference)).toUriString()

    // The resolver drops fragments, so the RFC's expected results are compared without theirs.
    private fun assertResolvesLikeTheRfc(table: Map<String, String>) {
        table.forEach { (reference, expected) -> assertEquals(reference, expected.substringBefore('#'), resolve(reference)) }
    }

    @Test
    fun `the normal examples of RFC 3986 section 5_4_1 resolve as the RFC says`() {
        assertResolvesLikeTheRfc(RFC_NORMAL_EXAMPLES)
    }

    @Test
    fun `the abnormal examples of RFC 3986 section 5_4_2 resolve as the RFC says`() {
        assertResolvesLikeTheRfc(RFC_ABNORMAL_EXAMPLES)
    }

    @Test
    fun `an absent part differs from an empty one`() {
        val parts = splitUriReference("https://h/?")
        assertEquals("", parts.query)
        assertNull(parts.fragment)
        assertEquals("https://h/?", parts.toUriString())
    }

    @Test
    fun `the host sits after any user info and before any port`() {
        assertEquals("example.com", hostOf("example.com:8443"))
        assertEquals("example.com", hostOf("me@example.com"))
        assertEquals("::1", hostOf("[::1]:8443"))
        assertNull(hostOf(""))
        assertNull(hostOf(":8443"))
        assertNull(hostOf("[]"))
        assertNull(hostOf("[::1"))
    }

    @Test
    fun `an authority is well formed with paired brackets and a numeric port`() {
        listOf("example.com", "example.com:", "example.com:0", "example.com:65535", "[::1]", "[::1]:8787", "")
            .forEach { assertTrue(it, isWellFormedAuthority(it)) }
        listOf("example.com:65536", "example.com:http", "example.com:1:2", "[::1", "::1]", "[::1]x", "[[::1]")
            .forEach { assertFalse(it, isWellFormedAuthority(it)) }
    }
}

private const val RFC_BASE = "http://a/b/c/d;p?q"

private val RFC_NORMAL_EXAMPLES =
    mapOf(
        "g:h" to "g:h",
        "g" to "http://a/b/c/g",
        "./g" to "http://a/b/c/g",
        "g/" to "http://a/b/c/g/",
        "/g" to "http://a/g",
        "//g" to "http://g",
        "?y" to "http://a/b/c/d;p?y",
        "g?y" to "http://a/b/c/g?y",
        "#s" to "http://a/b/c/d;p?q#s",
        "g#s" to "http://a/b/c/g#s",
        "g?y#s" to "http://a/b/c/g?y#s",
        ";x" to "http://a/b/c/;x",
        "g;x" to "http://a/b/c/g;x",
        "g;x?y#s" to "http://a/b/c/g;x?y#s",
        "" to "http://a/b/c/d;p?q",
        "." to "http://a/b/c/",
        "./" to "http://a/b/c/",
        ".." to "http://a/b/",
        "../" to "http://a/b/",
        "../g" to "http://a/b/g",
        "../.." to "http://a/",
        "../../" to "http://a/",
        "../../g" to "http://a/g",
    )

private val RFC_ABNORMAL_EXAMPLES =
    mapOf(
        "../../../g" to "http://a/g",
        "../../../../g" to "http://a/g",
        "/./g" to "http://a/g",
        "/../g" to "http://a/g",
        "g." to "http://a/b/c/g.",
        ".g" to "http://a/b/c/.g",
        "g.." to "http://a/b/c/g..",
        "..g" to "http://a/b/c/..g",
        "./../g" to "http://a/b/g",
        "./g/." to "http://a/b/c/g/",
        "g/./h" to "http://a/b/c/g/h",
        "g/../h" to "http://a/b/c/h",
        "g;x=1/./y" to "http://a/b/c/g;x=1/y",
        "g;x=1/../y" to "http://a/b/c/y",
        "g?y/./x" to "http://a/b/c/g?y/./x",
        "g?y/../x" to "http://a/b/c/g?y/../x",
        "g#s/./x" to "http://a/b/c/g#s/./x",
        "g#s/../x" to "http://a/b/c/g#s/../x",
        "http:g" to "http:g",
    )
