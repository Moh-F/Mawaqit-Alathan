// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** A default-network link is not proof of internet access: only a successful mosque fetch proves fresh times.
 * The existing ACCESS_NETWORK_STATE permission is enough; no location or extra network requests. */
internal fun observeNetworkAvailability(context: Context): Flow<Boolean?> = callbackFlow<Boolean?> {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    if (manager == null) {
        trySend(null)
        close()
        return@callbackFlow
    }
    val initial = runCatching {
        val active = manager.activeNetwork
        if (active == null) false
        else manager.getNetworkCapabilities(active)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrNull()
    trySend(initial)
    // All default-network callbacks are delivered on the connectivity thread.
    // Use the provided capabilities instead of synchronously querying inside the callbacks.
    var current: Network? = null
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            current = network
        }
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (current == network) trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
        override fun onLost(network: Network) {
            if (current == network) {
                current = null
                trySend(false)
            }
        }
    }
    try {
        manager.registerDefaultNetworkCallback(callback)
    } catch (_: Exception) {
        trySend(null)
        close()
        return@callbackFlow
    }
    awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
}.distinctUntilChanged()
