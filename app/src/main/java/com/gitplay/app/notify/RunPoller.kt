package com.gitplay.app.notify

import android.content.Context
import com.gitplay.app.AppContainer
import com.gitplay.app.data.FinishedRun
import com.gitplay.app.data.WatchedRun
import com.gitplay.app.data.model.GhRun
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

sealed interface PollOutcome {
    data object Ok : PollOutcome
    /** Network trouble or a GitHub 5xx: try again with a longer wait. */
    data object Failed : PollOutcome
    /** GitHub asked us to slow down. */
    data class RateLimited(val delayMillis: Long) : PollOutcome
}

/**
 * One round of checking. Uses the app's normal API layer, so every request carries the user's token, goes
 * through the shared ETag cache and counts against the same quota the Usage panel shows.
 */
internal class RunPoller(private val context: Context, container: AppContainer) {
    private val prefs = container.prefs
    private val gitHub = container.gitHub
    private var requests = 0

    /** Repositories covered by the scope (lower-case names). Only filled during the 15-minute sweep. */
    private var scopeRepos: Set<String> = emptySet()

    suspend fun poll(sweep: Boolean): PollOutcome {
        pruneStale()
        val targets = LinkedHashMap<String, Pair<String, String>>()
        prefs.watchedRuns.value.forEach { targets.putIfAbsent("${it.owner}/${it.repo}".lowercase(), it.owner to it.repo) }
        prefs.notifyRepos.value.keys.forEach { full ->
            val owner = full.substringBefore('/')
            val repo = full.substringAfter('/', "")
            if (repo.isNotEmpty()) targets.putIfAbsent(full, owner to repo)
        }

        var outcome: PollOutcome = PollOutcome.Ok
        try {
            if (sweep) loadScopeRepos(targets)
            for ((_, target) in targets.entries.take(MAX_REPOS + MAX_SCOPE_REPOS)) {
                try {
                    pollRepo(target.first, target.second)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    outcome = classify(e) ?: outcome
                    if (outcome is PollOutcome.RateLimited) break // everything else would be refused too
                } catch (_: IOException) {
                    outcome = PollOutcome.Failed
                } catch (_: Exception) {
                    // One odd response must not stop the other repositories.
                }
            }
            if (outcome !is PollOutcome.RateLimited) refreshLiveProgress()
        } finally {
            prefs.recordWatchRequests(requests)
        }
        return outcome
    }

    /**
     * The "all my repositories" scope: the most recently updated repositories that are not archived, not forks
     * and not muted. They are only looked at during the sweep, never every minute.
     */
    private suspend fun loadScopeRepos(targets: MutableMap<String, Pair<String, String>>) {
        val scope = prefs.repoScope.value
        if (scope == com.gitplay.app.data.RepoScope.OFF) return
        val login = if (scope == com.gitplay.app.data.RepoScope.MINE) myLogin() else null
        val muted = prefs.mutedRepos.value
        val picked = LinkedHashMap<String, Pair<String, String>>()
        try {
            gitHub.allRepos().also { requests += 1 + it.size / 100 }
                .asSequence()
                .filter { !it.archived && !it.fork }
                .filter { login == null || it.owner.login.equals(login, ignoreCase = true) }
                .filter { it.fullName.lowercase() !in muted }
                .take(MAX_SCOPE_REPOS)
                .forEach { picked[it.fullName.lowercase()] = it.owner.login to it.name }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // no list this time; the explicitly watched repositories are still checked
        }
        scopeRepos = picked.keys
        picked.forEach { (k, v) -> targets.putIfAbsent(k, v) }
    }

    private suspend fun myLogin(): String? = prefs.myLogin ?: runCatching { gitHub.user().login.also { requests++ } }
        .onSuccess { prefs.myLogin = it }
        .getOrNull()

    /** Rate limit → wait it out; other 4xx (lost access, repository gone) → skip; 5xx → treat as a failed check. */
    private fun classify(e: HttpException): PollOutcome? {
        val headers = e.response()?.headers()
        val remaining = headers?.get("x-ratelimit-remaining")?.toLongOrNull()
        val retryAfter = headers?.get("retry-after")?.toLongOrNull()
        val limited = e.code() == 429 || (e.code() == 403 && (remaining == 0L || retryAfter != null))
        return when {
            limited -> PollOutcome.RateLimited(
                rateLimitDelayMillis(retryAfter, headers?.get("x-ratelimit-reset")?.toLongOrNull(), System.currentTimeMillis())
            )
            e.code() >= 500 -> PollOutcome.Failed
            else -> null
        }
    }

    private suspend fun pollRepo(owner: String, repo: String) {
        val list = gitHub.pollRuns(owner, repo).also { requests++ }
        val byId = list.associateBy { it.id }
        val sameRepo = { w: WatchedRun -> w.owner.equals(owner, true) && w.repo.equals(repo, true) }

        for (watched in prefs.watchedRuns.value.filter(sameRepo)) {
            val fresh = byId[watched.runId] ?: fetchSingle(owner, repo, watched) ?: continue
            handle(owner, repo, fresh, watched)
        }

        val key = "$owner/$repo".lowercase()
        val since = prefs.notifyRepos.value[key]
            ?: if (key in scopeRepos && key !in prefs.mutedRepos.value) prefs.scopeSince else return
        val filter = prefs.notifyFilter.value
        for (run in list) {
            if (prefs.watchedRuns.value.any { it.runId == run.id }) continue
            if (prefs.hasNotified("${run.id}#${run.runAttempt}")) continue
            if (!run.startedAfter(since)) continue
            if (filter.onlyMine && !isMine(run)) continue
            handle(owner, repo, run, null)
        }
    }

    /** A watched run that fell off the first page. A 404 means it is gone: stop watching it. */
    private suspend fun fetchSingle(owner: String, repo: String, watched: WatchedRun): GhRun? = try {
        gitHub.run(owner, repo, watched.runId, fresh = true).also { requests++ }
    } catch (e: HttpException) {
        if (e.code() == 404) prefs.unwatch(watched.runId) else throw e
        null
    }

    private suspend fun isMine(run: GhRun): Boolean {
        val login = myLogin() ?: return true // cannot tell: better to notify than to stay silent
        return run.actor?.login.equals(login, ignoreCase = true)
    }

    private suspend fun handle(owner: String, repo: String, run: GhRun, entry: WatchedRun?) {
        RunEvents.publish(RunUpdate(owner, repo, run))
        val result = run.result()
        if (result == null) {
            if (entry == null) {
                prefs.watch(WatchedRun.from(owner, repo, run, auto = true))
            } else {
                prefs.updateWatched(run.id) { it.copy(status = run.status ?: it.status, attempt = run.runAttempt) }
            }
            return
        }
        finish(owner, repo, run, result, entry)
    }

    private suspend fun finish(owner: String, repo: String, run: GhRun, result: RunResult, entry: WatchedRun?) {
        prefs.unwatch(run.id)
        if (!prefs.markNotified("${run.id}#${run.runAttempt}")) return // already told the user: never twice

        val explicit = entry != null && !entry.auto // the bell always notifies; repository switches obey the filters
        if (!explicit && !prefs.notifyFilter.value.allows(result)) return
        if (!prefs.notificationsEnabled.value || !RunNotifier.canPost(context)) return

        val failures = if (result.isFailure) {
            try {
                failedJobs(gitHub.runJobs(owner, repo, run.id, fresh = true).also { requests++ })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList() // the notification still goes out, just without the failing step
            }
        } else emptyList()

        RunNotifier.postFinished(
            context = context,
            owner = owner,
            repo = repo,
            run = run,
            result = result,
            failures = failures,
            canMuteRepo = prefs.notifiesRepo(owner, repo),
            quiet = prefs.quietHours.value,
        )
        prefs.addRecentRun(
            FinishedRun(owner, repo, run.id, workflowLabel(run), run.conclusion.orEmpty(), run.headBranch, System.currentTimeMillis())
        )
    }

    /** The ongoing notification: refresh job counts for runs in progress (a few at most), then show or hide it. */
    private suspend fun refreshLiveProgress() {
        val watched = prefs.watchedRuns.value
        if (watched.isEmpty() || !prefs.liveProgress.value || prefs.liveDismissed) {
            RunNotifier.cancelLive(context)
            return
        }
        for (run in watched.filter { it.status == "in_progress" }.take(MAX_LIVE_LOOKUPS)) {
            try {
                val jobs = gitHub.runJobs(run.owner, run.repo, run.runId, fresh = true).also { requests++ }
                prefs.updateWatched(run.runId) { it.copy(jobsTotal = jobs.size, jobsDone = jobs.count { j -> j.status == "completed" }) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // progress is a nicety; the notification just keeps its last numbers
            }
        }
        RunNotifier.showWatching(context, prefs.watchedRuns.value)
    }

    /** Anything watched for days never finished for a reason we can't see; stop asking about it. */
    private fun pruneStale() {
        val cutoff = System.currentTimeMillis() - STALE_AFTER_MS
        prefs.watchedRuns.value.filter { it.addedAt < cutoff }.forEach { prefs.unwatch(it.runId) }
    }

    private companion object {
        const val MAX_REPOS = 8
        const val MAX_SCOPE_REPOS = 40
        const val MAX_LIVE_LOOKUPS = 3
        const val STALE_AFTER_MS = 3L * 24 * 60 * 60 * 1000
    }
}
