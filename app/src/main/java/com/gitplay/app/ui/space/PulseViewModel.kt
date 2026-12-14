package com.gitplay.app.ui.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.AttentionRow
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.Space
import com.gitplay.app.data.attentionRows
import com.gitplay.app.data.model.GhOrgDetail
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.scopeIssueQuery
import com.gitplay.app.data.throttleElapsed
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything Pulse shows. A null number is shown as a dash; nothing here is ever an error page. */
data class PulseUi(
    val detail: GhOrgDetail? = null,
    val memberCount: Int? = null,
    val openPulls: Int? = null,
    val openIssues: Int? = null,
    val attention: List<AttentionRow> = emptyList(),
    /** Actions is not reachable here (403/404 everywhere): the section is hidden. */
    val attentionHidden: Boolean = false,
    val attentionKnown: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    /** Every call of the last refresh failed and nothing is known yet. */
    val unreachable: Boolean = false,
)

/**
 * The organization's Home. Search is limited to about 30 requests a minute for the whole token, so the two totals are
 * asked at most once a minute and the failed-run sample (6 repositories) at most every 90 seconds, whatever the auto
 * refresh setting. Old numbers stay on screen when a call fails.
 */
class PulseViewModel(
    private val gitHub: GitHubRepository,
    val org: String,
    private val repos: () -> List<GhRepo>,
) : ViewModel() {
    private val _ui = MutableStateFlow(PulseUi())
    val ui: StateFlow<PulseUi> = _ui.asStateFlow()
    private var job: Job? = null
    private var totalsAt = 0L
    private var attentionAt = 0L
    private var headerDone = false

    /** [manual] is a pull or a Retry: it still respects the two clamps unless nothing is known yet. */
    fun refresh(manual: Boolean = false) {
        if (job?.isActive == true) return
        val now = System.currentTimeMillis()
        val known = _ui.value.let { it.openPulls != null || it.openIssues != null || it.detail != null }
        val doTotals = !known || throttleElapsed(totalsAt, now, TOTALS_EVERY_MS)
        val doAttention = !_ui.value.attentionKnown || throttleElapsed(attentionAt, now, ATTENTION_EVERY_MS)
        val doHeader = !headerDone
        if (!doTotals && !doAttention && !doHeader) { if (manual) _ui.update { it.copy(refreshing = false) }; return }
        _ui.update { it.copy(refreshing = manual && it.detail != null, loading = !known) }
        job = viewModelScope.launch {
            val space = Space.org(org)
            val header = if (doHeader) async { safeCall { gitHub.orgDetail(org) } } else null
            val members = if (doHeader) async { gitHub.orgMemberCount(org) } else null
            val pulls = if (doTotals) async { safeCall { gitHub.searchIssues(scopeIssueQuery("is:pr is:open archived:false", space), 1, 1).second } } else null
            val issues = if (doTotals) async { safeCall { gitHub.searchIssues(scopeIssueQuery("is:issue is:open archived:false", space), 1, 1).second } } else null
            val sample = if (doAttention) {
                repos().filter { !it.archived }.sortedByDescending { it.pushedAt ?: "" }.take(SAMPLE)
            } else emptyList()
            val scan = if (doAttention && sample.isNotEmpty()) async { gitHub.failedRunsFor(sample) } else null

            val detail = header?.await()?.getOrNull()
            val count = members?.await()
            val p = pulls?.await()?.getOrNull()
            val i = issues?.await()?.getOrNull()
            val result = scan?.await()
            if (doTotals) totalsAt = now
            if (doHeader && detail != null) headerDone = true
            if (result != null) attentionAt = now
            _ui.update { cur ->
                val rows = when {
                    result == null -> cur.attention
                    result.unknown -> cur.attention
                    else -> attentionRows(result.runs, System.currentTimeMillis())
                }
                val next = cur.copy(
                    detail = detail ?: cur.detail,
                    memberCount = count ?: cur.memberCount,
                    openPulls = p ?: cur.openPulls,
                    openIssues = i ?: cur.openIssues,
                    attention = rows,
                    attentionHidden = result?.hidden ?: cur.attentionHidden,
                    attentionKnown = cur.attentionKnown || (result != null && !result.unknown) || (doAttention && sample.isEmpty()),
                    loading = false,
                    refreshing = false,
                )
                next.copy(unreachable = next.detail == null && next.openPulls == null && next.openIssues == null)
            }
        }
    }

    private companion object {
        const val TOTALS_EVERY_MS = 60_000L
        const val ATTENTION_EVERY_MS = 90_000L
        const val SAMPLE = 6
    }
}
