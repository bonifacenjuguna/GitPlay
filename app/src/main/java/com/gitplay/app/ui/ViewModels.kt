package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.AuthRepository
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------- Main (user + repositories) ----------

data class ReposState(
    val repos: List<GhRepo> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val gitHub = container.gitHub
    private val _user = MutableStateFlow<UiState<GhUser>>(UiState.Loading)
    val user: StateFlow<UiState<GhUser>> = _user.asStateFlow()
    private val _repos = MutableStateFlow(ReposState())
    val repos: StateFlow<ReposState> = _repos.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            container.tokenStore.tokenFlow.collect { token ->
                if (token == null) reset() else load(refresh = false)
            }
        }
    }

    private fun reset() {
        job?.cancel()
        _user.value = UiState.Loading
        _repos.value = ReposState()
    }

    fun refresh() = load(refresh = true)

    fun load(refresh: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            _repos.update { it.copy(loading = !refresh && it.repos.isEmpty(), refreshing = refresh, error = null) }
            val userCall = async { safeCall { gitHub.user() } }
            val reposCall = async { safeCall { gitHub.allRepos() } }

            userCall.await().fold(
                onSuccess = { _user.value = UiState.Success(it) },
                onFailure = { if (_user.value !is UiState.Success) _user.value = UiState.Error(it.toUserMessage()) },
            )
            reposCall.await().fold(
                onSuccess = { list -> _repos.value = ReposState(repos = list, loading = false) },
                onFailure = { e -> _repos.update { it.copy(loading = false, refreshing = false, error = e.toUserMessage()) } },
            )
        }
    }

    fun signOut() = container.tokenStore.clear()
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

// ---------- Repository detail ----------

class RepoDetailViewModel(
    private val gitHub: GitHubRepository,
    val owner: String,
    val name: String,
) : ViewModel() {
    private val _info = MutableStateFlow<UiState<GhRepo>>(UiState.Loading)
    val info: StateFlow<UiState<GhRepo>> = _info.asStateFlow()
    private val _path = MutableStateFlow("")
    val path: StateFlow<String> = _path.asStateFlow()
    private val _contents = MutableStateFlow<UiState<List<GhContent>>>(UiState.Loading)
    val contents: StateFlow<UiState<List<GhContent>>> = _contents.asStateFlow()
    private val _readme = MutableStateFlow<UiState<String?>>(UiState.Loading)
    val readme: StateFlow<UiState<String?>> = _readme.asStateFlow()

    private val cache = mutableMapOf<String, List<GhContent>>()
    private var contentsJob: Job? = null

    init {
        loadInfo()
        open("")
        loadReadme()
    }

    fun loadInfo() {
        viewModelScope.launch {
            _info.value = UiState.Loading
            _info.value = safeCall { gitHub.repo(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun loadReadme() {
        viewModelScope.launch {
            _readme.value = UiState.Loading
            _readme.value = safeCall { gitHub.readme(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun open(path: String) {
        _path.value = path
        contentsJob?.cancel()
        cache[path]?.let {
            _contents.value = UiState.Success(it)
            return
        }
        contentsJob = viewModelScope.launch {
            _contents.value = UiState.Loading
            _contents.value = safeCall { gitHub.contents(owner, name, path) }.fold(
                onSuccess = { cache[path] = it; UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun up() = open(_path.value.substringBeforeLast('/', ""))

    fun reloadContents() {
        cache.remove(_path.value)
        open(_path.value)
    }
}

class FileViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val path: String,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<FileResult>>(UiState.Loading)
    val state: StateFlow<UiState<FileResult>> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            _state.value = safeCall { gitHub.file(owner, name, path) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }
}
