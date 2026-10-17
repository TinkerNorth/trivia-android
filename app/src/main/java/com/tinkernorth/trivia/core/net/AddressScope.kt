// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

// Numeric IP addresses as a URL's host writes them, read without a DNS lookup, to tell whether a
// server sits on the local network.

private const val IPV4_OCTETS = 4
private const val OCTET_MAX_DIGITS = 3
private const val OCTET_MAX = 255
private const val IPV6_GROUPS = 8
private const val IPV6_BYTES = 16
private const val HEXTET_MAX_DIGITS = 4
private const val HEX_RADIX = 16
private const val BYTE_MASK = 0xFF

// RFC 1918 private blocks, plus the link-local and loopback blocks.
private const val PRIVATE_10_FIRST_OCTET = 10
private const val PRIVATE_172_FIRST_OCTET = 172
private val PRIVATE_172_SECOND_OCTETS = 16..31
private const val PRIVATE_192_168_FIRST_OCTET = 192
private const val PRIVATE_192_168_SECOND_OCTET = 168
private const val LINK_LOCAL_FIRST_OCTET = 169
private const val LINK_LOCAL_SECOND_OCTET = 254
private const val LOOPBACK_FIRST_OCTET = 127

// fc00::/7 unique local, fe80::/10 link-local, ::ffff:0:0/96 an IPv4 address written as IPv6.
private const val UNIQUE_LOCAL_FIRST_BYTE_FC = 0xfc
private const val UNIQUE_LOCAL_FIRST_BYTE_FD = 0xfd
private const val LINK_LOCAL_FIRST_BYTE = 0xfe
private const val LINK_LOCAL_PREFIX_MASK = 0xc0
private const val LINK_LOCAL_PREFIX = 0x80
private const val MAPPED_IPV4_START = 12

/** Where a numeric IP address leads: this device, another device on the local network, or further. */
internal enum class AddressScope {
    Loopback,
    LocalNetwork,
    Elsewhere,
}

/**
 * Where the numeric IP address [host] leads, or null when [host] is not one. Loopback is 127/8, ::1 and
 * ::ffff:127.0.0.0/104. The local network is the private IPv4 blocks (10/8, 172.16/12, 192.168/16),
 * link-local IPv4 (169.254/16), unique-local (fc00::/7) and link-local (fe80::/10) IPv6, and those IPv4
 * blocks written as IPv6 (::ffff:a.b.c.d). [host] may be in brackets and carry a zone, as in
 * "[fe80::1%25en0]".
 */
internal fun addressScopeOf(host: String): AddressScope? {
    val unbracketed = if (host.startsWith("[") && host.endsWith("]")) host.substring(1, host.length - 1) else host
    val address = unbracketed.substringBefore('%')
    parseIpv4(address)?.let { return ipv4Scope(it) }
    parseIpv6(address)?.let { return ipv6Scope(it) }
    return null
}

private fun parseIpv4(host: String): IntArray? {
    val parts = host.split('.')
    if (parts.size != IPV4_OCTETS) return null
    val octets = IntArray(IPV4_OCTETS)
    for (i in 0 until IPV4_OCTETS) {
        val part = parts[i]
        if (part.isEmpty() || part.length > OCTET_MAX_DIGITS || !part.all { it in '0'..'9' }) return null
        val value = part.toInt()
        if (value > OCTET_MAX) return null
        octets[i] = value
    }
    return octets
}

private fun ipv4Scope(octets: IntArray): AddressScope =
    when {
        octets[0] == LOOPBACK_FIRST_OCTET -> AddressScope.Loopback
        octets[0] == PRIVATE_10_FIRST_OCTET -> AddressScope.LocalNetwork
        octets[0] == PRIVATE_172_FIRST_OCTET && octets[1] in PRIVATE_172_SECOND_OCTETS -> AddressScope.LocalNetwork
        octets[0] == PRIVATE_192_168_FIRST_OCTET && octets[1] == PRIVATE_192_168_SECOND_OCTET -> AddressScope.LocalNetwork
        octets[0] == LINK_LOCAL_FIRST_OCTET && octets[1] == LINK_LOCAL_SECOND_OCTET -> AddressScope.LocalNetwork
        else -> AddressScope.Elsewhere
    }

private fun parseIpv6(host: String): IntArray? {
    val groups = ipv6Groups(host) ?: return null
    val bytes = IntArray(IPV6_BYTES)
    for (i in 0 until IPV6_GROUPS) {
        bytes[i * 2] = (groups[i] ushr Byte.SIZE_BITS) and BYTE_MASK
        bytes[i * 2 + 1] = groups[i] and BYTE_MASK
    }
    return bytes
}

// A literal carries at most one "::".
private fun isWellFormedIpv6(
    host: String,
    doubleColon: Int,
): Boolean {
    if (host.isEmpty()) return false
    val hasASecondRun = doubleColon != -1 && host.indexOf("::", doubleColon + 1) != -1
    return !hasASecondRun
}

// "::" stands for the run of zero groups that makes the address eight long, and for at least one of
// them; null means it stood for none, which is not a legal literal.
private fun expandGroups(
    head: List<Int>,
    tail: List<Int>,
    hasDoubleColon: Boolean,
): List<Int>? {
    val groups = ArrayList<Int>(IPV6_GROUPS)
    groups.addAll(head)
    if (hasDoubleColon) {
        val missing = IPV6_GROUPS - head.size - tail.size
        if (missing < 1) return null
        repeat(missing) { groups.add(0) }
    }
    groups.addAll(tail)
    return groups
}

private fun ipv6Groups(host: String): IntArray? {
    val doubleColon = host.indexOf("::")
    if (!isWellFormedIpv6(host, doubleColon)) return null
    val headText = if (doubleColon == -1) host else host.substring(0, doubleColon)
    val tailText = if (doubleColon == -1) "" else host.substring(doubleColon + 2)
    val head = splitHextets(headText) ?: return null
    val tail = splitHextets(tailText) ?: return null
    val groups = expandGroups(head, tail, doubleColon != -1) ?: return null
    return if (groups.size == IPV6_GROUPS) groups.toIntArray() else null
}

private fun splitHextets(fragment: String): List<Int>? {
    if (fragment.isEmpty()) return emptyList()
    val tokens = fragment.split(':')
    val groups = ArrayList<Int>(tokens.size + 1)
    for ((index, token) in tokens.withIndex()) {
        if (token.contains('.')) {
            val isLastToken = index == tokens.size - 1
            if (!isLastToken) return null
            val v4 = parseIpv4(token) ?: return null
            groups.add((v4[0] shl Byte.SIZE_BITS) or v4[1])
            groups.add((v4[2] shl Byte.SIZE_BITS) or v4[3])
        } else {
            if (token.isEmpty() || token.length > HEXTET_MAX_DIGITS || !token.all(::isHexDigit)) return null
            groups.add(token.toInt(HEX_RADIX))
        }
    }
    return groups
}

private fun isHexDigit(char: Char): Boolean = char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'

private fun ipv6Scope(bytes: IntArray): AddressScope {
    val isLoopback = bytes.copyOfRange(0, IPV6_BYTES - 1).all { it == 0 } && bytes[IPV6_BYTES - 1] == 1
    val isUniqueLocal = bytes[0] == UNIQUE_LOCAL_FIRST_BYTE_FC || bytes[0] == UNIQUE_LOCAL_FIRST_BYTE_FD
    val isLinkLocal = bytes[0] == LINK_LOCAL_FIRST_BYTE && (bytes[1] and LINK_LOCAL_PREFIX_MASK) == LINK_LOCAL_PREFIX
    val isMappedIpv4 =
        bytes.copyOfRange(0, MAPPED_IPV4_START - 2).all { it == 0 } &&
            bytes[MAPPED_IPV4_START - 2] == BYTE_MASK &&
            bytes[MAPPED_IPV4_START - 1] == BYTE_MASK
    return when {
        isLoopback -> AddressScope.Loopback
        isUniqueLocal || isLinkLocal -> AddressScope.LocalNetwork
        isMappedIpv4 -> ipv4Scope(bytes.copyOfRange(MAPPED_IPV4_START, IPV6_BYTES))
        else -> AddressScope.Elsewhere
    }
}
