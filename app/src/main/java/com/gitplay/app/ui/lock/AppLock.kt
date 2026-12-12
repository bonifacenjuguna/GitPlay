package com.gitplay.app.ui.lock

import android.os.SystemClock
import com.gitplay.app.data.UserPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether GitPlay is showing its lock screen.
 *
 * It lives in the app container, so it survives rotation and starts locked after Android kills the process.
 * MainActivity reports when the app leaves and returns; [AppLockPolicy] decides if that gap was long enough to lock.
 */
class AppLock(private val prefs: UserPrefs) {
    private val _locked = MutableStateFlow(prefs.appLockEnabled.value)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var leftAt = 0L

    /** The last screen went away (not a rotation). */
    fun onLeft() {
        leftAt = SystemClock.elapsedRealtime().coerceAtLeast(1L)
    }

    /** The app is back in front. */
    fun onReturned() {
        val enabled = prefs.appLockEnabled.value
        if (!enabled) {
            _locked.value = false
        } else if (AppLockPolicy.shouldLock(enabled, leftAt, SystemClock.elapsedRealtime(), prefs.lockTimeout.value.millis)) {
            _locked.value = true
        }
        leftAt = 0L
    }

    fun unlock() {
        _locked.value = false
    }

    /** Lock right now (used when the switch is turned on from a screen you are already looking at, if ever needed). */
    fun lockNow() {
        if (prefs.appLockEnabled.value) _locked.value = true
    }
}
