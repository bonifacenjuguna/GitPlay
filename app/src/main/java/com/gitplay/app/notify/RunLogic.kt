package com.gitplay.app.notify

import com.gitplay.app.data.NotifyFilter
import com.gitplay.app.data.model.GhJob
import com.gitplay.app.data.model.GhRun
import java.time.Instant
import kotlin.math.min

/*
 * Pure decisions behind the watcher: no Android classes in here so they stay easy to reason about and test.
 */

enum class RunResult { PASSED, FAILED, TIMED_OUT, STARTUP_FAILURE, CANCELLED, NEEDS_ACTION, OTHER }

val GhRun.isFinished: Boolean get() = status == "completed"

/** The outcome of a finished run, or null while it is still queued / running. */
fun GhRun.result(): RunResult? = if (!isFinished) null else resultOf(conclusion)

fun resultOf(conclusion: String?): RunResult = when (conclusion) {
    "success" -> RunResult.PASSED
    "failure" -> RunResult.FAILED
    "timed_out" -> RunResult.TIMED_OUT
    "startup_failure" -> RunResult.STARTUP_FAILURE
    "cancelled" -> RunResult.CANCELLED
    "action_required" -> RunResult.NEEDS_ACTION
    else -> RunResult.OTHER
}

val RunResult.isFailure: Boolean
    get() = this == RunResult.FAILED || this == RunResult.TIMED_OUT || this == RunResult.STARTUP_FAILURE

/** Applies the user's "what to notify about" choices to a run that was picked up by a repository switch. */
fun NotifyFilter.allows(result: RunResult): Boolean = when (result) {
    RunResult.PASSED -> succeeded
    RunResult.FAILED, RunResult.TIMED_OUT, RunResult.STARTUP_FAILURE -> failed
    RunResult.CANCELLED -> cancelled
    RunResult.NEEDS_ACTION -> true // somebody is waiting on you
    RunResult.OTHER -> false // skipped / neutral / stale: nothing to say
}

fun workflowLabel(run: GhRun): String = "${run.name?.takeIf { it.isNotBlank() } ?: "Workflow"} #${run.runNumber}"

/** "CI #147 passed" · "CI #146 failed on main". */
fun headline(run: GhRun, result: RunResult): String = headline(workflowLabel(run), run.headBranch, result)

fun headline(label: String, branch: String?, result: RunResult): String {
    val on = branch?.takeIf { it.isNotBlank() }?.let { " on $it" }.orEmpty()
    return when (result) {
        RunResult.PASSED -> "$label passed"
        RunResult.FAILED -> "$label failed$on"
        RunResult.TIMED_OUT -> "$label timed out$on"
        RunResult.STARTUP_FAILURE -> "$label failed to start$on"
        RunResult.CANCELLED -> "$label was cancelled"
        RunResult.NEEDS_ACTION -> "$label needs your approval"
        RunResult.OTHER -> "$label finished"
    }
}

/** How long the run took, if GitHub told us both ends. */
fun runDurationMillis(run: GhRun): Long? {
    val start = parseMillis(run.runStartedAt ?: run.createdAt) ?: return null
    val end = parseMillis(run.updatedAt) ?: return null
    return (end - start).takeIf { it >= 0 }
}

fun stepDurationMillis(startedAt: String?, completedAt: String?): Long? {
    val start = parseMillis(startedAt) ?: return null
    val end = parseMillis(completedAt) ?: return null
    return (end - start).takeIf { it >= 0 }
}

fun formatDuration(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return when {
        h > 0 -> "${h}h ${m.toString().padStart(2, '0')}m"
        m > 0 -> "${m}m ${s.toString().padStart(2, '0')}s"
        else -> "${s}s"
    }
}

fun parseMillis(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

/**
 * Was this run created after [since]? A minute of slack covers the phone's clock running a little
 * ahead of GitHub's, so a run started right after the switch was flipped is never missed.
 */
fun GhRun.startedAfter(since: Long): Boolean {
    val created = parseMillis(createdAt) ?: return false
    return created >= since - 60_000
}

// ---------- Failure details ----------

data class FailedJob(val name: String, val step: String?)

private val FAILED_CONCLUSIONS = setOf("failure", "timed_out", "startup_failure")

/** Jobs that failed, each with the first step that broke. */
fun failedJobs(jobs: List<GhJob>): List<FailedJob> = jobs
    .filter { it.conclusion in FAILED_CONCLUSIONS }
    .map { job ->
        val step = job.steps.firstOrNull { it.conclusion in FAILED_CONCLUSIONS }
        FailedJob(job.name, step?.name)
    }

fun FailedJob.line(): String = if (step.isNullOrBlank()) name else "$name › $step"

// ---------- Timing ----------

private const val MAX_BACKOFF_SECONDS = 15 * 60L

/** Normal cadence when all is well; doubles after each failed check, capped at 15 minutes. */
fun nextDelayMillis(baseSeconds: Long, failures: Int): Long {
    val factor = 1L shl failures.coerceIn(0, 6)
    return min(baseSeconds * factor, MAX_BACKOFF_SECONDS) * 1000
}

/** How long to stay away after GitHub says "slow down". Prefers Retry-After, then the quota reset time. */
fun rateLimitDelayMillis(retryAfterSeconds: Long?, resetEpochSeconds: Long?, nowMillis: Long): Long = when {
    retryAfterSeconds != null -> (retryAfterSeconds * 1000).coerceIn(60_000L, 3_600_000L)
    resetEpochSeconds != null -> (resetEpochSeconds * 1000 - nowMillis + 5_000).coerceIn(60_000L, 3_600_000L)
    else -> 15 * 60_000L
}
