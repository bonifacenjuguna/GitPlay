package com.gitplay.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the phone currently has a working network. Screens use it to say "You're offline" instead of a
 * confusing failure, and to try again by themselves the moment the connection returns.
 * Starts as online, so a problem reading the state never blocks anything.
 */
object NetworkMonitor {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private var started = false

    fun start(context: Context) {
        if (started) return
        val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            _online.value = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { _online.value = true }
                override fun onLost(network: Network) { _online.value = false }
                override fun onUnavailable() { _online.value = false }
            })
            started = true
        }
    }
}

/** What kind of failure a message describes, so the screen can pick the right wording, icon and action. */
enum class ErrorKind {
    OFFLINE, SESSION, RATE_LIMIT, GENERIC;

    companion object {
        fun of(message: String): ErrorKind = when {
            message.startsWith(MSG_OFFLINE) || message.startsWith("Network error") || message.startsWith("Couldn’t reach GitHub") -> OFFLINE
            message.startsWith("Your session expired") -> SESSION
            message.startsWith("GitHub rate limit") -> RATE_LIMIT
            else -> GENERIC
        }
    }
}

const val MSG_OFFLINE = "No internet connection"
