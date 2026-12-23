package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.Account
import com.gitplay.app.data.AuthRepository
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhInstallation
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhRateLimit
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.Space
import com.gitplay.app.data.SpaceOrg
import com.gitplay.app.data.SpaceStore
import com.gitplay.app.data.filterRepos
import com.gitplay.app.data.mergeRepos
import com.gitplay.app.data.scopeIssueQuery
import com.gitplay.app.data.scopeRepoSearch
import com.gitplay.app.data.throttleElapsed
import com.gitplay.app.data.AccessDiagnosis
import com.gitplay.app.data.AccessSnapshot
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.gitplay.app.ui.components.approveInBrowser
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------- Repository library filters ----------

enum class RepoFilter(val label: String) {
    ALL("All"), PUBLIC("Public"), PRIVATE("Private"), SOURCES("Sources"), FORKS("Forks"), ARCHIVED("Archived")
}

enum class RepoSort(val label: String) {
    UPDATED("Recently updated"), NAME("Name"), STARS("Stars")
}

data class LibraryFilters(
    val query: String = "",
    val filter: RepoFilter = RepoFilter.ALL,
    val sort: RepoSort = RepoSort.UPDATED,
    val language: String? = null,
)

fun List<GhRepo>.applyLibrary(f: LibraryFilters, pinned: List<String> = emptyList()): List<GhRepo> {
    val q = f.query.trim()
    val filtered = filter { repo ->
        val passesFilter = when (f.filter) {
            RepoFilter.ALL -> true
            RepoFilter.PUBLIC -> !repo.isPrivate
            RepoFilter.PRIVATE -> repo.isPrivate
            RepoFilter.SOURCES -> !repo.fork
            RepoFilter.FORKS -> repo.fork
            RepoFilter.ARCHIVED -> repo.archived
        }
        val passesLanguage = f.language == null || repo.language.equals(f.language, ignoreCase = true)
        passesFilter && passesLanguage && (q.isEmpty() ||
            repo.name.contains(q, ignoreCase = true) ||
            (repo.description?.contains(q, ignoreCase = true) == true) ||
            repo.language.equals(q, ignoreCase = true) ||
            repo.topics.any { it.contains(q, ignoreCase = true) })
    }
    val sorted = when (f.sort) {
        RepoSort.UPDATED -> filtered.sortedByDescending { it.lastActivity ?: "" }
        RepoSort.NAME -> filtered.sortedBy { it.name.lowercase() }
        RepoSort.STARS -> filtered.sortedByDescending { it.stars }
    }
    if (pinned.isEmpty()) return sorted
    // Pinned repositories float to the top (in the order they were pinned); everything else keeps the chosen sort.
    val (top, rest) = sorted.partition { it.fullName.lowercase() in pinned }
    return top.sortedBy { pinned.indexOf(it.fullName.lowercase()) } + rest
}

// ---------- Main (account + repositories + work counters) ----------

data class ReposState(
    val repos: List<GhRepo> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

/** Numbers shown on the Home "Needs your attention" tiles. Null while loading or unavailable. */
data class WorkCounts(val assigned: Int? = null, val pulls: Int? = null, val reviews: Int? = null)

/** What was fetched for one organization beyond what the personal list already holds (Spaces). */
data class OrgReposState(
    val repos: List<GhRepo> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    /** GitHub has more than the first 1,000 repositories. */
    val truncated: Boolean = false,
)

/** The repositories the Repos tab shows for the current Space. Personal is exactly [ReposState]. */
data class ScopedRepos(
    val repos: List<GhRepo>,
    val loading: Boolean,
    val refreshing: Boolean,
    val error: String?,
    val truncated: Boolean = false,
)

/**
 * What the GitHub App can actually reach. A GitHub App token only sees repositories where the app is installed,
 * so a missing installation (or one limited to "selected repositories") is why repositories can be missing.
 */
/** A permission the GitHub App should have on an account but doesn't (or only partly has). */
data class MissingPermission(
    val account: String,
    /** GitHub's key, e.g. "contents". */
    val key: String,
    /** "read" or "write". */
    val needed: String,
    /** What the app has now, or null when it has none. */
    val have: String?,
    /** What stops working without it. */
    val unlocks: String,
) {
    val label: String get() = "${AccessDiagnosis.permissionName(key)} (${AccessDiagnosis.levelName(needed)})"
}

data class AccessStatus(
    val checked: Boolean = false,
    /** The app is not installed anywhere yet. */
    val none: Boolean = false,
    /** Installed on organizations but not on the user's own account. */
    val personalMissing: Boolean = false,
    /** Accounts where only some repositories are shared. */
    val limitedAccounts: List<String> = emptyList(),
    /** Organizations the user belongs to that don't have the app installed. */
    val missingOrgs: List<String> = emptyList(),
    /** Permissions the app hasn't been granted on accounts where it is installed. */
    val missingPermissions: List<MissingPermission> = emptyList(),
    /** OAuth permissions GitPlay asks for that this sign-in doesn't have yet (approved with one tap, no revoking). */
    val missingScopes: List<com.gitplay.app.data.OAuthScopes.Need> = emptyList(),
) {
    val scopeIssue: Boolean get() = missingScopes.isNotEmpty()

    /** Repositories can't be seen (not installed / only some shared). */
    val repoIssue: Boolean get() = none || personalMissing || limitedAccounts.isNotEmpty() || missingOrgs.isNotEmpty()

    /** Features can't work because a permission is missing. */
    val permissionIssue: Boolean get() = missingPermissions.isNotEmpty()

    val needsAttention: Boolean
        get() = (checked && (repoIssue || permissionIssue)) || scopeIssue
}

/** Every repository permission GitPlay's features lean on, with what stops working without it. */
private val WANTED_PERMISSIONS = listOf(
    Triple("metadata", "read", "see repositories"),
    Triple("contents", "write", "edit files, branches and releases"),
    Triple("pull_requests", "write", "create, review and merge pull requests"),
    Triple("issues", "write", "create issues and comment"),
    Triple("actions", "write", "re-run and cancel workflow runs"),
    Triple("workflows", "write", "edit workflow files"),
    Triple("administration", "write", "change repository settings"),
)

/** Organization permissions, checked only on installations that belong to an organization. */
private val WANTED_ORG_PERMISSIONS = listOf(
    Triple("members", "read", "list your organizations and their members"),
    Triple("organization_projects", "read", "open organization project boards"),
)

internal fun accessOf(installs: List<GhInstallation>, orgs: List<GhUser>, me: String?): AccessStatus {
    val installed = installs.mapNotNull { it.account?.login?.lowercase() }.toSet()
    val missing = mutableListOf<MissingPermission>()
    for (inst in installs) {
        val login = inst.account?.login ?: continue
        if (inst.permissions.isEmpty()) continue // GitHub didn't list them: can't tell, so don't guess
        for ((key, level, unlocks) in WANTED_PERMISSIONS) {
            val have = inst.permissions[key]
            if (AccessDiagnosis.rank(have) < AccessDiagnosis.rank(level)) missing += MissingPermission(login, key, level, have, unlocks)
        }
        if (inst.account?.type.equals("Organization", ignoreCase = true)) {
            for ((key, level, unlocks) in WANTED_ORG_PERMISSIONS) {
                val have = inst.permissions[key]
                if (AccessDiagnosis.rank(have) < AccessDiagnosis.rank(level)) missing += MissingPermission(login, key, level, have, unlocks)
            }
        }
    }
    return AccessStatus(
        checked = true,
        none = installs.isEmpty(),
        personalMissing = installs.isNotEmpty() && me != null && me.lowercase() !in installed,
        limitedAccounts = installs.filter { it.repositorySelection == "selected" }.mapNotNull { it.account?.login },
        missingOrgs = orgs.map { it.login }.filter { it.lowercase() !in installed },
        missingPermissions = missing,
    )
}

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val gitHub = container.gitHub
    val prefs: UserPrefs = container.prefs

    private val _user = MutableStateFlow<UiState<GhUser>>(UiState.Loading)
    val user: StateFlow<UiState<GhUser>> = _user.asStateFlow()
    private val _repos = MutableStateFlow(ReposState())
    val repos: StateFlow<ReposState> = _repos.asStateFlow()
    private val _library = MutableStateFlow(LibraryFilters())
    val library: StateFlow<LibraryFilters> = _library.asStateFlow()
    private val _counts = MutableStateFlow(WorkCounts())
    /** Personal counts. Widgets and shortcuts always use these, whatever Space is on screen. */
    val counts: StateFlow<WorkCounts> = _counts.asStateFlow()

    /** Which Space (Personal or an organization) is shown. Changing it never resets anything here. */
    val spaces: SpaceStore = container.spaces
    private val _orgCounts = MutableStateFlow(WorkCounts())
    private val _orgRepos = MutableStateFlow<Map<String, OrgReposState>>(emptyMap())

    /** What the Home tiles and the drawer badges show: yours in Personal, the organization's in an organization Space. */
    val spaceCounts: StateFlow<WorkCounts> = combine(_counts, _orgCounts, spaces.current) { personal, org, space ->
        if (space is Space.Org) org else personal
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WorkCounts())

    /**
     * The repositories of the current Space. In an organization it paints at once from the list already in memory,
     * then completes from `orgs/{org}/repos` (merged by id).
     */
    val spaceRepos: StateFlow<ScopedRepos> = combine(_repos, _orgRepos, spaces.current) { all, byOrg, space ->
        when (space) {
            Space.Personal -> ScopedRepos(all.repos, all.loading, all.refreshing, all.error)
            is Space.Org -> {
                val extra = byOrg[space.login.lowercase()]
                val list = mergeRepos(filterRepos(all.repos, space), extra?.repos.orEmpty())
                ScopedRepos(
                    repos = list,
                    loading = (all.loading || extra?.loading == true) && list.isEmpty(),
                    refreshing = all.refreshing,
                    error = all.error.takeIf { list.isEmpty() && extra?.failed != false },
                    truncated = extra?.truncated == true,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ScopedRepos(emptyList(), true, false, null))
    private val _access = MutableStateFlow(AccessStatus())

    /** What the app can reach, plus the OAuth permissions this sign-in is still missing (checked against what GitHub reports). */
    val access: StateFlow<AccessStatus> = kotlinx.coroutines.flow.combine(_access, container.tokenStore.scopes) { a, granted ->
        a.copy(missingScopes = granted?.let { com.gitplay.app.data.OAuthScopes.missing(it, com.gitplay.app.data.requestedScopes().split(' ')) }.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AccessStatus())

    /**
     * Starts an approval for the permissions that are missing, without signing out or revoking anything: GitHub shows
     * its authorization page again (the server clears the remembered consent first, because GitHub otherwise skips the page). Returns the page to open, or null if it can't start.
     */
    fun beginApproval(context: android.content.Context, open: (String) -> Unit) {
        viewModelScope.launch { container.auth.approveInBrowser(context, open) }
    }
    private val _installPrompt = MutableStateFlow(false)
    /** True once after sign-in when the app isn't installed anywhere: the UI opens GitHub's repository-access page. */
    val installPrompt: StateFlow<Boolean> = _installPrompt.asStateFlow()
    fun consumeInstallPrompt() { _installPrompt.value = false }

    /** Hands the latest counts to the Work summary widget, so it matches what Home shows. */
    private fun publishCounts() {
        val c = _counts.value
        com.gitplay.app.widget.WorkSummaryWidget.publish(container.appContext, container.tokenStore.activeLogin.value, c.assigned, c.pulls, c.reviews)
    }
    private var awaitingInstall = false
    private var job: Job? = null
    private var quietJob: Job? = null
    private var reposCheckedAt = 0L
    private val _lastUpdated = MutableStateFlow(0L)
    /** When Home last heard back from GitHub (wall-clock millis), so the screen can show that it is live. */
    val lastUpdated: StateFlow<Long> = _lastUpdated.asStateFlow()

    /** Every account remembered on this device, and the one in use. */
    val accounts: StateFlow<List<Account>> = container.tokenStore.accounts
    val activeLogin: StateFlow<String?> = container.tokenStore.activeLogin

    private var orgReposJob: Job? = null
    private var orgReposAt = 0L
    private var orgCountsJob: Job? = null
    private var orgCountsAt = 0L

    // Must stay above init: init runs reset() at once when signed out, and reset() clears this.
    private val badgeCache = HashMap<String, Pair<Long, Int?>>()

    init {
        // Another account loads that account's saved Space and drops the previous account's organization list.
        viewModelScope.launch { container.tokenStore.activeLogin.collect { spaces.onAccountChanged(it) } }
        // A Space change keeps the token, the cache and every list. It only starts what the new Space needs.
        viewModelScope.launch {
            spaces.current.collectLatest { space ->
                _orgCounts.value = WorkCounts()
                orgCountsAt = 0L
                orgCountsJob?.cancel()
                if (space is Space.Org) {
                    loadOrgRepos(space.login)
                    refreshOrgCounts(space, force = true)
                } else {
                    orgReposJob?.cancel()
                    refreshQuietly() // brings the personal numbers up to date; they were kept meanwhile
                }
            }
        }
        viewModelScope.launch {
            var last: String? = null
            container.tokenStore.tokenFlow.collect { token ->
                if (token == null) reset()
                else {
                    // Another account's token: nothing of the previous account may stay on screen or in the cache.
                    if (last != null && last != token) reset()
                    load(refresh = false)
                }
                last = token
            }
        }
    }

    private fun reset() {
        job?.cancel()
        quietJob?.cancel()
        _lastUpdated.value = 0L
        _user.value = UiState.Loading
        _repos.value = ReposState()
        _library.value = LibraryFilters()
        _counts.value = WorkCounts()
        _orgCounts.value = WorkCounts()
        _orgRepos.value = emptyMap()
        badgeCache.clear()
        orgReposJob?.cancel()
        orgCountsJob?.cancel()
        orgReposAt = 0L
        orgCountsAt = 0L
        _access.value = AccessStatus()
        AccessSnapshot.installs = null
        viewModelScope.launch(Dispatchers.IO) { container.clearCache() }
    }

    /** Call right before sending the user to GitHub to change repository access, so we reload when they return. */
    fun markInstallOpened() { awaitingInstall = true }

    /** Called whenever the app comes back to the foreground. */
    fun onAppResumed() {
        if (awaitingInstall) {
            awaitingInstall = false
            load(refresh = true)
        }
    }

    fun refresh() {
        load(refresh = true)
        (spaces.current.value as? Space.Org)?.let { loadOrgRepos(it.login); refreshOrgCounts(it, force = true) }
    }


    /**
     * The ⚠ number beside an organization in the switcher: reviews waiting plus issues assigned there. Two searches,
     * remembered for two minutes, asked one organization at a time by the sheet.
     */
    suspend fun loadBadge(login: String): Int? {
        val id = login.lowercase()
        val now = System.currentTimeMillis()
        badgeCache[id]?.let { (at, value) -> if (now - at < BADGE_TTL_MS) return value }
        val space = Space.org(id) as? Space.Org ?: return null
        val reviews = safeCall { gitHub.searchIssues(scopeIssueQuery("is:pr is:open review-requested:@me archived:false", space), 1, 1).second }.getOrNull()
        val assigned = safeCall { gitHub.searchIssues(scopeIssueQuery("is:issue is:open assignee:@me archived:false", space), 1, 1).second }.getOrNull()
        val value = com.gitplay.app.data.switcherBadge(reviews, assigned)
        badgeCache[id] = now to value
        return value
    }

    /** Completes an organization's repository list from GitHub. A refusal keeps what the personal list already shows. */
    fun loadOrgRepos(login: String) {
        val id = login.lowercase()
        orgReposJob?.cancel()
        orgReposAt = System.currentTimeMillis()
        orgReposJob = viewModelScope.launch {
            _orgRepos.update { it + (id to (it[id]?.copy(loading = true, failed = false) ?: OrgReposState(loading = true))) }
            safeCall { gitHub.orgRepos(id) }.fold(
                onSuccess = { list ->
                    _orgRepos.update { it + (id to OrgReposState(repos = list, truncated = list.size >= ORG_REPOS_CAP)) }
                },
                onFailure = {
                    _orgRepos.update { it + (id to (it[id]?.copy(loading = false, failed = true) ?: OrgReposState(failed = true))) }
                },
            )
        }
    }

    /**
     * The three Home counters of an organization: the same three searches as Personal, with `org:` added.
     * At most once every 15 seconds on their own, whatever the auto refresh setting says (search allows ~30 a minute).
     */
    private fun refreshOrgCounts(space: Space.Org, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (!throttleElapsed(orgCountsAt, now, ORG_COUNTS_EVERY_MS) || orgCountsJob?.isActive == true)) return
        orgCountsJob?.cancel()
        orgCountsAt = now
        orgCountsJob = viewModelScope.launch {
            val assigned = async { safeCall { gitHub.searchIssues(scopeIssueQuery("is:issue is:open assignee:@me archived:false", space), 1, 1).second } }
            val pulls = async { safeCall { gitHub.searchIssues(scopeIssueQuery("is:pr is:open author:@me archived:false", space), 1, 1).second } }
            val reviews = async { safeCall { gitHub.searchIssues(scopeIssueQuery("is:pr is:open review-requested:@me archived:false", space), 1, 1).second } }
            val a = assigned.await().getOrNull()
            val p = pulls.await().getOrNull()
            val r = reviews.await().getOrNull()
            // The person may have moved to another Space while this was in flight: those numbers belong to the old one.
            if (spaces.current.value != space) return@launch
            val before = _orgCounts.value
            _orgCounts.value = WorkCounts(assigned = a ?: before.assigned, pulls = p ?: before.pulls, reviews = r ?: before.reviews)
        }
    }

    // ----- Quick create (drawer → Create) -----
    // The drawer can start an issue or a branch in any repository without opening it first.

    /** Branch names of [repo], default branch first. Empty when GitHub can't be reached. */
    suspend fun quickBranches(repo: GhRepo): List<String> {
        val names = safeCall { gitHub.branches(repo.owner.login, repo.name) }.getOrDefault(emptyList()).map { it.name }
        return (listOf(repo.defaultBranch) + names).distinct()
    }

    /** Opens an issue; returns its number, or the message to show. */
    suspend fun quickCreateIssue(repo: GhRepo, title: String, body: String): Result<Int> =
        safeCall { gitHub.createIssue(repo.owner.login, repo.name, title.trim(), body.trim()).number }

    suspend fun quickCreateBranch(repo: GhRepo, newName: String, from: String): Result<Unit> =
        safeCall { gitHub.createBranch(repo.owner.login, repo.name, newName.trim(), from); Unit }

    /**
     * Auto refresh for Home. Re-asks only the three counters (issues, pull requests, reviews) every time.
     * The repository list is bigger, so it is re-fetched at most once a minute, unless [reposNow] is set
     * (the Repositories tab). Nothing shows a spinner, a failed check keeps what is on screen,
     * and unchanged answers do not redraw anything.
     */
    private var countsCheckedAt = 0L

    fun refreshQuietly(reposNow: Boolean = false) {
        if (job?.isActive == true || quietJob?.isActive == true) return
        if (_user.value !is UiState.Success) return
        val space = spaces.current.value
        // In an organization the counters are the organization's (and never reach the widgets); Personal is unchanged.
        if (space is Space.Org) {
            refreshOrgCounts(space, force = false)
            if (reposNow && throttleElapsed(orgReposAt, System.currentTimeMillis(), ORG_REPOS_EVERY_MS)) loadOrgRepos(space.login)
        }
        // Search has its own small allowance (30 a minute), so the three counters are asked at most once a minute.
        val countsDue = space !is Space.Org && System.currentTimeMillis() - countsCheckedAt >= QUIET_COUNTS_EVERY_MS
        if (countsDue) countsCheckedAt = System.currentTimeMillis()
        quietJob = viewModelScope.launch {
            val assigned = if (!countsDue) null else async { safeCall { gitHub.searchIssues("is:issue is:open assignee:@me archived:false", 1, 1).second } }
            val pulls = if (!countsDue) null else async { safeCall { gitHub.searchIssues("is:pr is:open author:@me archived:false", 1, 1).second } }
            val reviews = if (!countsDue) null else async { safeCall { gitHub.searchIssues("is:pr is:open review-requested:@me archived:false", 1, 1).second } }
            val now = System.currentTimeMillis()
            val reposCall = if (reposNow || now - reposCheckedAt >= QUIET_REPOS_EVERY_MS) async { safeCall { gitHub.allRepos() } } else null

            var heard = false
            if (assigned != null && pulls != null && reviews != null) {
                val before = _counts.value
                val a = assigned.await().getOrNull()
                val p = pulls.await().getOrNull()
                val r = reviews.await().getOrNull()
                _counts.value = WorkCounts(assigned = a ?: before.assigned, pulls = p ?: before.pulls, reviews = r ?: before.reviews)
                publishCounts()
                heard = a != null || p != null || r != null
            }

            reposCall?.await()?.getOrNull()?.let { list ->
                reposCheckedAt = now
                _repos.update { if (it.repos == list) it else it.copy(repos = list, loading = false, error = null) }
            }
            if (heard) _lastUpdated.value = System.currentTimeMillis()
        }
    }

    /** Used by the repository quick menu: is [owner]/[name] starred by the signed-in user? null if unknown. */
    fun loadStarred(owner: String, name: String, onResult: (Boolean?) -> Unit) {
        viewModelScope.launch { onResult(safeCall { gitHub.isStarred(owner, name) }.getOrNull()) }
    }

    fun setStarred(owner: String, name: String, star: Boolean, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(safeCall { gitHub.setStarred(owner, name, star) }.isSuccess) }
    }

    fun load(refresh: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            _repos.update { it.copy(loading = !refresh && it.repos.isEmpty(), refreshing = refresh, error = null) }
            val userCall = async { safeCall { gitHub.user() } }
            val reposCall = async { safeCall { gitHub.allRepos() } }
            val assignedCall = async { safeCall { gitHub.searchIssues("is:issue is:open assignee:@me archived:false", 1, 1).second } }
            val pullsCall = async { safeCall { gitHub.searchIssues("is:pr is:open author:@me archived:false", 1, 1).second } }
            val reviewCall = async { safeCall { gitHub.searchIssues("is:pr is:open review-requested:@me archived:false", 1, 1).second } }
            val installsCall = async { safeCall { gitHub.installations() } }
            val orgsCall = async { safeCall { gitHub.orgsWithRoles() } }

            userCall.await().fold(
                onSuccess = {
                    _user.value = UiState.Success(it)
                    // Remember who this token belongs to, so the account can be switched to later.
                    container.tokenStore.register(it.login, it.name, it.avatarUrl)
                    prefs.bindAccount(it.login)
                },
                onFailure = { if (_user.value !is UiState.Success) _user.value = UiState.Error(it.toUserMessage()) },
            )
            // The switcher's list. A failure keeps the saved copy; a list without the saved organization ends that Space.
            val orgsResult = orgsCall.await()
            orgsResult.fold(
                onSuccess = { list -> spaces.onOrgsLoaded(list.map { (u, role) -> SpaceOrg(u.login, u.avatarUrl, role) }) },
                onFailure = { spaces.onOrgsFailed() },
            )
            reposCall.await().fold(
                onSuccess = { list -> _repos.value = ReposState(repos = list, loading = false) },
                onFailure = { e -> _repos.update { it.copy(loading = false, refreshing = false, error = e.toUserMessage()) } },
            )
            installsCall.await().getOrNull()?.let { installs ->
                AccessSnapshot.installs = installs // lets errors elsewhere say "repo not shared" vs "permission missing"
                val me = (_user.value as? UiState.Success)?.data?.login
                val status = accessOf(installs, orgsResult.getOrNull().orEmpty().map { it.first }, me)
                _access.value = status
                if (status.none && !prefs.installPrompted) {
                    prefs.installPrompted = true
                    _installPrompt.value = true
                }
            }
            _counts.value = WorkCounts(
                assigned = assignedCall.await().getOrNull(),
                pulls = pullsCall.await().getOrNull(),
                reviews = reviewCall.await().getOrNull(),
            )
            publishCounts()
            reposCheckedAt = System.currentTimeMillis()
            _lastUpdated.value = reposCheckedAt
        }
    }

    fun setQuery(query: String) = _library.update { it.copy(query = query) }
    fun setFilter(filter: RepoFilter) = _library.update { it.copy(filter = filter) }
    fun setSort(sort: RepoSort) = _library.update { it.copy(sort = sort) }
    fun setLanguage(language: String?) = _library.update { it.copy(language = language) }
    fun clearFilters() = _library.update { LibraryFilters(sort = it.sort) }

    /** Signs the active account out. If another account is remembered it takes over, otherwise the sign-in screen shows. */
    fun signOut() {
        val leaving = container.tokenStore.activeLogin.value
        prefs.clearPersonal()
        container.tokenStore.signOutActive()
        spaces.clearAccount(leaving) // the Space choices of that account go with it
        prefs.bindAccount(container.tokenStore.activeLogin.value)
        com.gitplay.app.notify.RunWatcher.sync(container.appContext) // cancels polling and clears the tray
    }

    /** Instant switch to an account that is already signed in on this device. */
    fun switchAccount(login: String) {
        if (login.equals(activeLogin.value, ignoreCase = true)) return
        prefs.clearAccountState() // run watching belonged to the account we are leaving
        if (container.tokenStore.switchTo(login)) {
            prefs.bindAccount(login)
            com.gitplay.app.notify.RunWatcher.sync(container.appContext)
        }
    }

    /** Opens the sign-in screen for another GitHub account. The current one stays signed in. */
    fun addAccount(returnTo: String? = container.tokenStore.activeLogin.value) {
        prefs.clearAccountState()
        container.tokenStore.returnTo = returnTo
        container.tokenStore.beginAdd()
        prefs.bindAccount(null)
        com.gitplay.app.notify.RunWatcher.sync(container.appContext)
    }

    /**
     * Drops the current sign-in (and only that one) so the sign-in screen shows and a fresh token, with every permission
     * GitPlay asks for, replaces it. Other accounts stay signed in. Used when GitHub says a permission is missing.
     */
    fun reauthorize() {
        prefs.clearAccountState()
        container.tokenStore.clear()
        prefs.bindAccount(null)
        com.gitplay.app.notify.RunWatcher.sync(container.appContext)
    }

    /** Forgets one remembered account. */
    fun removeAccount(login: String) {
        if (login.equals(activeLogin.value, ignoreCase = true)) signOut()
        else {
            container.tokenStore.remove(login)
            spaces.clearAccount(login)
        }
    }
}

private const val QUIET_REPOS_EVERY_MS = 120_000L
private const val QUIET_COUNTS_EVERY_MS = 60_000L
private const val ORG_COUNTS_EVERY_MS = 15_000L
private const val ORG_REPOS_EVERY_MS = 60_000L
private const val ORG_REPOS_CAP = 1_000
private const val BADGE_TTL_MS = 120_000L

// ---------- Explore (search GitHub) ----------

enum class ExploreKind(val label: String) { REPOS("Repositories"), USERS("People") }

enum class ExploreSort(val label: String, val api: String?) {
    BEST("Best match", null), STARS("Most stars", "stars"), UPDATED("Recently updated", "updated")
}

enum class TrendingPeriod(val label: String, val days: Long) {
    DAY("Today", 1), WEEK("This week", 7), MONTH("This month", 30)
}

data class ExploreState(
    val query: String = "",
    val kind: ExploreKind = ExploreKind.REPOS,
    val language: String? = null,
    val sort: ExploreSort = ExploreSort.BEST,
    val period: TrendingPeriod = TrendingPeriod.WEEK,
    /** The organization the search is limited to (lowercase login), or null for all of GitHub. */
    val scope: String? = null,
)

/** The organization of a Space, or null for Personal. */
private fun Space.scopeLogin(): String? = (this as? Space.Org)?.login

class ExploreViewModel(private val gitHub: GitHubRepository, val prefs: UserPrefs, private val spaces: SpaceStore) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState(scope = spaces.current.value.scopeLogin()))
    val state: StateFlow<ExploreState> = _state.asStateFlow()
    private var job: Job? = null
    private var mix = 0

    val repos = Pager<GhRepo>(viewModelScope) { page ->
        val s = _state.value
        // Inside an organization there is no Trending: an empty search lists its repositories.
        val space: Space = s.scope?.let { Space.org(it) } ?: Space.Personal
        val trending = s.query.isBlank() && s.scope == null
        // Every other quiet refresh looks at what was pushed lately instead of the star count, so Trending keeps moving.
        val fresh = trending && mix % 2 == 1
        val base = if (trending) "created:>${LocalDate.now().minusDays(s.period.days)}" + (if (fresh) " stars:>20" else "") else s.query.trim()
        val q = scopeRepoSearch(if (s.language != null) "$base language:\"${s.language}\"" else base, space)
        val (items, total) = gitHub.searchRepos(q, if (trending) (if (fresh) "updated" else "stars") else s.sort.api, page)
        items to total
    }

    val users = Pager<GhUser>(viewModelScope) { page ->
        val s = _state.value
        if (s.query.isBlank()) {
            emptyList<GhUser>() to 0
        } else {
            val (items, total) = gitHub.searchUsers(s.query.trim(), page)
            items to total
        }
    }

    private val _focusSearch = MutableStateFlow(false)
    /** True when Home sent the user here to type: the screen focuses the field and opens the keyboard, then clears it. */
    val focusSearch: StateFlow<Boolean> = _focusSearch.asStateFlow()
    fun requestSearchFocus() { _focusSearch.value = true }
    fun consumeSearchFocus() { _focusSearch.value = false }

    init {
        run(debounce = false)
        // Entering or leaving an organization narrows or widens the search. Filters start over, like the tab itself.
        viewModelScope.launch {
            var first = true
            spaces.current.collect { space ->
                if (first) { first = false; return@collect }
                _state.update {
                    it.copy(scope = space.scopeLogin(), kind = if (space is Space.Org) ExploreKind.REPOS else it.kind, query = "", language = null)
                }
                run(debounce = false)
            }
        }
    }

    /** The ✕ on the scope chip: search all of GitHub. */
    fun clearScope() {
        _state.update { it.copy(scope = null) }
        run(debounce = false)
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        run(debounce = true)
    }

    /** Called when the user presses search on the keyboard: remember the query and search right away. */
    fun submit() {
        prefs.rememberSearch(_state.value.query)
        run(debounce = false)
    }

    fun useSearch(query: String) {
        _state.update { it.copy(query = query) }
        prefs.rememberSearch(query)
        run(debounce = false)
    }

    fun setKind(kind: ExploreKind) {
        if (kind == ExploreKind.USERS && _state.value.scope != null) return // user search cannot be limited to an organization
        _state.update { it.copy(kind = kind) }
        run(debounce = false)
    }

    fun setLanguage(language: String?) {
        _state.update { it.copy(language = language) }
        run(debounce = false)
    }

    fun setSort(sort: ExploreSort) {
        _state.update { it.copy(sort = sort) }
        run(debounce = false)
    }

    fun setPeriod(period: TrendingPeriod) {
        _state.update { it.copy(period = period) }
        run(debounce = false)
    }

    fun retry() = run(debounce = false)

    /** Quiet refresh of Trending: no spinner, and the list is only swapped when something changed. */
    fun autoRefresh() {
        val s = _state.value
        if (s.query.isNotBlank() || s.kind != ExploreKind.REPOS || s.scope != null) return
        mix++
        repos.quietReload()
    }

    private fun run(debounce: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(450)
            when (_state.value.kind) {
                ExploreKind.REPOS -> repos.refresh()
                ExploreKind.USERS -> users.refresh()
            }
        }
    }
}

// ---------- Work (my issues and pull requests) ----------

enum class WorkKind(val label: String) { ISSUES("Issues"), PULLS("Pull requests") }

enum class WorkRole(val label: String, val qualifier: String) {
    ASSIGNED("Assigned", "assignee:@me"),
    CREATED("Created", "author:@me"),
    MENTIONED("Mentioned", "mentions:@me"),
    REVIEW("Review requests", "review-requested:@me"),
}

data class WorkFilters(
    val kind: WorkKind = WorkKind.ISSUES,
    val role: WorkRole = WorkRole.ASSIGNED,
    val open: Boolean = true,
    /** Personal: everywhere you are. An organization: only inside it (`org:` is added to the search). */
    val scope: Space = Space.Personal,
)

class WorkViewModel(private val container: AppContainer) : ViewModel() {
    private val gitHub = container.gitHub
    private val _filters = MutableStateFlow(WorkFilters(scope = container.spaces.current.value))
    val filters: StateFlow<WorkFilters> = _filters.asStateFlow()

    val items = Pager<GhIssue>(viewModelScope) { page ->
        val f = _filters.value
        val type = if (f.kind == WorkKind.ISSUES) "is:issue" else "is:pr"
        val state = if (f.open) "is:open" else "is:closed"
        val (list, total) = gitHub.searchIssues(scopeIssueQuery("$type $state ${f.role.qualifier} archived:false", f.scope), page)
        list to total
    }

    init {
        viewModelScope.launch {
            var last: String? = null
            container.tokenStore.tokenFlow.collect { token ->
                if (token == null || (last != null && last != token)) {
                    items.reset()
                    _filters.value = WorkFilters(scope = container.spaces.current.value)
                }
                last = token
            }
        }
        // A Space change shows that Space's own list: filters start over and the first page is asked again.
        viewModelScope.launch {
            container.spaces.current.collect { space ->
                if (space != _filters.value.scope) {
                    _filters.value = WorkFilters(scope = space)
                    items.refresh()
                }
            }
        }
    }

    /** Whether the Work tab shows Studio (the editor's home) instead of issues and pull requests. */
    private val _studio = MutableStateFlow(false)
    val studio: StateFlow<Boolean> = _studio.asStateFlow()
    fun showStudio(on: Boolean = true) { _studio.value = on }

    fun ensureLoaded() = items.ensureLoaded()

    /** Auto refresh: swap in a fresh first page of the open list, only if it changed. */
    fun refreshQuietly() = items.quietReload()

    fun setKind(kind: WorkKind) {
        _filters.update {
            val role = if (kind == WorkKind.ISSUES && it.role == WorkRole.REVIEW) WorkRole.ASSIGNED else it.role
            it.copy(kind = kind, role = role)
        }
        items.refresh()
    }

    fun setRole(role: WorkRole) {
        _filters.update { it.copy(role = role) }
        items.refresh()
    }

    fun setOpen(open: Boolean) {
        _filters.update { it.copy(open = open) }
        items.refresh()
    }

    /** Jump to a preset, used by the Home tiles. */
    fun show(kind: WorkKind, role: WorkRole) {
        _studio.value = false
        _filters.value = WorkFilters(kind = kind, role = role, open = true, scope = _filters.value.scope)
        items.refresh()
    }
}

// ---------- Auth ----------

sealed interface AuthUiState {
    data object Idle : AuthUiState
    data object Starting : AuthUiState
    data object Browser : AuthUiState
    data class Waiting(val userCode: String, val verificationUri: String) : AuthUiState
    data class Error(val message: String) : AuthUiState
}

class AuthViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            auth.webLoginError.collect { message ->
                if (message != null) {
                    _state.value = AuthUiState.Error(message)
                    auth.clearWebLoginError()
                }
            }
        }
    }

    /** Browser sign-in: returns the URL to open, or null (and shows an error) if it can't start. */
    fun startBrowserLogin(): String? = try {
        job?.cancel()
        val url = auth.beginWebLogin()
        _state.value = AuthUiState.Browser
        url
    } catch (e: Exception) {
        _state.value = AuthUiState.Error(e.toUserMessage())
        null
    }

    fun signIn() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = AuthUiState.Starting
            val code = safeCall { auth.start() }.getOrElse {
                _state.value = AuthUiState.Error(it.toUserMessage())
                return@launch
            }
            _state.value = AuthUiState.Waiting(code.userCode, code.verificationUri)
            safeCall { auth.awaitToken(code) }
                .onSuccess { _state.value = AuthUiState.Idle }
                .onFailure { _state.value = AuthUiState.Error(it.toUserMessage()) }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = AuthUiState.Idle
    }
}

// ---------- Settings ----------

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    init {
        refreshCache()
    }

    fun refreshCache() {
        viewModelScope.launch(Dispatchers.IO) { _cacheBytes.value = container.cacheSize() }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            container.clearCache()
            _cacheBytes.value = container.cacheSize()
        }
    }

    /** Runs one reset from Settings. [onDone] is called on the main thread when it has finished. */
    fun reset(target: com.gitplay.app.ui.settings.ResetTarget, onDone: () -> Unit) {
        val prefs = container.prefs
        when (target) {
            com.gitplay.app.ui.settings.ResetTarget.APPEARANCE -> prefs.resetAppearance()
            com.gitplay.app.ui.settings.ResetTarget.READING -> prefs.resetReading()
            com.gitplay.app.ui.settings.ResetTarget.GENERAL -> prefs.resetGeneral()
            com.gitplay.app.ui.settings.ResetTarget.NOTIFICATIONS -> {
                prefs.resetNotificationSettings()
                com.gitplay.app.notify.RunWatcher.sync(container.appContext) // stops polling and clears the tray
            }
            com.gitplay.app.ui.settings.ResetTarget.SECURITY -> { prefs.resetSecurity(); container.lock.unlock() }
            com.gitplay.app.ui.settings.ResetTarget.LIBRARY -> prefs.clearLibraryData()
            com.gitplay.app.ui.settings.ResetTarget.STATISTICS -> container.stats.reset()
            com.gitplay.app.ui.settings.ResetTarget.ALL_SETTINGS -> {
                prefs.resetAppearance(); prefs.resetReading(); prefs.resetGeneral()
                prefs.resetNotificationSettings(); prefs.resetSecurity(); container.lock.unlock()
                com.gitplay.app.notify.RunWatcher.sync(container.appContext)
            }
            com.gitplay.app.ui.settings.ResetTarget.EVERYTHING -> {
                viewModelScope.launch(Dispatchers.IO) {
                    container.eraseEverything()
                    kotlinx.coroutines.withContext(Dispatchers.Main) { onDone() }
                }
                return
            }
        }
        onDone()
    }
}
