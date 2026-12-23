package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Profile of any user or organization (including the signed-in user). */
class UserViewModel(
    private val gitHub: GitHubRepository,
    val login: String,
    val isMe: Boolean,
) : ViewModel() {
    private val _user = MutableStateFlow<UiState<GhUser>>(UiState.Loading)
    suspend fun socials(): List<String> = safeCall { gitHub.socials(login) }.getOrNull().orEmpty()
    val user: StateFlow<UiState<GhUser>> = _user.asStateFlow()
    private val _following = MutableStateFlow<Boolean?>(null)
    val following: StateFlow<Boolean?> = _following.asStateFlow()
    private val _followerDelta = MutableStateFlow(0)
    /** +1 / -1 while you follow or unfollow, so the count moves at once instead of waiting for GitHub. */
    val followerDelta: StateFlow<Int> = _followerDelta.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val repos = Pager<GhRepo>(viewModelScope) { page -> gitHub.userRepos(login, page) to null }
    val followers = Pager<GhUser>(viewModelScope) { page -> gitHub.followers(login, page) to null }
    val followingList = Pager<GhUser>(viewModelScope) { page -> gitHub.following(login, page) to null }

    private val _followsMe = MutableStateFlow(false)
    /** This person follows you, so the button can offer to follow back. */
    val followsMe = _followsMe.asStateFlow()
    private val _myFollowing = MutableStateFlow<Set<String>?>(null)
    /** On your own profile: who you follow, for the Follow back buttons in your followers list. */
    val myFollowing = _myFollowing.asStateFlow()

    fun followBack(person: String) {
        val before = _myFollowing.value ?: return
        _myFollowing.value = before + person.lowercase()
        viewModelScope.launch {
            safeCall { gitHub.setFollowing(person, true) }.onFailure {
                _myFollowing.update { set -> set?.minus(person.lowercase()) }
                _messages.tryEmit("Couldn’t follow $person. ${it.toUserMessage()}")
            }
        }
    }

    init {
        load()
        repos.ensureLoaded()
        if (!isMe) {
            viewModelScope.launch { _following.value = safeCall { gitHub.isFollowing(login) }.getOrNull() }
            viewModelScope.launch { _followsMe.value = safeCall { gitHub.followsMe(login) }.getOrDefault(false) }
        } else {
            viewModelScope.launch { _myFollowing.value = safeCall { gitHub.myFollowing() }.getOrNull() }
        }
    }

    fun load() {
        viewModelScope.launch {
            _user.value = UiState.Loading
            _user.value = safeCall { gitHub.userByLogin(login) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun toggleFollow() {
        val current = _following.value ?: return
        _following.value = !current
        _followerDelta.update { it + if (current) -1 else 1 }
        viewModelScope.launch {
            safeCall { gitHub.setFollowing(login, !current) }.onFailure {
                _following.value = current
                _followerDelta.update { it + if (current) 1 else -1 }
                _messages.tryEmit("Couldn’t update follow. ${it.toUserMessage()}")
            }
        }
    }
}

/** Repositories the signed-in user has starred on GitHub. */
class StarredViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    val repos = Pager<GhRepo>(viewModelScope) { page -> gitHub.starred(page) to null }
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** What went wrong with a bulk change, for the screen's snackbar. */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init { repos.ensureLoaded() }

    fun setQuery(query: String) { _query.value = query }

    /** Keeps fetching pages until every starred repository is here (so sorting and filters see all of them). */
    fun loadAll() {
        viewModelScope.launch {
            var guard = 0
            while (guard++ < 60) {
                val s = repos.state.value
                if (!s.loaded || s.endReached || s.error != null || s.loading || s.refreshing) break
                repos.loadMore()
                repos.state.first { !it.loadingMore }
            }
        }
    }

    /**
     * Unstars on GitHub. The rows leave the list at once; any that GitHub refuses are put back.
     * Returns the list as it was, so [restar] can undo exactly.
     */
    fun unstar(list: List<GhRepo>): List<GhRepo> {
        val before = repos.state.value.items
        val gone = list.map { it.id }.toSet()
        repos.update { cur -> cur.filterNot { it.id in gone } }
        viewModelScope.launch {
            val failed = ArrayList<GhRepo>()
            list.forEach { r -> safeCall { gitHub.setStarred(r.owner.login, r.name, false) }.onFailure { failed += r } }
            if (failed.isNotEmpty()) {
                putBack(failed, before)
                _messages.tryEmit(
                    if (failed.size == list.size) "Couldn’t remove the star. Check your connection and try again."
                    else "Couldn’t unstar ${failed.size} of ${list.size}.",
                )
            }
        }
        return before
    }

    /** Undo for [unstar]: stars them again and puts them back where they were. */
    fun restar(list: List<GhRepo>, original: List<GhRepo>) {
        putBack(list, original)
        viewModelScope.launch {
            val failed = ArrayList<GhRepo>()
            list.forEach { r -> safeCall { gitHub.setStarred(r.owner.login, r.name, true) }.onFailure { failed += r } }
            if (failed.isNotEmpty()) {
                val ids = failed.map { it.id }.toSet()
                repos.update { cur -> cur.filterNot { it.id in ids } }
                _messages.tryEmit("Couldn’t star ${failed.size} again.")
            }
        }
    }

    private fun putBack(list: List<GhRepo>, original: List<GhRepo>) {
        val back = list.map { it.id }.toSet()
        repos.update { cur ->
            val have = cur.map { it.id }.toSet()
            original.filter { it.id in back || it.id in have } + cur.filter { c -> original.none { it.id == c.id } }
        }
    }
}

/** Organizations the signed-in user belongs to. */
class OrgsViewModel(private val gitHub: GitHubRepository, private val spaces: com.gitplay.app.data.SpaceStore) : ViewModel() {
    private val _orgs = MutableStateFlow<UiState<List<GhUser>>>(UiState.Loading)
    val orgs: StateFlow<UiState<List<GhUser>>> = _orgs.asStateFlow()

    private val _roles = MutableStateFlow<Map<String, String?>>(emptyMap())
    /** Your role in each organization (lowercase login to GitHub's word: "admin" or "member"), where GitHub says it. */
    val roles: StateFlow<Map<String, String?>> = _roles.asStateFlow()

    /** Leaves [login]. [onDone] gets null on success or GitHub's own message (for example "last owner") on refusal. */
    fun leave(login: String, me: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            safeCall { gitHub.leaveOrg(login, me) }.fold(
                onSuccess = {
                    spaces.onLeft(login) // falls back to Personal if you were viewing it, and says so
                    (_orgs.value as? UiState.Success)?.let { cur ->
                        _orgs.value = UiState.Success(cur.data.filterNot { it.login.equals(login, ignoreCase = true) })
                    }
                    onDone(null)
                },
                onFailure = { onDone(it.toUserMessage()) },
            )
        }
    }

    /** Publishes a fresh list to the list on screen and to the Space switcher. */
    private fun publish(list: List<Pair<GhUser, String?>>) {
        _roles.value = list.associate { (u, role) -> u.login.lowercase() to role }
        spaces.onOrgsLoaded(list.map { (u, role) -> com.gitplay.app.data.SpaceOrg(u.login, u.avatarUrl, role) })
        _orgs.value = UiState.Success(list.map { it.first })
    }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _orgs.value = UiState.Loading
            safeCall { gitHub.orgsWithRoles() }.fold(
                onSuccess = { publish(it) },
                onFailure = { spaces.onOrgsFailed(); _orgs.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    /** Pull to refresh: the list stays on screen, and a failure leaves it as it was. */
    fun refresh() {
        viewModelScope.launch {
            _refreshing.value = true
            safeCall { gitHub.orgsWithRoles() }.onSuccess { publish(it) }
            _refreshing.value = false
        }
    }
}
