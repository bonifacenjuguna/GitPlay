package com.gitplay.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.Interceptor
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** One calendar day of local usage. Everything here is counted on this device and never leaves it. */
data class DayStats(
    val seconds: Long = 0,
    val sessions: Int = 0,
    /** Requests that cost GitHub quota (a network answer other than 304). */
    val requests: Int = 0,
    /** Requests answered from the disk cache or by a free 304. */
    val saved: Int = 0,
    val errors: Int = 0,
    val writes: Int = 0,
    val bytes: Long = 0,
    val latencyMs: Long = 0,
    val views: Map<String, Int> = emptyMap(),
    val areas: Map<String, Int> = emptyMap(),
    /** Visits and screens opened by hour of the day ("0".."23"). */
    val byHour: Map<String, Int> = emptyMap(),
    /** Repositories opened that day, "owner/name" to opens. */
    val repoViews: Map<String, Int> = emptyMap(),
) {
    val active: Boolean get() = seconds > 0 || sessions > 0
}

data class StatsSnapshot(
    val firstUse: Long,
    val days: Map<LocalDate, DayStats>,
    /** Quota-costing requests per hour, oldest first, 24 entries; the last one is the current hour. */
    val hourly: List<Int>,
    /** Most opened repositories, "owner/name" to opens. */
    val repos: List<Pair<String, Int>>,
)

fun StatsSnapshot.lastDays(n: Int): List<Pair<LocalDate, DayStats>> {
    val today = LocalDate.now()
    return (n - 1 downTo 0).map { back ->
        val d = today.minusDays(back.toLong())
        d to (days[d] ?: DayStats())
    }
}

fun List<DayStats>.total(): DayStats = fold(DayStats()) { a, b ->
    DayStats(
        seconds = a.seconds + b.seconds, sessions = a.sessions + b.sessions, requests = a.requests + b.requests,
        saved = a.saved + b.saved, errors = a.errors + b.errors, writes = a.writes + b.writes,
        bytes = a.bytes + b.bytes, latencyMs = a.latencyMs + b.latencyMs,
        views = mergeCounts(a.views, b.views), areas = mergeCounts(a.areas, b.areas),
        byHour = mergeCounts(a.byHour, b.byHour), repoViews = mergeCounts(a.repoViews, b.repoViews),
    )
}

private fun mergeCounts(a: Map<String, Int>, b: Map<String, Int>): Map<String, Int> {
    if (b.isEmpty()) return a
    val out = a.toMutableMap()
    b.forEach { (k, v) -> out[k] = (out[k] ?: 0) + v }
    return out
}

/**
 * Local usage statistics: time in the app, what was opened and how much GitHub quota it cost.
 * Kept in a small JSON blob in SharedPreferences, pruned to the last 400 days. Nothing is uploaded.
 */
class UsageStats(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("gitplay_stats", Context.MODE_PRIVATE)
    private val lock = Any()
    private val main = Handler(Looper.getMainLooper())
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "stats-io").apply { isDaemon = true } }

    private val days = HashMap<String, DayStats>()
    private val hours = HashMap<String, Int>()
    private val repos = HashMap<String, Int>()
    private var firstUse = 0L
    private var sessionStart = 0L
    private var saveQueued = false

    /** While paused nothing is counted: no time, screens or requests. */
    @Volatile var paused: Boolean = sp.getBoolean(KEY_PAUSED, false)
        private set

    fun pause(on: Boolean) {
        synchronized(lock) {
            if (on == paused) return
            if (on) commitSession(restart = false) else sessionStart = System.currentTimeMillis()
            paused = on
            sp.edit().putBoolean(KEY_PAUSED, on).apply()
        }
        flush()
    }

    /** What [removeRepos] took away, so it can be put back. */
    class RemovedRepos(val allTime: Map<String, Int>, val byDay: Map<String, Map<String, Int>>)

    fun removeRepos(keys: Set<String>): RemovedRepos {
        val removed = synchronized(lock) {
            val all = repos.filterKeys { it in keys }
            repos.keys.removeAll(keys)
            val byDay = HashMap<String, Map<String, Int>>()
            days.keys.toList().forEach { day ->
                val had = days.getValue(day).repoViews.filterKeys { it in keys }
                if (had.isNotEmpty()) {
                    byDay[day] = had
                    edit(day) { it.copy(repoViews = it.repoViews - keys) }
                }
            }
            RemovedRepos(all, byDay)
        }
        flush()
        return removed
    }

    fun restoreRepos(removed: RemovedRepos) {
        synchronized(lock) {
            removed.allTime.forEach { (k, v) -> repos[k] = (repos[k] ?: 0) + v }
            removed.byDay.forEach { (day, had) -> edit(day) { it.copy(repoViews = mergeCounts(it.repoViews, had)) } }
        }
        flush()
    }

    init {
        runCatching { load(JSONObject(sp.getString(KEY, "{}") ?: "{}")) }
        if (firstUse == 0L) firstUse = System.currentTimeMillis()
    }

    // ----- recording -----

    fun sessionStart() = synchronized(lock) {
        if (paused || sessionStart != 0L) return@synchronized
        sessionStart = System.currentTimeMillis()
        edit(today()) { it.copy(sessions = it.sessions + 1, byHour = mergeCounts(it.byHour, thisHour())) }
        queueSave()
    }

    fun sessionEnd() {
        synchronized(lock) { commitSession(restart = false) }
        flush()
    }

    /** A screen was opened. [kind] is one of repo, file, thread, commit, run, user, gist. */
    fun view(kind: String, repo: String? = null) = synchronized(lock) {
        if (paused) return@synchronized
        edit(today()) { it.copy(views = mergeCounts(it.views, mapOf(kind to 1)), byHour = mergeCounts(it.byHour, thisHour())) }
        if (repo != null) {
            val key = repo.lowercase()
            repos[key] = (repos[key] ?: 0) + 1
            edit(today()) { it.copy(repoViews = mergeCounts(it.repoViews, mapOf(key to 1))) }
        }
        queueSave()
    }

    internal fun request(area: String, costsQuota: Boolean, saved: Boolean, failed: Boolean, write: Boolean, bytes: Long, ms: Long) =
        synchronized(lock) {
            if (paused) return@synchronized
            edit(today()) { d ->
                d.copy(
                    requests = d.requests + if (costsQuota) 1 else 0,
                    saved = d.saved + if (saved) 1 else 0,
                    errors = d.errors + if (failed) 1 else 0,
                    writes = d.writes + if (write && !failed) 1 else 0,
                    bytes = d.bytes + bytes,
                    latencyMs = d.latencyMs + if (costsQuota) ms else 0,
                    areas = if (costsQuota) mergeCounts(d.areas, mapOf(area to 1)) else d.areas,
                )
            }
            if (costsQuota) hours.merge(hourKey(LocalDateTime.now()), 1) { a, b -> a + b }
            queueSave()
        }

    fun reset() {
        synchronized(lock) {
            days.clear(); hours.clear(); repos.clear()
            firstUse = System.currentTimeMillis()
            if (sessionStart != 0L) sessionStart = System.currentTimeMillis()
        }
        flush()
    }

    // ----- reading -----

    fun snapshot(): StatsSnapshot = synchronized(lock) {
        val out = HashMap<LocalDate, DayStats>()
        days.forEach { (k, v) -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { out[it] = v } }
        if (sessionStart != 0L) { // time in the current visit that has not been saved yet
            val live = (System.currentTimeMillis() - sessionStart) / 1000
            val t = LocalDate.now()
            out[t] = (out[t] ?: DayStats()).let { it.copy(seconds = it.seconds + live) }
        }
        val now = LocalDateTime.now()
        val hourly = (23 downTo 0).map { hours[hourKey(now.minusHours(it.toLong()))] ?: 0 }
        StatsSnapshot(firstUse, out, hourly, repos.entries.sortedByDescending { it.value }.map { it.key to it.value })
    }

    // ----- persistence -----

    private fun today() = LocalDate.now().toString()
    private fun thisHour() = mapOf(LocalDateTime.now().hour.toString() to 1)
    private fun hourKey(t: LocalDateTime) = t.format(HOUR)

    private fun edit(day: String, change: (DayStats) -> DayStats) {
        days[day] = change(days[day] ?: DayStats())
    }

    private fun commitSession(restart: Boolean) {
        if (sessionStart == 0L) return
        val now = System.currentTimeMillis()
        val secs = (now - sessionStart) / 1000
        if (secs > 0) edit(today()) { it.copy(seconds = it.seconds + secs) }
        sessionStart = if (restart) now else 0L
    }

    private fun queueSave() {
        if (saveQueued) return
        saveQueued = true
        // Building and writing up to 120 days of JSON is not work for the UI thread; it would drop a frame every few seconds.
        main.postDelayed({ io.execute { flush() } }, 5_000)
    }

    fun flush() {
        val json = synchronized(lock) {
            saveQueued = false
            commitSession(restart = sessionStart != 0L)
            prune()
            toJson()
        }
        sp.edit().putString(KEY, json.toString()).apply()
    }

    private fun prune() {
        val oldest = LocalDate.now().minusDays(400).toString()
        days.keys.removeAll { it < oldest }
        val cutoff = LocalDateTime.now().minusHours(48).format(HOUR)
        hours.keys.removeAll { it < cutoff }
        if (repos.size > 60) {
            val keep = repos.entries.sortedByDescending { it.value }.take(40).map { it.key }.toSet()
            repos.keys.retainAll(keep)
        }
    }

    private fun toJson(): JSONObject {
        val d = JSONObject()
        days.forEach { (k, s) ->
            d.put(k, JSONObject().apply {
                put("s", s.seconds); put("n", s.sessions); put("r", s.requests); put("c", s.saved)
                put("e", s.errors); put("w", s.writes); put("b", s.bytes); put("l", s.latencyMs)
                put("v", JSONObject(s.views as Map<*, *>)); put("a", JSONObject(s.areas as Map<*, *>))
                put("h", JSONObject(s.byHour as Map<*, *>)); put("p", JSONObject(s.repoViews as Map<*, *>))
            })
        }
        return JSONObject().put("first", firstUse).put("days", d)
            .put("hours", JSONObject(hours as Map<*, *>)).put("repos", JSONObject(repos as Map<*, *>))
    }

    private fun load(o: JSONObject) {
        firstUse = o.optLong("first", 0L)
        o.optJSONObject("days")?.let { d ->
            d.keys().forEach { k ->
                val s = d.getJSONObject(k)
                days[k] = DayStats(
                    seconds = s.optLong("s"), sessions = s.optInt("n"), requests = s.optInt("r"), saved = s.optInt("c"),
                    errors = s.optInt("e"), writes = s.optInt("w"), bytes = s.optLong("b"), latencyMs = s.optLong("l"),
                    views = s.optJSONObject("v").toCounts(), areas = s.optJSONObject("a").toCounts(),
                    byHour = s.optJSONObject("h").toCounts(), repoViews = s.optJSONObject("p").toCounts(),
                )
            }
        }
        o.optJSONObject("hours").toCounts().forEach { (k, v) -> hours[k] = v }
        o.optJSONObject("repos").toCounts().forEach { (k, v) -> repos[k] = v }
    }

    private fun JSONObject?.toCounts(): Map<String, Int> {
        if (this == null) return emptyMap()
        val out = HashMap<String, Int>()
        keys().forEach { out[it] = optInt(it) }
        return out
    }

    private companion object {
        const val KEY = "stats_v1"
        const val KEY_PAUSED = "paused"
        val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH")
    }
}

/** Counts every GitHub call: what area it belongs to, whether it cost quota, how long it took. */
class StatsInterceptor(private val stats: UsageStats) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        val write = request.method != "GET" && request.method != "HEAD"
        val started = System.nanoTime()
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (path != "/rate_limit") stats.request(areaFor(path), false, false, true, write, 0, 0)
            throw e
        }
        if (path != "/rate_limit") {
            val network = response.networkResponse
            val notModified = network?.code == 304
            val costs = network != null && !notModified
            val failed = !response.isSuccessful && !notModified
            val bytes = if (costs) response.header("Content-Length")?.toLongOrNull() ?: 0L else 0L
            stats.request(
                area = areaFor(path), costsQuota = costs, saved = !costs && !failed, failed = failed,
                write = write, bytes = bytes, ms = (System.nanoTime() - started) / 1_000_000,
            )
        }
        return response
    }

    private fun areaFor(p: String): String = when {
        p.startsWith("/search") -> "Search"
        p.contains("/actions") -> "Actions"
        p.contains("/issues") || p.contains("/pulls") -> "Issues & PRs"
        p.contains("/contents") || p.contains("/git/") || p.contains("/commits") || p.contains("/branches") ||
            p.contains("/readme") || p.contains("/compare") || p.contains("/contributors") || p.contains("/languages") -> "Code"
        p.startsWith("/gists") -> "Gists"
        p.startsWith("/notifications") -> "Notifications"
        p.startsWith("/repos") || p.startsWith("/user/repos") || p.startsWith("/user/starred") -> "Repositories"
        p.startsWith("/user") || p.startsWith("/orgs") -> "People"
        else -> "Other"
    }
}
