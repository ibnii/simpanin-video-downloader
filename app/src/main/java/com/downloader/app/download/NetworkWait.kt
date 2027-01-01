package com.downloader.app.download

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.downloader.app.core.WaitReason
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Follows the same conditions that WorkManager puts on the queue. */
internal fun networkWait(connectivity: ConnectivityManager, wifiOnly: Flow<Boolean>): Flow<WaitReason> =
    combine(activeNetwork(connectivity), wifiOnly) { network, onlyWifi ->
        waitReason(
            isOnline = network != null,
            isMetered = network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true,
            isValidated = network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            wifiOnly = onlyWifi,
        )
    }.distinctUntilChanged()

/** A network is validated once Android reached the internet through it, so not before the login page of a hotspot. */
internal fun waitReason(isOnline: Boolean, isMetered: Boolean, isValidated: Boolean, wifiOnly: Boolean): WaitReason = when {
    wifiOnly && (!isOnline || isMetered) -> WaitReason.WIFI
    !isOnline || !isValidated -> WaitReason.INTERNET
    else -> WaitReason.TURN
}

/** Null without a network. */
private fun activeNetwork(connectivity: ConnectivityManager): Flow<NetworkCapabilities?> = callbackFlow {
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities)
        }

        override fun onLost(network: Network) {
            trySend(null)
        }
    }
    trySend(connectivity.getNetworkCapabilities(connectivity.activeNetwork))
    connectivity.registerDefaultNetworkCallback(callback)
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
}
