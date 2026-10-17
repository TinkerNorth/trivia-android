// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.system

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.tinkernorth.trivia.core.net.AddressScope
import com.tinkernorth.trivia.core.net.addressScopeOf
import com.tinkernorth.trivia.core.net.hostOf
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
 * True for a server [host] on the local network or on this device: a private, link-local or loopback
 * IP address, `localhost` and the names under it, and `.local` names (multicast DNS). Decided without a
 * DNS lookup, so any other name counts as not local.
 */
fun isLocalNetworkHost(host: String): Boolean {
    val name = host.lowercase().removeSuffix(".")
    return isLoopbackName(name) || name.endsWith(MDNS_SUFFIX) || addressScopeOf(name) in LOCAL_SCOPES
}

/**
 * True when reaching the server [url] points at takes [LOCAL_NETWORK_PERMISSION] where Android enforces
 * it: a local network host other than this device. Loopback is left out because Android does not gate
 * it: on the API 37 emulator an app without the permission reaches 127.0.0.1, which is where a
 * development server appears through `adb reverse`.
 */
fun needsLocalNetworkPermission(url: String): Boolean {
    val host = hostOf(splitUriReference(url).authority.orEmpty()) ?: return false
    val name = host.lowercase().removeSuffix(".")
    val isThisDevice = isLoopbackName(name) || addressScopeOf(name) == AddressScope.Loopback
    return isLocalNetworkHost(name) && !isThisDevice
}

private fun isLoopbackName(name: String): Boolean = name == LOCALHOST || name.endsWith(".$LOCALHOST")

private val LOCAL_SCOPES = setOf(AddressScope.Loopback, AddressScope.LocalNetwork)
private const val LOCALHOST = "localhost"
private const val MDNS_SUFFIX = ".local"
