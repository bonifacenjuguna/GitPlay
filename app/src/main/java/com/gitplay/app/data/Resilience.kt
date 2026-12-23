package com.gitplay.app.data

import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Interceptor
import okhttp3.Response
import java.io.EOFException
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.net.ConnectException
import java.net.SocketException

/** Which failures are worth trying again, and how long to wait. Pure, so it can be tested. */
object Retry {
    /** Only requests that cannot change anything on GitHub are ever repeated. */
    fun isSafe(method: String): Boolean = method == "GET" || method == "HEAD"

    /** GitHub or a proxy in front of it briefly unavailable. 500 is left alone: it is rarely fixed by repeating. */
    fun isTransientStatus(code: Int): Boolean = code == 502 || code == 503 || code == 504

    /**
     * A dropped or refused connection usually passes on a second try. A missing network (UnknownHost) and a slow
     * server (timeout) do not: repeating them only makes the person wait longer for the same answer.
     */
    fun isTransient(e: IOException): Boolean =
        e is ConnectException || e is EOFException ||
            (e is SocketException && e.message.orEmpty().let { !it.contains("closed", true) && !it.contains("cancel", true) }) ||
            e.message.orEmpty().contains("unexpected end of stream", true)

    fun backoffMs(attempt: Int): Long = when (attempt) {
        1 -> 400L
        2 -> 1_200L
        else -> 2_500L
    }
}

/** Repeats a read (never a write) up to twice when the connection drops or GitHub answers 502, 503 or 504. */
class RetryInterceptor(
    private val maxRetries: Int = 2,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!Retry.isSafe(request.method)) return chain.proceed(request)
        var attempt = 0
        while (true) {
            try {
                val response = chain.proceed(request)
                if (!Retry.isTransientStatus(response.code) || attempt >= maxRetries || chain.call().isCanceled()) return response
                response.close()
            } catch (e: IOException) {
                if (!Retry.isTransient(e) || attempt >= maxRetries || chain.call().isCanceled()) throw e
            }
            attempt++
            try {
                pause(Retry.backoffMs(attempt))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Canceled")
            }
        }
    }
}

/** Turns GitHub's rate-limit headers into a sentence that says how long to wait. */
object RateLimitWait {
    /**
     * Null when the answer is not a rate limit. Otherwise a message such as
     * "GitHub rate limit reached. Try again in about 12 minutes."
     */
    fun describe(code: Int, detail: String?, header: (String) -> String?, nowSeconds: Long): String? {
        val limited = code == 429 ||
            (code == 403 && (header("x-ratelimit-remaining") == "0" || header("retry-after") != null ||
                detail?.contains("rate limit", ignoreCase = true) == true))
        if (!limited) return null
        val seconds = header("retry-after")?.trim()?.toLongOrNull()
            ?: header("x-ratelimit-reset")?.trim()?.toLongOrNull()?.minus(nowSeconds)
        return "GitHub rate limit reached. Try again ${wait(seconds)}."
    }

    fun wait(seconds: Long?): String = when {
        seconds == null || seconds <= 0 || seconds > 2 * 3600 -> "in a few minutes"
        seconds < 45 -> "in a few seconds"
        seconds < 90 -> "in about a minute"
        else -> "in about ${(seconds + 59) / 60} minutes"
    }
}

/** What is written to disk when the app crashes. Never holds a token. */
object CrashReport {
    private val TOKEN = Regex("(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})")
    private val BEARER = Regex("(?i)(bearer|token)\\s+[A-Za-z0-9._~+/=-]{16,}")

    fun scrub(text: String): String = text.replace(TOKEN, "[token]").replace(BEARER) { "${it.groupValues[1]} [token]" }

    fun format(thread: String, error: Throwable, version: String, android: Int, device: String, at: Long): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return scrub(
            "GitPlay $version, Android $android, $device\nTime: $at\nThread: $thread\n\n$trace",
        ).take(MAX_CHARS)
    }

    const val MAX_CHARS = 8_000
}

/** Hosts that belong to GitHub. The sign-in token is only ever sent to these, and only their answers can sign you out. */
object TrustedHosts {
    fun isGitHub(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        return h == "github.com" || h.endsWith(".github.com") || h == "githubusercontent.com" || h.endsWith(".githubusercontent.com")
    }
}

/** Decides when the app is crashing over and over at start-up and needs to clear its own saved state. Pure. */
object CrashLoop {
    const val WINDOW_MS = 5 * 60 * 1000L
    const val LIMIT = 3

    /** 0 = healthy, 1 = clear caches and widgets, 2 = a first clean-up did not help: also reset settings (not the lock). */
    fun level(crashTimes: List<Long>, recoveredAt: Long, now: Long): Int {
        val recent = crashTimes.count { it in (now - WINDOW_MS)..now }
        if (recent < LIMIT) return 0
        return if (recoveredAt in (now - 2 * WINDOW_MS)..now) 2 else 1
    }
}

/**
 * Remembers that GitHub said "slow down", so nothing more is sent until the wait is over. Asking again while limited
 * only makes GitHub's secondary limits last longer. Search and everything else have separate allowances. Pure.
 */
class RateGate(private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {
    private val until = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Notes the answer to a request. [header] reads one response header. */
    fun record(key: String, code: Int, header: (String) -> String?) {
        if (code != 403 && code != 429) return
        val retryAfter = header("retry-after")?.trim()?.toLongOrNull()
        val reset = if (header("x-ratelimit-remaining") == "0") header("x-ratelimit-reset")?.trim()?.toLongOrNull() else null
        val end = retryAfter?.let { now() + it } ?: reset ?: if (code == 429) now() + 60 else return
        until[key] = minOf(end, now() + 3600)
    }

    /** Seconds still to wait, or null when requests may go. */
    fun waitFor(key: String): Long? {
        val end = until[key] ?: return null
        val left = end - now()
        if (left > 0) return left
        until.remove(key)
        return null
    }

    companion object {
        fun bucket(path: String): String = if (path.startsWith("/search/")) "search" else "core"
    }
}

/** Applies [RateGate] to reads of api.github.com. Writes always go through, so nothing you do is silently dropped. */
class RateGateInterceptor(private val gate: RateGate = RateGate()) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != "api.github.com" || request.url.encodedPath == "/rate_limit") return chain.proceed(request)
        // Each account has its own allowance.
        val key = RateGate.bucket(request.url.encodedPath) + ":" + request.header("Authorization").hashCode()
        if (Retry.isSafe(request.method)) {
            gate.waitFor(key)?.let { wait ->
                return Response.Builder()
                    .request(request)
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(429)
                    .message("Rate limited")
                    .header("retry-after", wait.toString())
                    .body("{\"message\":\"API rate limit exceeded\"}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
        val response = chain.proceed(request)
        gate.record(key, response.code) { response.header(it) }
        return response
    }
}

/** Git's rules for branch and tag names, close enough to say no before GitHub does. Pure. */
object RefName {
    fun problem(name: String): String? {
        val n = name.trim()
        return when {
            n.isEmpty() -> "Enter a name."
            n.any { it.isWhitespace() || it < ' ' || it in "~^:?*[\\" } -> "Names can’t contain spaces or ~ ^ : ? * [ \\"
            n.startsWith("-") || n.startsWith("/") || n.endsWith("/") || n.endsWith(".") -> "Names can’t start with - or /, or end with / or ."
            ".." in n || "//" in n || "@{" in n || n.split('/').any { it.startsWith(".") || it.endsWith(".lock") } -> "That isn’t a valid Git name."
            else -> null
        }
    }
}

/** "feat: …", "fix: …": swaps or adds the type in front of a commit title. Pure. */
object CommitType {
    val ALL = listOf("feat", "fix", "docs", "ui", "refactor", "perf", "test", "build", "chore")
    private val PREFIX = Regex("^(${ALL.joinToString("|")})(\\([^)]*\\))?!?:\\s*")
    fun of(title: String): String? = PREFIX.find(title)?.groupValues?.get(1)
    fun apply(title: String, type: String): String {
        val rest = title.replaceFirst(PREFIX, "")
        return if (of(title) == type) rest else "$type: $rest"
    }
}
