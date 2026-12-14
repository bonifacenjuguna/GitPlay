package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.OrgMember
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhOrgDetail
import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhTeam
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Everything about one organization that its owners can change: members, teams, invitations, access and settings. */
class OrgManageViewModel(
    private val gitHub: GitHubRepository,
    val org: String,
    val me: String?,
) : ViewModel() {
    private val _detail = MutableStateFlow<UiState<GhOrgDetail>>(UiState.Loading)
    val detail: StateFlow<UiState<GhOrgDetail>> = _detail.asStateFlow()

    /** Your role here: "admin" (owner), "member", or null when GitHub didn't say. */
    private val _role = MutableStateFlow<String?>(null)
    val role: StateFlow<String?> = _role.asStateFlow()

    private val _members = MutableStateFlow<UiState<List<OrgMember>>>(UiState.Loading)
    val members: StateFlow<UiState<List<OrgMember>>> = _members.asStateFlow()

    private val _teams = MutableStateFlow<UiState<List<GhTeam>>>(UiState.Loading)
    val teams: StateFlow<UiState<List<GhTeam>>> = _teams.asStateFlow()

    private val _invites = MutableStateFlow<UiState<List<GhOrgInvite>>>(UiState.Loading)
    val invites: StateFlow<UiState<List<GhOrgInvite>>> = _invites.asStateFlow()

    private val _outside = MutableStateFlow<UiState<List<GhUser>>>(UiState.Loading)
    val outside: StateFlow<UiState<List<GhUser>>> = _outside.asStateFlow()

    private val _blocked = MutableStateFlow<UiState<List<GhUser>>>(UiState.Loading)
    val blocked: StateFlow<UiState<List<GhUser>>> = _blocked.asStateFlow()

    /** Members of the team that is open in the team sheet. */
    private val _teamMembers = MutableStateFlow<UiState<List<GhUser>>>(UiState.Loading)
    val teamMembers: StateFlow<UiState<List<GhUser>>> = _teamMembers.asStateFlow()

    private val _publicMember = MutableStateFlow<Boolean?>(null)
    val publicMember: StateFlow<Boolean?> = _publicMember.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val loaded = mutableSetOf<String>()
    private var currentTeam: String? = null

    val isOwner: Boolean get() = _role.value == "admin"

    init {
        loadCore()
        loadMembers()
    }

    private fun loadCore() {
        viewModelScope.launch {
            _detail.value = safeCall { gitHub.orgDetail(org) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
        val who = me ?: return
        viewModelScope.launch {
            _role.value = gitHub.myOrgRole(org, who)?.role
            _publicMember.value = safeCall { gitHub.isPublicMember(org, who) }.getOrNull()
        }
    }

    fun loadMembers() {
        viewModelScope.launch {
            val result = safeCall {
                val owners = gitHub.orgOwners(org).map { it.login.lowercase() }.toSet()
                gitHub.orgMembers(org).map { OrgMember(it, it.login.lowercase() in owners) }
            }
            _members.value = result.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
            // The members list is the best sign of the signed-in person's role when GitHub won't say it directly.
            if (_role.value == null && me != null) {
                (result.getOrNull())?.firstOrNull { it.user.login.equals(me, ignoreCase = true) }
                    ?.let { _role.value = if (it.owner) "admin" else "member" }
            }
        }
    }

    fun loadTeams() { viewModelScope.launch { _teams.value = load { gitHub.orgTeams(org) } } }
    fun loadInvites() { viewModelScope.launch { _invites.value = load { gitHub.orgInvites(org) } } }
    fun loadAccess() {
        viewModelScope.launch { _outside.value = load { gitHub.outsideCollaborators(org) } }
        viewModelScope.launch { _blocked.value = load { gitHub.orgBlocks(org) } }
    }

    private suspend fun <T> load(block: suspend () -> List<T>): UiState<List<T>> =
        safeCall { block() }.fold(onSuccess = { UiState.Success(it) }, onFailure = { UiState.Error(it.toUserMessage()) })

    /** Loads a tab the first time it is opened. */
    fun ensure(tab: String) {
        if (!loaded.add(tab)) return
        when (tab) {
            "teams" -> loadTeams()
            "invites" -> loadInvites()
            "access" -> loadAccess()
        }
    }

    /** Pull to refresh: reloads the tab that is showing and keeps the old list on screen until the answer comes. */
    fun refresh(tab: String) {
        viewModelScope.launch {
            _refreshing.value = true
            when (tab) {
                "members" -> {
                    safeCall {
                        val owners = gitHub.orgOwners(org).map { it.login.lowercase() }.toSet()
                        gitHub.orgMembers(org).map { OrgMember(it, it.login.lowercase() in owners) }
                    }.onSuccess { _members.value = UiState.Success(it) }
                }
                "teams" -> safeCall { gitHub.orgTeams(org) }.onSuccess { _teams.value = UiState.Success(it) }
                "invites" -> safeCall { gitHub.orgInvites(org) }.onSuccess { _invites.value = UiState.Success(it) }
                "access" -> {
                    safeCall { gitHub.outsideCollaborators(org) }.onSuccess { _outside.value = UiState.Success(it) }
                    safeCall { gitHub.orgBlocks(org) }.onSuccess { _blocked.value = UiState.Success(it) }
                }
                else -> loadCore()
            }
            _refreshing.value = false
        }
    }

    /** Runs one change, says [done] when it worked or GitHub's own words when it didn't, then runs [after]. */
    private fun act(done: String, after: () -> Unit = {}, block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            safeCall { block() }.fold(
                onSuccess = { _messages.tryEmit(done); after() },
                onFailure = { _messages.tryEmit(it.toUserMessage()) },
            )
            _busy.value = false
        }
    }

    // ----- People -----

    fun invite(who: String, owner: Boolean, onDone: () -> Unit) {
        act("Invitation sent", after = { loadInvites(); loadMembers(); onDone() }) { gitHub.inviteToOrg(org, who, owner) }
    }

    fun setOwner(login: String, owner: Boolean) {
        act(if (owner) "$login is now an owner" else "$login is now a member", after = { loadMembers() }) {
            gitHub.setOrgRole(org, login, owner)
        }
    }

    fun removeMembers(logins: List<String>) {
        if (logins.isEmpty()) return
        act(
            if (logins.size == 1) "${logins.first()} was removed" else "${logins.size} people were removed",
            after = { loadMembers() },
        ) {
            val failed = mutableListOf<String>()
            logins.forEach { l -> safeCall { gitHub.removeOrgMember(org, l) }.onFailure { failed += l } }
            check(failed.isEmpty()) { "Couldn’t remove ${failed.joinToString(", ")}. Owners can only be removed by another owner." }
        }
    }

    fun cancelInvites(ids: List<Long>) {
        if (ids.isEmpty()) return
        act(if (ids.size == 1) "Invitation cancelled" else "${ids.size} invitations cancelled", after = { loadInvites() }) {
            var failed = 0
            ids.forEach { id -> safeCall { gitHub.cancelOrgInvite(org, id) }.onFailure { failed++ } }
            check(failed == 0) { "Couldn’t cancel $failed of ${ids.size} invitations." }
        }
    }

    fun removeOutside(login: String) {
        act("$login can no longer reach the organization’s repositories", after = { loadAccess() }) {
            gitHub.removeOutsideCollaborator(org, login)
        }
    }

    fun block(login: String, onDone: () -> Unit) {
        act("$login is blocked", after = { loadAccess(); onDone() }) { gitHub.blockInOrg(org, login) }
    }

    fun unblock(login: String) {
        act("$login is unblocked", after = { loadAccess() }) { gitHub.unblockInOrg(org, login) }
    }

    // ----- Teams -----

    fun createTeam(name: String, description: String, secret: Boolean, onDone: () -> Unit) {
        act("Team created", after = { loadTeams(); onDone() }) { gitHub.createTeam(org, name, description, secret) }
    }

    fun deleteTeam(slug: String) {
        act("Team deleted", after = { loadTeams() }) { gitHub.deleteTeam(org, slug) }
    }

    fun openTeam(slug: String) {
        currentTeam = slug
        _teamMembers.value = UiState.Loading
        viewModelScope.launch { _teamMembers.value = load { gitHub.teamMembers(org, slug) } }
    }

    fun closeTeam() { currentTeam = null }

    fun addToTeam(login: String, onDone: () -> Unit) {
        val slug = currentTeam ?: return
        act("${login.trim().removePrefix("@")} was added", after = { openTeam(slug); onDone() }) { gitHub.addTeamMember(org, slug, login) }
    }

    fun removeFromTeam(login: String) {
        val slug = currentTeam ?: return
        act("$login was removed from the team", after = { openTeam(slug) }) { gitHub.removeTeamMember(org, slug, login) }
    }

    // ----- Settings -----

    fun saveProfile(
        name: String, description: String, company: String, blog: String, location: String, email: String, twitter: String,
        onDone: () -> Unit,
    ) {
        act("Organization profile saved", after = { loadCore(); onDone() }) {
            gitHub.updateOrgProfile(org, name, description, company, blog, location, email, twitter)
        }
    }

    fun setDefaultPermission(permission: String) {
        act("Members now get “$permission” by default", after = { loadCore() }) { gitHub.updateOrgPolicy(org, permission, null) }
    }

    fun setMembersCanCreate(allowed: Boolean) {
        act(if (allowed) "Members can create repositories" else "Only owners can create repositories", after = { loadCore() }) {
            gitHub.updateOrgPolicy(org, null, allowed)
        }
    }

    fun setPublicMembership(visible: Boolean) {
        val who = me ?: return
        act(if (visible) "Your membership is public" else "Your membership is private", after = { _publicMember.value = visible }) {
            gitHub.setPublicMembership(org, who, visible)
        }
    }

    fun leave(onDone: () -> Unit) {
        val who = me ?: return
        act("You left $org", after = onDone) { gitHub.removeOrgMember(org, who) }
    }
}
