package com.gitplay.app.ui.lock

/** The one decision the lock makes, kept free of Android so it can be unit tested. */
object AppLockPolicy {
    /**
     * Should the app lock now that it is back in front?
     *
     * @param enabled the app lock switch in Settings
     * @param leftAtMs when the app went to the background (a monotonic clock), or 0 when it never did
     * @param nowMs the same clock, now
     * @param timeoutMs how long it may stay in the background without locking
     */
    fun shouldLock(enabled: Boolean, leftAtMs: Long, nowMs: Long, timeoutMs: Long): Boolean {
        if (!enabled) return false
        if (leftAtMs == 0L) return false
        return nowMs - leftAtMs >= timeoutMs
    }
}
