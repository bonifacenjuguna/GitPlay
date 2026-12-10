package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCodeItem
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhCommitFull
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhContributor
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------- Repository detail ----------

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
    private val _contributors = MutableStateFlow<List<GhContributor>>(emptyList())
    val contributors: StateFlow<List<GhContributor>> = _contributors.asStateFlow()

    /** null until GitHub tells us whether the signed-in user starred this repository. */
    private val _starred = MutableStateFlow<Boolean?>(null)
    val starred: StateFlow<Boolean?> = _starred.asStateFlow()
    private val _starDelta = MutableStateFlow(0)
    val starDelta: StateFlow<Int> = _starDelta.asStateFlow()

    private val _issueOpen = MutableStateFlow(true)
    val issueOpen: StateFlow<Boolean> = _issueOpen.asStateFlow()
    private val _pullOpen = MutableStateFlow(true)
    val pullOpen: StateFlow<Boolean> = _pullOpen.asStateFlow()
    private val _creating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = _creating.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val commits = Pager<GhCommit>(viewModelScope) { page ->
        gitHub.commits(owner, name, _ref.value, null, page) to null
    }
    val issues = Pager<GhIssue>(viewModelScope) { page ->
        val state = if (_issueOpen.value) "open" else "closed"
        val (list, total) = gitHub.searchIssues("repo:$owner/$name is:issue is:$state", page)
        list to total
    }
    val pulls = Pager<GhIssue>(viewModelScope) { page ->
        val state = if (_pullOpen.value) "open" else "closed"
        val (list, total) = gitHub.searchIssues("repo:$owner/$name is:pr is:$state", page)
        list to total
    }
    val releases = Pager<GhRelease>(viewModelScope, pageSize = 20) { page ->
        gitHub.releases(owner, name, page) to null
    }
    val runs = Pager<GhRun>(viewModelScope, pageSize = 20) { page ->
        val (list, total) = gitHub.runs(owner, name, page)
        list to total
    }

    private val cache = mutableMapOf<String, List<GhContent>>()
    private var contentsJob: Job? = null
    private var readmeJob: Job? = null

    init {
        prefs.markViewed("$owner/$name")
        loadInfo()
        loadLanguages()
        loadBranches()
        loadStarred()
        viewModelScope.launch {
            _contributors.value = safeCall { gitHub.contributors(owner, name) }.getOrDefault(emptyList())
        }
        open("")
        loadReadme()
    }

    fun fullName(): String = (_info.value as? UiState.Success)?.data?.fullName ?: "$owner/$name"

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

    private fun loadStarred() {
        viewModelScope.launch {
            _starred.value = safeCall { gitHub.isStarred(owner, name) }.getOrNull()
        }
    }

    fun toggleStar() {
        val current = _starred.value ?: return
        val target = !current
        _starred.value = target
        _starDelta.update { it + if (target) 1 else -1 }
        viewModelScope.launch {
            safeCall { gitHub.setStarred(owner, name, target) }.onFailure {
                _starred.value = current
                _starDelta.update { d -> d + if (target) -1 else 1 }
                _messages.tryEmit("Couldn’t update the star. ${it.toUserMessage()}")
            }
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
        if (commits.state.value.loaded) commits.refresh()
    }

    fun setIssueOpen(open: Boolean) {
        _issueOpen.value = open
        issues.refresh()
    }

    fun setPullOpen(open: Boolean) {
        _pullOpen.value = open
        pulls.refresh()
    }

    fun createIssue(title: String, body: String, onDone: () -> Unit) {
        if (_creating.value || title.isBlank()) return
        _creating.value = true
        viewModelScope.launch {
            safeCall { gitHub.createIssue(owner, name, title.trim(), body.trim()) }.fold(
                onSuccess = {
                    _issueOpen.value = true
                    issues.refresh()
                    _messages.tryEmit("Issue #${it.number} created")
                    onDone()
                },
                onFailure = { _messages.tryEmit("Couldn’t create the issue. ${it.toUserMessage()}") },
            )
            _creating.value = false
        }
    }
}

// ---------- File viewer ----------

class FileViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val path: String,
    private val ref: String?,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<FileResult>>(UiState.Loading)
    val state: StateFlow<UiState<FileResult>> = _state.asStateFlow()

    /** Commits that touched this file. */
    val history = Pager<GhCommit>(viewModelScope) { page ->
        gitHub.commits(owner, name, ref, path, page) to null
    }

    val repoOwner: String get() = owner
    val repoName: String get() = name

    /** Link to this file on github.com. */
    val webUrl: String = buildString {
        append("https://github.com/").append(owner).append('/').append(name)
        append("/blob/").append(ref ?: "HEAD").append('/')
        append(path.split('/').joinToString("/") { android.net.Uri.encode(it) })
    }

    /** Raw base used to resolve images inside a rendered Markdown file. */
    val rawBase: String = buildString {
        append("https://raw.githubusercontent.com/").append(owner).append('/').append(name)
        append('/').append(ref ?: "HEAD").append('/')
        val dir = path.substringBeforeLast('/', "")
        if (dir.isNotEmpty()) append(dir.split('/').joinToString("/") { android.net.Uri.encode(it) }).append('/')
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

// ---------- Commit detail ----------

class CommitViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val sha: String,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<GhCommitFull>>(UiState.Loading)
    val state: StateFlow<UiState<GhCommitFull>> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.value = UiState.Loading
            _state.value = safeCall { gitHub.commit(owner, name, sha) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }
}

// ---------- Issue / pull request detail ----------

class ThreadViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    val number: Int,
) : ViewModel() {
    private val _issue = MutableStateFlow<UiState<GhIssue>>(UiState.Loading)
    val issue: StateFlow<UiState<GhIssue>> = _issue.asStateFlow()
    private val _pull = MutableStateFlow<GhPull?>(null)
    val pull: StateFlow<GhPull?> = _pull.asStateFlow()
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val comments = Pager<GhComment>(viewModelScope) { page ->
        gitHub.comments(owner, name, number, page) to null
    }
    val files = Pager<GhFileChange>(viewModelScope, pageSize = 100) { page ->
        gitHub.pullFiles(owner, name, number, page) to null
    }

    init {
        load()
        comments.ensureLoaded()
    }

    fun load() {
        viewModelScope.launch {
            _issue.value = UiState.Loading
            val result = safeCall { gitHub.issue(owner, name, number) }
            result.fold(
                onSuccess = { _issue.value = UiState.Success(it) },
                onFailure = { _issue.value = UiState.Error(it.toUserMessage()) },
            )
            val issue = result.getOrNull()
            if (issue != null && issue.isPull) loadPull()
        }
    }

    private suspend fun loadPull() {
        _pull.value = safeCall { gitHub.pull(owner, name, number) }.getOrNull()
    }

    fun reloadAll() {
        load()
        comments.refresh()
        if (files.state.value.loaded) files.refresh()
    }

    fun comment(text: String, onSent: () -> Unit) {
        if (_sending.value || text.isBlank()) return
        _sending.value = true
        viewModelScope.launch {
            safeCall { gitHub.postComment(owner, name, number, text.trim()) }.fold(
                onSuccess = { created ->
                    if (comments.state.value.endReached) comments.update { it + created } else comments.refresh()
                    onSent()
                },
                onFailure = { _messages.tryEmit("Couldn’t post the comment. ${it.toUserMessage()}") },
            )
            _sending.value = false
        }
    }

    fun toggleOpen() {
        val current = (_issue.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            safeCall { gitHub.setIssueOpen(owner, name, number, !current.isOpen) }.fold(
                onSuccess = {
                    _issue.value = UiState.Success(it)
                    if (it.isPull) loadPull()
                },
                onFailure = { _messages.tryEmit("Couldn’t change the state. ${it.toUserMessage()}") },
            )
        }
    }
}

// ---------- Find in repository ----------

enum class RepoSearchMode(val label: String) { FILES("Files"), CODE("Code") }
enum class CodeScope(val label: String) { CONTENTS("Contents"), NAMES("File names") }

class RepoSearchViewModel(
    private val gitHub: GitHubRepository,
    private val owner: String,
    private val name: String,
    private val ref: String?,
) : ViewModel() {
    private val _mode = MutableStateFlow(RepoSearchMode.FILES)
    val mode: StateFlow<RepoSearchMode> = _mode.asStateFlow()
    private val _scope = MutableStateFlow(CodeScope.CONTENTS)
    val scope: StateFlow<CodeScope> = _scope.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _paths = MutableStateFlow<UiState<List<String>>>(UiState.Loading)
    val paths: StateFlow<UiState<List<String>>> = _paths.asStateFlow()
    private var job: Job? = null

    val code = Pager<GhCodeItem>(viewModelScope) { page ->
        val where = if (_scope.value == CodeScope.NAMES) "in:path" else "in:file"
        val (items, total) = gitHub.searchCode("${_query.value.trim()} $where repo:$owner/$name", page)
        items to total
    }

    init { loadPaths() }

    fun loadPaths() {
        viewModelScope.launch {
            _paths.value = UiState.Loading
            _paths.value = safeCall { gitHub.filePaths(owner, name, ref) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun setMode(mode: RepoSearchMode) {
        _mode.value = mode
        if (mode == RepoSearchMode.CODE) runCode(debounce = false)
    }

    fun setScope(scope: CodeScope) {
        _scope.value = scope
        runCode(debounce = false)
    }

    fun setQuery(query: String) {
        _query.value = query
        if (_mode.value == RepoSearchMode.CODE) runCode(debounce = true)
    }

    private fun runCode(debounce: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            if (_query.value.isBlank()) {
                code.reset()
                return@launch
            }
            // Code search is limited to 10 requests a minute, so wait for the user to stop typing.
            if (debounce) delay(800)
            code.refresh()
        }
    }
}
