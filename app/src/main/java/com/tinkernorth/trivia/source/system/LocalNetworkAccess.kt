// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.system

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.tinkernorth.trivia.core.net.hostOf
import com.tinkernorth.trivia.core.net.isLocalIpLiteral
import com.tinkernorth.trivia.core.net.splitUriReference

// Android 17 (API 37) gates connections to the local network behind a runtime permission; older
// releases imply it with INTERNET, so these checks pass there.
const val LOCAL_NETWORK_PERMISSION: String = "android.permission.ACCESS_LOCAL_NETWORK"

private const val ENFORCED_SDK = 37

fun isLocalNetworkPermissionEnforced(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= ENFORCED_SDK

fun hasLocalNetworkPermission(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean =
    !isLocalNetworkPermissionEnforced(sdkInt) ||
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

/**
 * True for a server [host] on the local network, which the app may reach only with
 * [LOCAL_NETWORK_PERMISSION] where that is enforced: a private, link-local or loopback IP address,
 * `localhost` and the names under it, and `.local` names (multicast DNS). Decided without a DNS lookup,
 * so any other name counts as not local.
 */
fun isLocalNetworkHost(host: String): Boolean {
    val name = host.lowercase().removeSuffix(".")
    val isLocalName = name == LOCALHOST || name.endsWith(".$LOCALHOST") || name.endsWith(MDNS_SUFFIX)
    return isLocalName || isLocalIpLiteral(name)
}

/** True when the server [url] points at is on the local network (see [isLocalNetworkHost]). */
fun isLocalNetworkUrl(url: String): Boolean {
    val host = hostOf(splitUriReference(url).authority.orEmpty()) ?: return false
    return isLocalNetworkHost(host)
}

private const val LOCALHOST = "localhost"
private const val MDNS_SUFFIX = ".local"
