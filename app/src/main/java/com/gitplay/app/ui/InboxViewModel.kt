package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.inboxStamp
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.notify.headline
import com.gitplay.app.notify.parseMillis
import com.gitplay.app.notify.resultOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The types of notification the inbox can show. More (releases, comments …) can be added here later. */
enum class InboxKind(val label: String) {
    ALL("All"), WORKFLOWS("Workflows"), REVIEWS("Reviews"), ASSIGNED("Assigned"), MENTIONS("Mentions")
}

sealed interface InboxTarget {
    data class Run(val owner: String, val name: String, val runId: Long) : InboxTarget
    data class Thread(val owner: String, val name: String, val number: Int) : InboxTarget
}

data class InboxItem(
    val key: String,
    /** Every filter this item belongs to (an assigned PR can also be a mention). */
    val kinds: Set<InboxKind>,
    /** The kind shown on the row. */
    val primary: InboxKind,
    val title: String,
    val subtitle: String,
    val atMillis: Long,
    val target: InboxTarget,
    /** Workflow items: the run's conclusion, for the ✓ / ✕ mark. */
    val conclusion: String? = null,
    /** Issue and pull request items: used for the row icon. */
    val issue: GhIssue? = null,
) {
    /** Names this item at this moment: a newer update to the same thread is a new stamp, so it shows as unread again. */
    val stamp: String get() = inboxStamp(key, atMillis)
}

/**
 * One place for everything that wants your attention. GitHub's own notifications endpoint is not available to
 * GitHub App tokens, so the inbox is assembled from what GitPlay can see: workflow runs it told you about, and
 * review requests, assignments and mentions from issue search (the same queries the Work tab uses).
 */
class InboxViewModel(private val container: AppContainer) : ViewModel() {
    private val gitHub = container.gitHub
    private val prefs = container.prefs

    private val _kind = MutableStateFlow(InboxKind.ALL)
    val kind: StateFlow<InboxKind> = _kind.asStateFlow()
    private val _remote = MutableStateFlow<List<InboxItem>>(emptyList())
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _unreadOnly = MutableStateFlow(false)
    /** Show only what you haven't read. */
    val unreadOnly: StateFlow<Boolean> = _unreadOnly.asStateFlow()

    /** Everything, newest first, cleared or not. Workflow items come straight from the device, so they are there instantly. */
    private val everything: StateFlow<List<InboxItem>> = combine(prefs.recentRuns, _remote) { runs, remote ->
        val local = runs.map { r ->
            InboxItem(
                key = "run-${r.runId}",
                kinds = setOf(InboxKind.WORKFLOWS),
                primary = InboxKind.WORKFLOWS,
                title = headline(r.label, r.branch, resultOf(r.conclusion)),
                subtitle = "${r.owner}/${r.repo}" + (r.branch?.let { " · $it" } ?: ""),
                atMillis = r.at,
                target = InboxTarget.Run(r.owner, r.repo, r.runId),
                conclusion = r.conclusion,
            )
        }
        (local + remote).sortedByDescending { it.atMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** What the inbox holds: everything except what you cleared. */
    val all: StateFlow<List<InboxItem>> = combine(everything, prefs.inboxMarks) { items, marks ->
        items.filterNot { marks.isCleared(it.key, it.atMillis) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many notifications are hidden because you cleared them. */
    val clearedCount: StateFlow<Int> = combine(everything, prefs.inboxMarks) { items, marks ->
        items.count { marks.isCleared(it.key, it.atMillis) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val visible: StateFlow<List<InboxItem>> = combine(all, _kind, _unreadOnly, prefs.inboxMarks) { items, kind, unreadOnly, marks ->
        items.filter { (kind == InboxKind.ALL || kind in it.kinds) && (!unreadOnly || marks.isUnread(it.key, it.atMillis)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { refresh() }

    fun setKind(kind: InboxKind) { _kind.value = kind }
    fun setUnreadOnly(on: Boolean) { _unreadOnly.value = on }

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            val queries = listOf(
                InboxKind.REVIEWS to "is:pr is:open review-requested:@me archived:false",
                InboxKind.ASSIGNED to "is:open assignee:@me archived:false",
                InboxKind.MENTIONS to "is:open mentions:@me archived:false",
            )
            // One at a time: search has its own, smaller rate limit.
            val byId = LinkedHashMap<Long, Pair<GhIssue, MutableSet<InboxKind>>>()
            var failure: String? = null
            for ((kind, query) in queries) {
                safeCall { gitHub.searchIssues(query, 1) }.fold(
                    onSuccess = { (list, _) -> list.forEach { byId.getOrPut(it.id) { it to mutableSetOf() }.second += kind } },
                    onFailure = { failure = it.toUserMessage() },
                )
            }
            _remote.value = byId.values.mapNotNull { (issue, kinds) ->
                val repo = issue.repoFullName ?: return@mapNotNull null
                val label = when {
                    InboxKind.REVIEWS in kinds -> "Review requested"
                    InboxKind.ASSIGNED in kinds -> "Assigned to you"
                    else -> "Mentioned you"
                }
                InboxItem(
                    key = "thread-${issue.id}",
                    kinds = kinds,
                    primary = listOf(InboxKind.REVIEWS, InboxKind.ASSIGNED, InboxKind.MENTIONS).first { it in kinds },
                    title = issue.title,
                    subtitle = "$repo #${issue.number} · $label",
                    atMillis = parseMillis(issue.updatedAt) ?: 0L,
                    target = InboxTarget.Thread(repo.substringBefore('/'), repo.substringAfter('/'), issue.number),
                    issue = issue,
                )
            }
            _error.value = failure
            _loading.value = false
        }
    }
}
