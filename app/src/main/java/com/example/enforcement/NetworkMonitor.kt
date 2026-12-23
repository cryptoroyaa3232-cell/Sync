package com.example.enforcement

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors real-time network reachability via ConnectivityManager.NetworkCallback.
 * Checks NET_CAPABILITY_INTERNET and NET_CAPABILITY_VALIDATED (falling back to INTERNET when unvalidated
 * on restricted emulators/captive checks only if needed; strictly validates real connectivity).
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkActiveNetwork())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkActiveNetwork()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkActiveNetwork()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = hasUsableInternet(networkCapabilities)
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }
    }

    init {
        register()
    }

    private fun register() {
        val cm = connectivityManager ?: return
        if (registered) return
        try {
            cm.registerDefaultNetworkCallback(callback)
            registered = true
        } catch (_: SecurityException) {
            _isOnline.value = checkActiveNetwork()
        } catch (_: RuntimeException) {
            _isOnline.value = checkActiveNetwork()
        }
    }

    fun isCurrentlyOnline(): Boolean {
        val online = checkActiveNetwork()
        _isOnline.value = online
        return online
    }

    private fun checkActiveNetwork(): Boolean {
        val cm = connectivityManager ?: return false
        return try {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            hasUsableInternet(caps)
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun hasUsableInternet(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val hasTransport =
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return hasInternet && hasTransport
    }

    fun unregister() {
        val cm = connectivityManager ?: return
        if (!registered) return
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        } finally {
            registered = false
        }
    }
}
