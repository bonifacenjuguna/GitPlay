package com.gitplay.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/*
 * Pipeline watch: the repositories you pinned on GitLab, Bitbucket and Azure DevOps, the last result seen for each,
 * and the review requests the home screen widget shows. Everything here lives on this device. The pure decisions
 * (is this run green or red, should a notification go out) have no Android classes in them so they stay testable.
 */

/** How a pipeline run looks on screen: green, red, in progress, stopped on purpose, or something we can't tell. */
enum class PipelineHealth { PASSED, FAILED, RUNNING, STOPPED, UNKNOWN }

/** The three platforms word their results differently ("success", "successful", "succeeded"); this makes them one. */
fun pipelineHealth(status: String): PipelineHealth = when (status.trim().lowercase().replace('_', ' ')) {
    "success", "successful", "succeeded", "passed" -> PipelineHealth.PASSED
    "failed", "error", "failure", "partially succeeded", "timed out" -> PipelineHealth.FAILED
    "running", "pending", "in progress", "created", "queued", "preparing", "scheduled", "not started", "waiting for resource" -> PipelineHealth.RUNNING
    "canceled", "cancelled", "stopped", "skipped", "expired", "manual" -> PipelineHealth.STOPPED
    else -> PipelineHealth.UNKNOWN
}

/** What a check found: the id to remember as already dealt with, and the result to tell the person about (or null). */
data class PipelineStep(val handled: String, val finished: PipelineHealth?)

/**
 * Decides whether a pipeline's newest run deserves a notification.
 *  - A run still going (or unreadable) tells nothing yet.
 *  - The very first look at a pin only sets the starting point, so pinning never announces an old result.
 *  - After that, a finished run is announced once: [handled] is the id of the last finished run we dealt with.
 */
fun pipelineStep(handled: String?, seenBefore: Boolean, runId: String, status: String): PipelineStep {
    val health = pipelineHealth(status)
    val old = handled.orEmpty()
    if (health == PipelineHealth.RUNNING || health == PipelineHealth.UNKNOWN) return PipelineStep(old, null)
    if (!seenBefore) return PipelineStep(runId, null)
    if (runId == old) return PipelineStep(old, null)
    return PipelineStep(runId, health)
}

/** One pinned repository. The branch is the one the repository showed when it was pinned (its default branch). */
data class PinnedPipeline(
    val accountId: String, val repoId: String, val path: String, val name: String, val branch: String,
    /** Only tell me when it fails. */
    val failuresOnly: Boolean = false,
    /** No notifications until this time (milliseconds since 1970); 0 when not muted. */
    val mutedUntil: Long = 0L,
) {
    val key: String get() = "$accountId|$repoId|$branch"
    fun repo() = HostRepo(repoId, name, path, "", branch)
}

/** Whether a finished run should produce a notification for this pin right now. Muting hides the alert, not the result. */
fun pipelineAlert(pin: PinnedPipeline, result: PipelineHealth, now: Long): Boolean =
    now >= pin.mutedUntil && (!pin.failuresOnly || result == PipelineHealth.FAILED)

/**
 * Runs a pinned pipeline again. GitLab retries the same pipeline, Azure DevOps queues the same build again, and
 * Bitbucket starts a new pipeline on the branch, because it has no retry of its own. Throws where the platform refuses.
 */
suspend fun rerunPipeline(host: CodeHost, repo: HostRepo, runId: String, branch: String) {
    when (host) {
        is GitLabHost -> host.pipelineAction(repo, runId, true)
        is BitbucketHost -> host.runPipeline(repo, branch)
        is AzureHost -> host.rerunBuild(repo, runId)
        else -> throw UnsupportedOperationException("This platform cannot run a pipeline again from here.")
    }
}

/** What identifies a review request across checks. */
fun reviewKey(r: PendingReview): String = "${r.mark}|${r.repo}|${r.number}"

/** The review requests in [fresh] that were never [seen] before, in the order given. */
fun newReviews(seen: Set<String>, fresh: List<PendingReview>): List<PendingReview> = fresh.filter { reviewKey(it) !in seen }

/** The newest run of a pin the last time it was checked. [handled] is internal to [pipelineStep]. */
data class PipelineSnapshot(
    val key: String, val runId: String, val label: String, val status: String, val date: String,
    val handled: String, val checkedAt: Long,
) {
    val health: PipelineHealth get() = pipelineHealth(status)
}

/** A review request that is waiting for you, as the Pending reviews widget shows it. [mark] is GH, GL, BB or AZ. */
data class PendingReview(val mark: String, val repo: String, val number: String, val title: String, val url: String)

/** The web page of a run, for the notification's Open button. */
fun pipelineRunUrl(account: ProviderAccount, pin: PinnedPipeline, runId: String, label: String): String = when (account.provider) {
    Provider.GitLab -> "${account.webBase}/${pin.path}/-/pipelines/$runId"
    Provider.Bitbucket -> "https://bitbucket.org/${pin.path}/pipelines/results/$label"
    Provider.Azure -> "${account.webBase}/${pin.repoId.substringBefore('/')}/_build/results?buildId=$runId"
}

const val MAX_PINNED_PIPELINES = 12

class PipelineStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("gitplay_pipelines", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _pins = MutableStateFlow(readPins())
    val pins: StateFlow<List<PinnedPipeline>> = _pins.asStateFlow()

    private val _snapshots = MutableStateFlow(readSnapshots())
    val snapshots: StateFlow<Map<String, PipelineSnapshot>> = _snapshots.asStateFlow()

    private val _reviews = MutableStateFlow(readReviews())
    val reviews: StateFlow<List<PendingReview>> = _reviews.asStateFlow()

    private val _alerts = MutableStateFlow(sp.getBoolean("review_alerts", true))

    /** Notify when a new review request appears on GitLab, Bitbucket or Azure DevOps. On unless switched off. */
    val reviewAlerts: StateFlow<Boolean> = _alerts.asStateFlow()
    fun setReviewAlerts(on: Boolean) { sp.edit().putBoolean("review_alerts", on).apply(); _alerts.value = on }

    /** Review requests already told about (or already seen on screen), oldest first, so none is announced twice. */
    fun seenReviews(): Set<String> = synchronized(lock) {
        runCatching { JSONArray(sp.getString("seen_reviews", "[]")).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrDefault(emptySet())
    }

    fun markSeen(keys: List<String>) = synchronized(lock) {
        val all = (seenReviews().toList() + keys).distinct().takeLast(300)
        sp.edit().putString("seen_reviews", JSONArray(all).toString()).apply()
    }

    /** Changes one pin in place (failures only, mute). */
    fun update(key: String, change: (PinnedPipeline) -> PinnedPipeline) = synchronized(lock) {
        commitPins(_pins.value.map { if (it.key == key) change(it) else it })
    }

    /** Moves a pin to another branch, keeping its settings; its old result is dropped. */
    fun moveBranch(key: String, branch: String) = synchronized(lock) {
        val old = _pins.value.firstOrNull { it.key == key } ?: return@synchronized
        val moved = old.copy(branch = branch)
        if (moved.key == key || isPinned(moved.key)) return@synchronized
        commitPins(_pins.value.map { if (it.key == key) moved else it })
        commitSnapshots(_snapshots.value - key)
    }

    /** When the review list was last refreshed, 0 if never. */
    val reviewsAt: Long get() = sp.getLong("reviews_at", 0L)

    fun isPinned(key: String) = _pins.value.any { it.key == key }

    /** False when 12 are already pinned. Pinning twice does nothing. */
    fun pin(pin: PinnedPipeline): Boolean = synchronized(lock) {
        if (isPinned(pin.key)) return true
        if (_pins.value.size >= MAX_PINNED_PIPELINES) return false
        commitPins(_pins.value + pin)
        true
    }

    fun unpin(key: String) = synchronized(lock) {
        commitPins(_pins.value.filterNot { it.key == key })
        commitSnapshots(_snapshots.value - key)
    }

    fun setSnapshot(s: PipelineSnapshot) = synchronized(lock) {
        if (isPinned(s.key)) commitSnapshots(_snapshots.value + (s.key to s))
    }

    /** Forgets pins of accounts that were signed out. */
    fun prune(accountIds: Set<String>) = synchronized(lock) {
        val keep = _pins.value.filter { it.accountId in accountIds }
        if (keep.size != _pins.value.size) {
            commitPins(keep)
            commitSnapshots(_snapshots.value.filterKeys { k -> keep.any { it.key == k } })
        }
    }

    fun setReviews(list: List<PendingReview>) = synchronized(lock) {
        sp.edit().putString("reviews", JSONArray().apply {
            list.forEach { put(JSONObject().put("m", it.mark).put("r", it.repo).put("n", it.number).put("t", it.title).put("u", it.url)) }
        }.toString()).putLong("reviews_at", System.currentTimeMillis()).apply()
        _reviews.value = list
    }

    fun clear() = synchronized(lock) {
        sp.edit().clear().apply()
        _pins.value = emptyList(); _snapshots.value = emptyMap(); _reviews.value = emptyList()
    }

    private fun commitPins(list: List<PinnedPipeline>) {
        sp.edit().putString("pins", JSONArray().apply {
            list.forEach { put(JSONObject().put("a", it.accountId).put("i", it.repoId).put("p", it.path).put("n", it.name).put("b", it.branch).put("f", it.failuresOnly).put("m", it.mutedUntil)) }
        }.toString()).apply()
        _pins.value = list
    }

    private fun commitSnapshots(map: Map<String, PipelineSnapshot>) {
        sp.edit().putString("snapshots", JSONArray().apply {
            map.values.forEach {
                put(JSONObject().put("k", it.key).put("i", it.runId).put("l", it.label).put("s", it.status)
                    .put("d", it.date).put("h", it.handled).put("c", it.checkedAt))
            }
        }.toString()).apply()
        _snapshots.value = map
    }

    private fun objects(key: String): List<JSONObject> = runCatching {
        val a = JSONArray(sp.getString(key, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun readPins() = objects("pins").mapNotNull {
        runCatching { PinnedPipeline(it.getString("a"), it.getString("i"), it.getString("p"), it.getString("n"), it.getString("b"), it.optBoolean("f"), it.optLong("m")) }.getOrNull()
    }

    private fun readSnapshots() = objects("snapshots").mapNotNull {
        runCatching {
            PipelineSnapshot(it.getString("k"), it.optString("i"), it.optString("l"), it.optString("s"), it.optString("d"), it.optString("h"), it.optLong("c"))
        }.getOrNull()
    }.associateBy { it.key }

    private fun readReviews() = objects("reviews").mapNotNull {
        runCatching { PendingReview(it.getString("m"), it.optString("r"), it.optString("n"), it.optString("t"), it.optString("u")) }.getOrNull()
    }
}
