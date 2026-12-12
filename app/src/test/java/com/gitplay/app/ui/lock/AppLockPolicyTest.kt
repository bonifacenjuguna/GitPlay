package com.gitplay.app.ui.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {
    @Test fun neverLocksWhenTheSwitchIsOff() {
        assertFalse(AppLockPolicy.shouldLock(enabled = false, leftAtMs = 1_000, nowMs = 999_000, timeoutMs = 0))
    }

    @Test fun doesNotLockIfTheAppNeverLeft() {
        // First start of the process: the container already starts locked, the policy must not flip anything.
        assertFalse(AppLockPolicy.shouldLock(enabled = true, leftAtMs = 0, nowMs = 50_000, timeoutMs = 0))
    }

    @Test fun immediatelyLocksOnAnyReturn() {
        assertTrue(AppLockPolicy.shouldLock(enabled = true, leftAtMs = 10_000, nowMs = 10_001, timeoutMs = 0))
    }

    @Test fun staysOpenInsideTheTimeout() {
        assertFalse(AppLockPolicy.shouldLock(enabled = true, leftAtMs = 10_000, nowMs = 39_999, timeoutMs = 30_000))
    }

    @Test fun locksExactlyAtTheTimeout() {
        assertTrue(AppLockPolicy.shouldLock(enabled = true, leftAtMs = 10_000, nowMs = 40_000, timeoutMs = 30_000))
    }
}
