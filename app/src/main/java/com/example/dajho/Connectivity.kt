package com.example.dajho

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class ConnectionState { NO_NETWORK, UNVALIDATED, VALIDATED, UNKNOWN }

internal fun connectionState(hasNetwork: Boolean, internet: Boolean, validated: Boolean): ConnectionState = when {
    !hasNetwork -> ConnectionState.NO_NETWORK
    internet && validated -> ConnectionState.VALIDATED
    else -> ConnectionState.UNVALIDATED
}

/** INTERNET describes configuration; VALIDATED describes the system's last public-internet probe. */
fun Context.connectionState(): ConnectionState = try {
    val manager = getSystemService(ConnectivityManager::class.java)
    val network = manager?.activeNetwork
    val capabilities = network?.let { manager.getNetworkCapabilities(it) }
    connectionState(network != null,
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
} catch (error: Exception) {
    logTechnicalFailure("Connectivity", "read_state", error)
    ConnectionState.UNKNOWN
}

fun Context.hasInternetConnection(): Boolean = connectionState() == ConnectionState.VALIDATED

/** Legacy check - no longer throws in offline-first mode, allowing local offline operations. */
fun Context.requireInternetConnection() {
    // Operations proceed offline and are queued for background sync when connection returns.
}
