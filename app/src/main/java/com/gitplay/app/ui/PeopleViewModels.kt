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

    init {
        load()
        repos.ensureLoaded()
        if (!isMe) {
            viewModelScope.launch { _following.value = safeCall { gitHub.isFollowing(login) }.getOrNull() }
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
class StarredViewModel(gitHub: GitHubRepository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    val repos = Pager<GhRepo>(viewModelScope) { page -> gitHub.starred(page) to null }

    init { repos.ensureLoaded() }

    fun setQuery(query: String) { _query.value = query }
}

/** Organizations the signed-in user belongs to. */
class OrgsViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    private val _orgs = MutableStateFlow<UiState<List<GhUser>>>(UiState.Loading)
    val orgs: StateFlow<UiState<List<GhUser>>> = _orgs.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _orgs.value = UiState.Loading
            _orgs.value = safeCall { gitHub.orgs() }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }
}
