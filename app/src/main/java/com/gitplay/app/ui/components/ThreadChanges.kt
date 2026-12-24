package com.gitplay.app.ui.components

import androidx.compose.runtime.mutableStateMapOf
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPullMarker
import java.time.Instant

/**
 * What you just did to issues and pull requests, so every list and page shows it at once instead of waiting for GitHub
 * to report it. Keyed by the thread's web address, and kept only while the app runs.
 */
object ThreadChanges {
    private data class Change(val open: Boolean, val merged: Boolean, val at: Instant)

    private val changes = mutableStateMapOf<String, Change>()

    fun merged(url: String) {
        if (url.isNotBlank()) changes[url] = Change(open = false, merged = true, at = Instant.now())
    }

    fun opened(url: String, open: Boolean) {
        if (url.isNotBlank()) changes[url] = Change(open = open, merged = false, at = Instant.now())
    }

    fun isMerged(url: String): Boolean = changes[url]?.merged == true

    fun apply(issue: GhIssue): GhIssue {
        val change = changes[issue.htmlUrl] ?: return issue
        if (change.merged) {
            val at = change.at.toString()
            return issue.copy(state = "closed", closedAt = issue.closedAt ?: at, pullRequest = GhPullMarker(issue.pullRequest?.mergedAt ?: at))
        }
        // Someone may have closed or reopened it since: an answer clearly newer than your action wins.
        val updated = issue.updatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (updated != null && updated.isAfter(change.at.plusSeconds(60))) return issue
        return issue.copy(state = if (change.open) "open" else "closed")
    }
}
