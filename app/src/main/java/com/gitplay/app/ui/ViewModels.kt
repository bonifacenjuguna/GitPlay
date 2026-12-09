package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.AuthRepository
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.Page
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhPullFile
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------- Library filters ----------

enum class RepoFilter(val label: String) {
    ALL("All"), PUBLIC("Public"), PRIVATE("Private"), FORKS("Forks"), ARCHIVED("Archived")
}

enum class RepoSort(val label: String) {
    UPDATED("Recently updated"), NAME("Name"), STARS("Stars")
}

data class LibraryFilters(
    val query: String = "",
    val filter: RepoFilter = RepoFilter.ALL,
    val sort: RepoSort = RepoSort.UPDATED,
)

fun List<GhRepo>.applyLibrary(f: LibraryFilters): List<GhRepo> {
    val q = f.query.trim()
    val filtered = filter { repo ->
        val passesFilter = when (f.filter) {
            RepoFilter.ALL -> true
            RepoFilter.PUBLIC -> !repo.isPrivate
            RepoFilter.PRIVATE -> repo.isPrivate
            RepoFilter.FORKS -> repo.fork
            RepoFilter.ARCHIVED -> repo.archived
        }
        passesFilter && (q.isEmpty() ||
            repo.name.contains(q, ignoreCase = true) ||
            (repo.description?.contains(q, ignoreCase = true) == true) ||
            repo.language.equals(q, ignoreCase = true) ||
            repo.topics.any { it.contains(q, ignoreCase = true) })
    }
    return when (f.sort) {
        RepoSort.UPDATED -> filtered.sortedByDescending { it.updatedAt ?: "" }
        RepoSort.NAME -> filtered.sortedBy { it.name.lowercase() }
        RepoSort.STARS -> filtered.sortedByDescending { it.stars }
    }
}

// ---------- Main (user + repositories) ----------

data class ReposState(
    val repos: List<GhRepo> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val gitHub = container.gitHub
    val prefs: UserPrefs = container.prefs

    private val _user = MutableStateFlow<UiState<GhUser>>(UiState.Loading)
    val user: StateFlow<UiState<GhUser>> = _user.asStateFlow()
    private val _repos = MutableStateFlow(ReposState())
    val repos: StateFlow<ReposState> = _repos.asStateFlow()
    private val _library = MutableStateFlow(LibraryFilters())
    val library: StateFlow<LibraryFilters> = _library.asStateFlow()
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
        _library.value = LibraryFilters()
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

    fun setQuery(query: String) = _library.update { it.copy(query = query) }
    fun setFilter(filter: RepoFilter) = _library.update { it.copy(filter = filter) }
    fun setSort(sort: RepoSort) = _library.update { it.copy(sort = sort) }

    fun toggleFavorite(fullName: String) = prefs.toggleFavorite(fullName)

    fun signOut() {
        prefs.clearPersonal()
        container.tokenStore.clear()
    }
}

// ---------- Explore (search public repositories) ----------

data class ExploreState(
    val query: String = "",
    val language: String? = null,
    val results: UiState<List<GhRepo>> = UiState.Loading,
)

class ExploreViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState())
    val state: StateFlow<ExploreState> = _state.asStateFlow()
    private var job: Job? = null

    init { run(debounce = false) }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        run(debounce = true)
    }

    fun setLanguage(language: String?) {
        _state.update { it.copy(language = language) }
        run(debounce = false)
    }

    fun retry() = run(debounce = false)

    private fun run(debounce: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(450)
            _state.update { it.copy(results = UiState.Loading) }
            val s = _state.value
            val trending = s.query.isBlank()
            val base = if (trending) "created:>${LocalDate.now().minusDays(7)}" else s.query.trim()
            val q = if (s.language != null) "$base language:${s.language}" else base
            val result = safeCall { gitHub.search(q, if (trending) "stars" else null) }.fold(
                onSuccess = { list -> UiState.Success(list) },
                onFailure = { e -> UiState.Error(e.toUserMessage()) },
            )
            _state.update { it.copy(results = result) }
        }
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

// ---------- Paging helper (issues, pull requests) ----------

data class PagedState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
)

enum class ItemFilter(val api: String, val label: String) {
    OPEN("open", "Open"), CLOSED("closed", "Closed")
}

class PagedLoader<T>(
    private val scope: CoroutineScope,
    private val fetch: suspend (page: Int) -> Page<T>,
) {
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state.asStateFlow()
    private var job: Job? = null
    private var next = 1

    fun ensure() {
        val s = _state.value
        if (!s.loaded && !s.loading) reload()
    }

    fun reload() = start(reset = true)

    fun more() {
        val s = _state.value
        if (!s.loaded || s.loading || s.loadingMore || s.endReached) return
        start(reset = false)
    }

    private fun start(reset: Boolean) {
        job?.cancel()
        if (reset) {
            next = 1
            _state.value = PagedState(loading = true)
        } else {
            _state.update { it.copy(loadingMore = true, error = null) }
        }
        val page = next
        job = scope.launch {
            safeCall { fetch(page) }.fold(
                onSuccess = { result ->
                    next = page + 1
                    _state.update {
                        it.copy(
                            items = it.items + result.items,
                            loading = false,
                            loadingMore = false,
                            loaded = true,
                            error = null,
                            endReached = !result.hasMore,
                        )
                    }
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(loading = false, loadingMore = false, loaded = true, error = e.toUserMessage())
                    }
                },
            )
        }
    }
}

// ---------- Repository detail ----------

data class CommitsState(
    val items: List<GhCommit> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
)

class RepoDetailViewModel(
    private val gitHub: GitHubRepository,
    private val prefs: UserPrefs,
    val owner: String,
    val name: String,
) : ViewModel() {
    private val _info = MutableStateFlow<UiState<GhRepo>>(UiState.Loading)
    val info: StateFlow<UiState<GhRepo>> = _info.asStateFlow()

    /** The selected branch; null means the repository's default branch. */
    private val _ref = MutableStateFlow<String?>(null)
    val ref: StateFlow<String?> = _ref.asStateFlow()

    private val _path = MutableStateFlow("")
    val path: StateFlow<String> = _path.asStateFlow()
    private val _contents = MutableStateFlow<UiState<List<GhContent>>>(UiState.Loading)
    val contents: StateFlow<UiState<List<GhContent>>> = _contents.asStateFlow()
    private val _readme = MutableStateFlow<UiState<String?>>(UiState.Loading)
    val readme: StateFlow<UiState<String?>> = _readme.asStateFlow()
    private val _branches = MutableStateFlow<UiState<List<GhBranch>>>(UiState.Loading)
    val branches: StateFlow<UiState<List<GhBranch>>> = _branches.asStateFlow()
    private val _languages = MutableStateFlow<UiState<Map<String, Long>>>(UiState.Loading)
    val languages: StateFlow<UiState<Map<String, Long>>> = _languages.asStateFlow()
    private val _commits = MutableStateFlow(CommitsState())
    val commits: StateFlow<CommitsState> = _commits.asStateFlow()

    val favorites: StateFlow<List<String>> = prefs.favorites

    private val _issueFilter = MutableStateFlow(ItemFilter.OPEN)
    val issueFilter: StateFlow<ItemFilter> = _issueFilter.asStateFlow()
    private val issueLoader = PagedLoader(viewModelScope) { page -> gitHub.issues(owner, name, _issueFilter.value.api, page) }
    val issues: StateFlow<PagedState<GhIssue>> = issueLoader.state

    private val _pullFilter = MutableStateFlow(ItemFilter.OPEN)
    val pullFilter: StateFlow<ItemFilter> = _pullFilter.asStateFlow()
    private val pullLoader = PagedLoader(viewModelScope) { page -> gitHub.pulls(owner, name, _pullFilter.value.api, page) }
    val pulls: StateFlow<PagedState<GhPull>> = pullLoader.state

    private val cache = mutableMapOf<String, List<GhContent>>()
    private var contentsJob: Job? = null
    private var readmeJob: Job? = null
    private var commitsJob: Job? = null
    private var commitPage = 1

    init {
        prefs.markViewed("$owner/$name")
        loadInfo()
        loadLanguages()
        loadBranches()
        open("")
        loadReadme()
    }

    fun ensureIssues() = issueLoader.ensure()
    fun reloadIssues() = issueLoader.reload()
    fun moreIssues() = issueLoader.more()
    fun setIssueFilter(filter: ItemFilter) {
        if (filter == _issueFilter.value) return
        _issueFilter.value = filter
        issueLoader.reload()
    }

    fun ensurePulls() = pullLoader.ensure()
    fun reloadPulls() = pullLoader.reload()
    fun morePulls() = pullLoader.more()
    fun setPullFilter(filter: ItemFilter) {
        if (filter == _pullFilter.value) return
        _pullFilter.value = filter
        pullLoader.reload()
    }

    fun fullName(): String = (_info.value as? UiState.Success)?.data?.fullName ?: "$owner/$name"

    fun toggleFavorite() = prefs.toggleFavorite(fullName())

    /** The branch actually being shown (explicit selection, otherwise the default branch). */
    fun currentRef(): String? = _ref.value ?: (_info.value as? UiState.Success)?.data?.defaultBranch

    fun loadInfo() {
        viewModelScope.launch {
            _info.value = UiState.Loading
            _info.value = safeCall { gitHub.repo(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun loadLanguages() {
        viewModelScope.launch {
            _languages.value = safeCall { gitHub.languages(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun loadBranches() {
        viewModelScope.launch {
            _branches.value = UiState.Loading
            _branches.value = safeCall { gitHub.branches(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun loadReadme() {
        readmeJob?.cancel()
        readmeJob = viewModelScope.launch {
            _readme.value = UiState.Loading
            _readme.value = safeCall { gitHub.readme(owner, name, _ref.value) }.fold(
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
            _contents.value = safeCall { gitHub.contents(owner, name, path, _ref.value) }.fold(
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

    fun selectBranch(branch: String) {
        if (branch == currentRef()) return
        _ref.value = branch
        cache.clear()
        open("")
        loadReadme()
        if (_commits.value.loaded || _commits.value.loading) loadCommits(reset = true)
    }

    fun ensureCommits() {
        val s = _commits.value
        if (!s.loaded && !s.loading) loadCommits(reset = true)
    }

    fun reloadCommits() = loadCommits(reset = true)

    fun loadMoreCommits() {
        val s = _commits.value
        if (s.loading || s.loadingMore || s.endReached) return
        loadCommits(reset = false)
    }

    private fun loadCommits(reset: Boolean) {
        commitsJob?.cancel()
        if (reset) {
            commitPage = 1
            _commits.value = CommitsState(loading = true)
        } else {
            _commits.update { it.copy(loadingMore = true, error = null) }
        }
        val page = commitPage
        val ref = _ref.value
        commitsJob = viewModelScope.launch {
            safeCall { gitHub.commits(owner, name, ref, page) }.fold(
                onSuccess = { list ->
                    commitPage = page + 1
                    _commits.update {
                        it.copy(
                            items = it.items + list,
                            loading = false,
                            loadingMore = false,
                            loaded = true,
                            error = null,
                            endReached = list.size < 30,
                        )
                    }
                },
                onFailure = { e ->
                    _commits.update {
                        it.copy(loading = false, loadingMore = false, loaded = true, error = e.toUserMessage())
                    }
                },
            )
        }
    }
}

class FileViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val path: String,
    private val ref: String?,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<FileResult>>(UiState.Loading)
    val state: StateFlow<UiState<FileResult>> = _state.asStateFlow()

    /** Link to this file on github.com. */
    val webUrl: String = buildString {
        append("https://github.com/").append(owner).append('/').append(name)
        append("/blob/").append(ref ?: "HEAD").append('/')
        append(path.split('/').joinToString("/") { android.net.Uri.encode(it) })
    }

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            _state.value = safeCall { gitHub.file(owner, name, path, ref) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }
}

// ---------- Issue & pull request detail ----------

class IssueDetailViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val number: Int,
) : ViewModel() {
    private val _info = MutableStateFlow<UiState<GhIssue>>(UiState.Loading)
    val info: StateFlow<UiState<GhIssue>> = _info.asStateFlow()
    private val _comments = MutableStateFlow<UiState<List<GhComment>>>(UiState.Loading)
    val comments: StateFlow<UiState<List<GhComment>>> = _comments.asStateFlow()

    val webUrl = "https://github.com/$owner/$name/issues/$number"

    init { load() }

    fun load() {
        viewModelScope.launch {
            _info.value = UiState.Loading
            _info.value = safeCall { gitHub.issue(owner, name, number) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
        loadComments()
    }

    fun loadComments() {
        viewModelScope.launch {
            _comments.value = UiState.Loading
            _comments.value = safeCall { gitHub.comments(owner, name, number) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }
}

class PullDetailViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val number: Int,
) : ViewModel() {
    private val _info = MutableStateFlow<UiState<GhPull>>(UiState.Loading)
    val info: StateFlow<UiState<GhPull>> = _info.asStateFlow()
    private val _comments = MutableStateFlow<UiState<List<GhComment>>>(UiState.Loading)
    val comments: StateFlow<UiState<List<GhComment>>> = _comments.asStateFlow()
    private val _files = MutableStateFlow<UiState<List<GhPullFile>>>(UiState.Loading)
    val files: StateFlow<UiState<List<GhPullFile>>> = _files.asStateFlow()
    private var filesRequested = false

    val webUrl = "https://github.com/$owner/$name/pull/$number"

    init { load() }

    fun load() {
        viewModelScope.launch {
            _info.value = UiState.Loading
            _info.value = safeCall { gitHub.pull(owner, name, number) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
        loadComments()
    }

    fun loadComments() {
        viewModelScope.launch {
            _comments.value = UiState.Loading
            _comments.value = safeCall { gitHub.comments(owner, name, number) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun ensureFiles() {
        if (!filesRequested) loadFiles()
    }

    fun loadFiles() {
        filesRequested = true
        viewModelScope.launch {
            _files.value = UiState.Loading
            _files.value = safeCall { gitHub.pullFiles(owner, name, number) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { filesRequested = false; UiState.Error(it.toUserMessage()) },
            )
        }
    }
}
