package com.gitplay.app.data

import com.gitplay.app.data.model.GhRun

/** A workflow run the user wants to hear about. Kept on the device until it finishes. */
data class WatchedRun(
    val runId: Long,
    val owner: String,
    val repo: String,
    /** The workflow's name, e.g. "CI". */
    val workflow: String,
    /** The run's display title (usually the commit message or pull request title). */
    val title: String,
    val runNumber: Int,
    val attempt: Int,
    val branch: String?,
    /** Last status we saw: queued, in_progress, waiting … */
    val status: String,
    /** True when a repository switch added it (the outcome filters apply), false when the user tapped the bell. */
    val auto: Boolean,
    val addedAt: Long,
    /** Finished / total jobs, or -1 when unknown. Only filled in while the live notification is on. */
    val jobsDone: Int = -1,
    val jobsTotal: Int = -1,
) {
    val key: String get() = "$runId#$attempt"
    val fullName: String get() = "$owner/$repo"
    val label: String get() = "${workflow.ifBlank { "Workflow" }} #$runNumber"

    companion object {
        fun from(owner: String, repo: String, run: GhRun, auto: Boolean, now: Long = System.currentTimeMillis()) = WatchedRun(
            runId = run.id,
            owner = owner,
            repo = repo,
            workflow = run.name.orEmpty(),
            title = run.displayTitle.orEmpty(),
            runNumber = run.runNumber,
            attempt = run.runAttempt,
            branch = run.headBranch,
            status = run.status ?: "queued",
            auto = auto,
            addedAt = now,
        )
    }
}

/** A run GitPlay already told the user about; shown under "Recent" in notification settings. */
data class FinishedRun(
    val owner: String,
    val repo: String,
    val runId: Long,
    val label: String,
    val conclusion: String,
    val branch: String?,
    val at: Long,
)

/** Which outcomes notify for repositories switched on with "Notify me for this repo". The bell always notifies. */
data class NotifyFilter(
    val succeeded: Boolean = true,
    val failed: Boolean = true,
    val cancelled: Boolean = false,
    /** Only runs started by the signed-in user. */
    val onlyMine: Boolean = false,
)

/** Finished runs still arrive during quiet hours, just without sound or vibration. */
data class QuietHours(
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
) {
    fun isQuiet(minuteOfDay: Int): Boolean {
        if (!enabled || startMinute == endMinute) return false
        return if (startMinute < endMinute) minuteOfDay in startMinute until endMinute
        else minuteOfDay >= startMinute || minuteOfDay < endMinute
    }
}

/** How often GitPlay asks GitHub about runs you are watching. Longer is kinder to battery and rate limit. */
enum class CheckFrequency(val label: String, val seconds: Long) {
    FAST("1 min", 60), BALANCED("2 min", 120), RELAXED("5 min", 300)
}

/** Which repositories are watched without switching each one on. Archived repositories and forks are skipped. */
enum class RepoScope(val label: String) { OFF("Off"), MINE("Mine"), ALL("All") }
