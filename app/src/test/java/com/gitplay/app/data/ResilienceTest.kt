package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ResilienceTest {
    private fun headers(vararg pairs: Pair<String, String>): (String) -> String? = { name -> pairs.toMap()[name] }

    @Test fun onlyReadsAreRepeated() {
        assertTrue(Retry.isSafe("GET"))
        assertTrue(Retry.isSafe("HEAD"))
        assertFalse(Retry.isSafe("POST"))
        assertFalse(Retry.isSafe("PUT"))
        assertFalse(Retry.isSafe("DELETE"))
        assertFalse(Retry.isSafe("PATCH"))
    }

    @Test fun onlyBriefOutagesAreRepeated() {
        assertTrue(Retry.isTransientStatus(502))
        assertTrue(Retry.isTransientStatus(503))
        assertTrue(Retry.isTransientStatus(504))
        assertFalse(Retry.isTransientStatus(500))
        assertFalse(Retry.isTransientStatus(404))
        assertFalse(Retry.isTransientStatus(403))
    }

    @Test fun droppedConnectionsAreRepeatedButOfflineAndSlowAreNot() {
        assertTrue(Retry.isTransient(ConnectException("refused")))
        assertTrue(Retry.isTransient(EOFException()))
        assertTrue(Retry.isTransient(SocketException("Connection reset")))
        assertFalse(Retry.isTransient(SocketException("Socket closed")))
        assertFalse(Retry.isTransient(UnknownHostException("api.github.com")))
        assertFalse(Retry.isTransient(SocketTimeoutException("timeout")))
        assertFalse(Retry.isTransient(IOException("disk full")))
    }

    @Test fun rateLimitSaysHowLongToWait() {
        val now = 1_000_000L
        val reset = headers("x-ratelimit-remaining" to "0", "x-ratelimit-reset" to (now + 12 * 60).toString())
        assertEquals("GitHub rate limit reached. Try again in about 12 minutes.", RateLimitWait.describe(403, null, reset, now))
        assertEquals("GitHub rate limit reached. Try again in a few seconds.", RateLimitWait.describe(429, null, headers("retry-after" to "20"), now))
        assertEquals("GitHub rate limit reached. Try again in about a minute.", RateLimitWait.describe(403, "secondary rate limit", headers("retry-after" to "60"), now))
        assertEquals("GitHub rate limit reached. Try again in a few minutes.", RateLimitWait.describe(429, null, headers(), now))
    }

    @Test fun otherDenialsAreNotRateLimits() {
        assertNull(RateLimitWait.describe(403, "Resource not accessible by integration", headers("x-ratelimit-remaining" to "4000"), 0))
        assertNull(RateLimitWait.describe(404, null, headers(), 0))
        assertNull(RateLimitWait.describe(500, null, headers(), 0))
    }

    @Test fun absurdOrPastResetTimesFallBackToAGentleMessage() {
        assertEquals("in a few minutes", RateLimitWait.wait(-5))
        assertEquals("in a few minutes", RateLimitWait.wait(0))
        assertEquals("in a few minutes", RateLimitWait.wait(99_999))
        assertEquals("in about 2 minutes", RateLimitWait.wait(91))
    }

    @Test fun crashReportsNeverHoldTokens() {
        val token = "ghp_" + "a".repeat(36)
        val pat = "github_pat_" + "B".repeat(40)
        val text = CrashReport.scrub("Authorization: Bearer $token\nfailed with $pat\nplain text")
        assertFalse(text.contains(token))
        assertFalse(text.contains(pat))
        assertTrue(text.contains("plain text"))
    }

    @Test fun crashReportsAreBounded() {
        val report = CrashReport.format("main", IllegalStateException("x".repeat(50_000)), "1.2.0-beta.3", 34, "Pixel", 1L)
        assertTrue(report.length <= CrashReport.MAX_CHARS)
        assertTrue(report.startsWith("GitPlay 1.2.0-beta.3, Android 34, Pixel"))
    }
}

class HostsAndLoopTest {
    @Test fun tokenGoesOnlyToGitHubHosts() {
        listOf("api.github.com", "uploads.github.com", "github.com", "raw.githubusercontent.com", "objects.githubusercontent.com")
            .forEach { assertTrue(it, TrustedHosts.isGitHub(it)) }
        listOf("example.com", "evilgithub.com", "github.com.evil.io", "githubusercontent.com.evil.io", "notgithubusercontent.com")
            .forEach { assertFalse(it, TrustedHosts.isGitHub(it)) }
    }

    @Test fun repeatedCrashesTriggerCleanUpInTwoSteps() {
        val now = 1_000_000L
        assertEquals(0, CrashLoop.level(listOf(now - 10, now - 5), 0L, now))
        assertEquals(0, CrashLoop.level(listOf(now - 9_000_000, now - 8_000_000, now - 7_000_000), 0L, now)) // too old
        assertEquals(1, CrashLoop.level(listOf(now - 30, now - 20, now - 10), 0L, now))
        assertEquals(2, CrashLoop.level(listOf(now - 30, now - 20, now - 10), now - 100, now)) // cleaned just now, still crashing
    }
}
