package com.gitplay.app.ui

import com.gitplay.app.ui.components.ThreadChanges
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
import com.gitplay.app.data.model.GhJob
import com.gitplay.app.data.model.GhRef
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.data.model.GhActor
import com.gitplay.app.data.model.GhReactions
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.data.model.GhReview
import com.gitplay.app.data.model.GhWorkflow
import com.gitplay.app.notify.RunEvents
import com.gitplay.app.notify.isFinished
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlin.coroutines.cancellation.CancellationException
import com.gitplay.app.data.RUN_DELETE_LIMIT
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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

    /** null until GitHub tells us whether the signed-in user watches this repository. */
    private val _watching = MutableStateFlow<Boolean?>(null)
    val watching: StateFlow<Boolean?> = _watching.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _workflows = MutableStateFlow<UiState<List<GhWorkflow>>>(UiState.Loading)
    val workflows: StateFlow<UiState<List<GhWorkflow>>> = _workflows.asStateFlow()
    private var changeJob: Job? = null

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
    /** The release GitHub calls "Latest"; null when there is none. */
    private val _latestRelease = MutableStateFlow<Long?>(null)
    val latestRelease: StateFlow<Long?> = _latestRelease.asStateFlow()

    val releases = Pager<GhRelease>(viewModelScope, pageSize = 20) { page ->
        if (page == 1) _latestRelease.value = safeCall { gitHub.latestReleaseId(owner, name) }.getOrNull()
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
        gitHub.takeStartBranch(owner, name)?.let { _ref.value = it }
        prefs.markViewed("$owner/$name")
        loadInfo()
        loadLanguages()
        loadBranches()
        loadStarred()
        loadWatching()
        // Anything written from this app (a file, a comment, a merge …) refreshes what this screen shows.
        viewModelScope.launch {
            gitHub.writes.collect {
                changeJob?.cancel()
                changeJob = viewModelScope.launch {
                    delay(500)
                    onRemoteChange()
                }
            }
        }
        viewModelScope.launch {
            _contributors.value = safeCall { gitHub.contributors(owner, name) }.getOrDefault(emptyList())
        }
        open("")
        loadReadme()
        viewModelScope.launch {
            gitHub.deletedRuns.collect { id -> runs.update { list -> list.filterNot { it.id == id } } }
        }
        // The background watcher already fetched fresh copies of watched runs: patch the visible rows with them.
        viewModelScope.launch {
            RunEvents.updates.collect { u ->
                if (u.owner.equals(owner, true) && u.name.equals(name, true)) {
                    runs.update { list -> list.map { if (it.id == u.run.id) u.run else it } }
                }
            }
        }
    }

    /** What a clean-up of old runs is doing right now; null when none is running. */
    private val _cleanup = MutableStateFlow<String?>(null)
    val cleanup: StateFlow<String?> = _cleanup.asStateFlow()
    private var cleanupJob: Job? = null

    /** Deletes every run whose conclusion is one of [statuses]. Runs one at a time to stay within GitHub's limits. */
    fun deleteRuns(statuses: List<String>) {
        if (cleanupJob?.isActive == true) return
        cleanupJob = viewModelScope.launch {
            var done = 0
            try {
                _cleanup.value = "Finding runs…"
                val ids = statuses.flatMap { gitHub.runIdsWithStatus(owner, name, it) }.distinct().take(RUN_DELETE_LIMIT)
                for (id in ids) {
                    _cleanup.value = "Deleting ${done + 1} of ${ids.size}"
                    gitHub.deleteRun(owner, name, id)
                    done++
                }
                _messages.tryEmit(if (done == 0) "No runs like that to delete" else "Deleted ${runCount(done)}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.tryEmit("Stopped after ${runCount(done)}. ${e.toUserMessage()}")
            } finally {
                _cleanup.value = null
                if (done > 0) {
                    withContext(NonCancellable) { runCatching { gitHub.runsDeleted() } }
                    runs.reload()
                }
            }
        }
    }

    fun stopCleanup() {
        cleanupJob?.cancel()
    }

    private fun runCount(n: Int) = if (n == 1) "1 run" else "$n runs"

    /** Set when something was just started, so the list is watched closely until GitHub shows it. */
    private val _expectingRun = MutableStateFlow(false)
    val expectingRun: StateFlow<Boolean> = _expectingRun.asStateFlow()
    private var liveJob: Job? = null

    /** Brings the newest runs into the list without a spinner, however far the list has been scrolled. */
    fun refreshRunsLive() {
        if (liveJob?.isActive == true) return
        val state = runs.state.value
        if (!state.loaded) return runs.ensureLoaded()
        if (state.loading || state.refreshing) return
        liveJob = viewModelScope.launch {
            val fresh = safeCall { gitHub.runs(owner, name, 1) }.getOrNull()?.first ?: return@launch
            runs.update { old ->
                val byId = fresh.associateBy { it.id }
                val known = old.mapTo(HashSet()) { it.id }
                fresh.filterNot { it.id in known } + old.map { byId[it.id] ?: it }
            }
        }
    }

    fun fullName(): String = (_info.value as? UiState.Success)?.data?.fullName ?: "$owner/$name"

    /** The branch actually being shown (explicit selection, otherwise the default branch). */
    fun currentRef(): String? = _ref.value ?: (_info.value as? UiState.Success)?.data?.defaultBranch

    /** True when this repository belongs to the signed-in account (you can't fork your own). */
    private val _isOwner = MutableStateFlow(false)
    val isOwner: StateFlow<Boolean> = _isOwner.asStateFlow()

    fun loadInfo() {
        viewModelScope.launch {
            _info.value = UiState.Loading
            _info.value = safeCall { gitHub.repo(owner, name).also { _isOwner.value = it.owner.login.equals(gitHub.myLogin(), ignoreCase = true) } }.fold(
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

    // ----- Writing -----

    fun defaultBranch(): String = (_info.value as? UiState.Success)?.data?.defaultBranch ?: "main"

    private fun loadWatching() {
        viewModelScope.launch { _watching.value = safeCall { gitHub.isWatching(owner, name) }.getOrNull() }
    }

    private fun onRemoteChange() {
        cache.clear()
        open(_path.value)
        loadReadme()
        loadBranches()
        viewModelScope.launch { safeCall { gitHub.repo(owner, name) }.onSuccess { _info.value = UiState.Success(it) } }
        if (commits.state.value.loaded) commits.refresh()
        if (releases.state.value.loaded) releases.reload()
        if (issues.state.value.loaded) issues.refresh()
        if (pulls.state.value.loaded) pulls.refresh()
    }

    /** Fetches this screen again, staying on the same folder, branch and tab. */
    fun refreshHere() {
        if (_info.value is UiState.Error) loadInfo()
        onRemoteChange()
        loadLanguages()
        loadStarred()
        loadWatching()
        if (runs.state.value.loaded) runs.reload()
        _messages.tryEmit("Refreshing…")
    }

    fun toggleWatch() {
        val current = _watching.value ?: return
        _watching.value = !current
        viewModelScope.launch {
            safeCall { gitHub.setWatching(owner, name, !current) }.fold(
                onSuccess = { _messages.tryEmit(if (!current) "You’re now watching $owner/$name" else "You stopped watching") },
                onFailure = {
                    _watching.value = current
                    _messages.tryEmit("Couldn’t update watching. ${it.toUserMessage()}")
                },
            )
        }
    }

    suspend fun artifacts() = com.gitplay.app.data.safeCall { gitHub.artifacts(owner, name) }

    fun setCustomLicense(text: String) {
        viewModelScope.launch {
            safeCall { gitHub.setCustomLicense(owner, name, text, defaultBranch()) }.fold(
                onSuccess = { _messages.tryEmit("License updated") },
                onFailure = { _messages.tryEmit("Couldn’t change the license. ${it.toUserMessage()}") },
            )
        }
    }

    fun changeLicense(key: String?) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.changeLicense(owner, name, key, defaultBranch(), owner) }.fold(
                onSuccess = {
                    _messages.tryEmit(if (key == null) "License removed" else "License updated")
                    onRemoteChange()
                },
                onFailure = { _messages.tryEmit("Couldn’t change the license. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    /** Fork (or reuse your fork) and make a branch to work on. */
    suspend fun prepareFork(branch: String) = safeCall { gitHub.prepareFork(owner, name, branch) }

    fun fork(onDone: (GhRepo) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.fork(owner, name) }.fold(
                onSuccess = {
                    _messages.tryEmit("Forked to ${it.fullName}")
                    onDone(it)
                },
                onFailure = { _messages.tryEmit("Couldn’t fork. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun createBranch(newName: String, from: String, onDone: () -> Unit) {
        val branch = newName.trim()
        if (_busy.value || branch.isEmpty()) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.createBranch(owner, name, branch, from) }.fold(
                onSuccess = {
                    loadBranches()
                    selectBranch(branch)
                    _messages.tryEmit("Branch $branch created")
                    onDone()
                },
                onFailure = { _messages.tryEmit("Couldn’t create the branch. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    /**
     * Renames or moves the open folder. Opens it again under its new path when done; with [newBranch] the commit goes
     * to that new branch and GitPlay switches to it.
     */
    fun renameFolder(from: String, to: String, message: String, newBranch: String?, onDone: () -> Unit) {
        if (_busy.value) return
        val base = currentRef() ?: defaultBranch()
        val target = to.trim().trim('/')
        val branch = newBranch?.trim()?.ifEmpty { null }
        _busy.value = true
        viewModelScope.launch {
            safeCall {
                gitHub.renameFolder(owner, name, base, from, target, message.ifBlank { "Rename $from to $target" }, branch)
            }.fold(
                onSuccess = { count ->
                    cache.clear()
                    if (branch != null) {
                        loadBranches()
                        selectBranch(branch)
                    }
                    open(target)
                    loadReadme()
                    if (commits.state.value.loaded) commits.refresh()
                    _messages.tryEmit(
                        (if (count == 1) "Moved 1 file" else "Moved $count files") + (if (branch != null) " on new branch $branch" else "")
                    )
                    onDone()
                },
                onFailure = { _messages.tryEmit("Couldn’t rename the folder. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun deleteBranch(branch: String) {
        viewModelScope.launch {
            safeCall { gitHub.deleteBranch(owner, name, branch) }.fold(
                onSuccess = {
                    if (currentRef() == branch) selectBranch(defaultBranch())
                    loadBranches()
                    _messages.tryEmit("Deleted branch $branch")
                },
                onFailure = { _messages.tryEmit("Couldn’t delete the branch. ${it.toUserMessage()}") },
            )
        }
    }

    fun loadWorkflows() {
        viewModelScope.launch {
            _workflows.value = UiState.Loading
            _workflows.value = safeCall { gitHub.workflows(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun runWorkflow(workflow: GhWorkflow, branch: String, onDone: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.dispatchWorkflow(owner, name, workflow.id, branch) }.fold(
                onSuccess = {
                    _messages.tryEmit("Started “${workflow.name}” on $branch")
                    onDone()
                    // GitHub needs a moment to create the run, so look a few times.
                    _expectingRun.value = true
                    viewModelScope.launch {
                        repeat(6) {
                            delay(2500)
                            refreshRunsLive()
                        }
                        _expectingRun.value = false
                    }
                },
                onFailure = { _messages.tryEmit("Couldn’t start the workflow. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun createRelease(
        tag: String, target: String?, title: String, notes: String,
        draft: Boolean, prerelease: Boolean, generateNotes: Boolean,
        onDone: (GhRelease) -> Unit, onError: (String) -> Unit,
        message: String? = null,
    ) {
        if (_busy.value || tag.isBlank()) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.createRelease(owner, name, tag, target, title, notes, draft, prerelease, generateNotes) }.fold(
                onSuccess = {
                    onDone(it)
                    _messages.tryEmit(message ?: if (draft) "Draft release saved" else "Release ${it.tagName} published")
                },
                onFailure = { onError(it.toUserMessage()) },
            )
            _busy.value = false
        }
    }

    /** Edit, publish, unpublish and "set as latest" are all one PATCH. */
    fun changeRelease(id: Long, changes: JsonObject, done: String, onDone: () -> Unit = {}, onError: ((String) -> Unit)? = null) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.updateRelease(owner, name, id, changes) }.fold(
                onSuccess = {
                    onDone()
                    _messages.tryEmit(done)
                },
                onFailure = { onError?.invoke(it.toUserMessage()) ?: _messages.tryEmit(it.toUserMessage()) },
            )
            _busy.value = false
        }
    }

    fun deleteRelease(release: GhRelease, alsoTag: Boolean = false) {
        viewModelScope.launch {
            safeCall { gitHub.deleteRelease(owner, name, release.id) }.fold(
                onSuccess = {
                    releases.update { list -> list.filter { it.id != release.id } }
                    val tagFailed = alsoTag && safeCall { gitHub.deleteTag(owner, name, release.tagName) }.isFailure
                    _messages.tryEmit(if (tagFailed) "Release deleted, but the tag couldn’t be removed" else "Release deleted")
                },
                onFailure = { _messages.tryEmit("Couldn’t delete the release. ${it.toUserMessage()}") },
            )
        }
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
    val refName: String? get() = ref

    suspend fun bytes() = com.gitplay.app.data.safeCall { gitHub.rawBytes(owner, name, path, ref) }

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    private fun change(block: suspend () -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
        if (_working.value) return
        _working.value = true
        viewModelScope.launch {
            safeCall { block() }.fold(onSuccess = { onDone() }, onFailure = { onError(it.toUserMessage()) })
            _working.value = false
        }
    }

    suspend fun blame() = com.gitplay.app.data.safeCall { gitHub.blame(owner, name, ref, path) }

    fun restore(sha: String, onDone: () -> Unit, onError: (String) -> Unit) =
        change({ gitHub.restoreVersion(owner, name, path, ref, sha) }, { load(); history.refresh(); onDone() }, onError)

    fun replace(bytes: ByteArray, message: String, onDone: () -> Unit, onError: (String) -> Unit) =
        change({ gitHub.replaceFile(owner, name, path, ref, bytes, message) }, { load(); onDone() }, onError)

    fun relocate(newPath: String, keep: Boolean, onDone: () -> Unit, onError: (String) -> Unit) =
        change({ gitHub.relocateFile(owner, name, path, ref, newPath, keep) }, onDone, onError)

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

    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting.asStateFlow()

    /** Whether you may edit or delete this file. False until known, and always false on repositories that aren't yours to change. */
    private val _canWrite = MutableStateFlow(false)
    val canWrite: StateFlow<Boolean> = _canWrite.asStateFlow()

    init {
        load()
        viewModelScope.launch { _canWrite.value = gitHub.canWrite(owner, name) }
    }

    /** Deletes this file with a commit on the branch being viewed (the default branch when none was chosen). */
    fun delete(message: String, onDone: () -> Unit, onError: (String) -> Unit) {
        if (_deleting.value) return
        _deleting.value = true
        viewModelScope.launch {
            safeCall {
                val info = gitHub.fileInfo(owner, name, path, ref)
                val bytes = gitHub.rawBytes(owner, name, path, ref)
                val kept = gitHub.trash?.add(
                    com.gitplay.app.data.TrashItem(
                        kind = com.gitplay.app.data.TrashKind.FILE, title = "$path in $owner/$name", account = gitHub.account(),
                        owner = owner, repo = name, branch = ref.orEmpty(), path = path,
                    ),
                    listOf(bytes),
                )
                try {
                    gitHub.removeFile(owner, name, path, message.trim().ifBlank { "Delete $path" }, info.sha, ref)
                } catch (e: Exception) {
                    kept?.let { gitHub.trash?.remove(it.id) }
                    throw e
                }
            }.fold(
                onSuccess = { onDone() },
                onFailure = { onError(it.toUserMessage()) },
            )
            _deleting.value = false
        }
    }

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

// ---------- Workflow run detail ----------

class RunViewModel(
    private val gitHub: GitHubRepository,
    val owner: String,
    val name: String,
    val runId: Long,
) : ViewModel() {
    private val _run = MutableStateFlow<UiState<GhRun>>(UiState.Loading)
    val run: StateFlow<UiState<GhRun>> = _run.asStateFlow()
    private val _jobs = MutableStateFlow<UiState<List<GhJob>>>(UiState.Loading)
    val jobs: StateFlow<UiState<List<GhJob>>> = _jobs.asStateFlow()
    private val _artifacts = MutableStateFlow<List<com.gitplay.app.data.model.GhArtifact>>(emptyList())
    val artifacts: StateFlow<List<com.gitplay.app.data.model.GhArtifact>> = _artifacts.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    /** Re-running or cancelling a run needs write access; everyone else only watches. */
    private val _canWrite = MutableStateFlow(false)
    val canWrite: StateFlow<Boolean> = _canWrite.asStateFlow()

    init {
        load()
        viewModelScope.launch { _canWrite.value = gitHub.canWrite(owner, name) }
        viewModelScope.launch {
            RunEvents.updates.collect { u ->
                if (u.run.id == runId && u.owner.equals(owner, true) && u.name.equals(name, true)) {
                    val wasFinished = (_run.value as? UiState.Success)?.data?.isFinished == true
                    _run.value = UiState.Success(u.run)
                    if (u.run.isFinished && !wasFinished) loadJobs(fresh = true, quiet = true)
                }
            }
        }
    }

    private var staleAttempt = 0
    private var staleUntil = 0L

    fun load() {
        loadRun(quiet = false, fresh = false)
        loadJobs(fresh = false, quiet = false)
    }

    fun rerun(failedOnly: Boolean) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.rerunRun(owner, name, runId, failedOnly) }.fold(
                onSuccess = {
                    _messages.tryEmit(if (failedOnly) "Re-running the failed jobs" else "Re-running all jobs")
                    // Show it as queued right away; GitHub takes a few seconds to say so itself.
                    (_run.value as? UiState.Success)?.data?.let { old ->
                        val queued = old.copy(status = "queued", conclusion = null, runAttempt = old.runAttempt + 1)
                        staleAttempt = old.runAttempt
                        staleUntil = System.currentTimeMillis() + 30_000
                        _run.value = UiState.Success(queued)
                        com.gitplay.app.notify.RunEvents.publish(com.gitplay.app.notify.RunUpdate(owner, name, queued))
                    }
                    delay(2000)
                    refreshQuietly()
                },
                onFailure = { _messages.tryEmit("Couldn’t re-run. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun delete(onDone: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.deleteRun(owner, name, runId) }.fold(
                onSuccess = {
                    safeCall { gitHub.runsDeleted() }
                    onDone()
                },
                onFailure = { _messages.tryEmit("Couldn’t delete the run. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun cancel() {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.cancelRun(owner, name, runId) }.fold(
                onSuccess = {
                    _messages.tryEmit("Cancelling the run")
                    delay(2000)
                    refreshQuietly()
                },
                onFailure = { _messages.tryEmit("Couldn’t cancel. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    /** Used while the run is in progress and the screen is visible. Keeps what is on screen if the request fails. */
    fun refreshQuietly() {
        loadRun(quiet = true, fresh = true)
        loadJobs(fresh = true, quiet = true)
    }

    private fun loadRun(quiet: Boolean, fresh: Boolean) {
        viewModelScope.launch {
            if (!quiet) _run.value = UiState.Loading
            safeCall { gitHub.run(owner, name, runId, fresh) }.fold(
                onSuccess = { // An answer from before the re-run would flip the page back to the old result.
                    if (it.runAttempt <= staleAttempt && System.currentTimeMillis() < staleUntil) return@fold
                    if (it.runAttempt > staleAttempt) staleAttempt = 0
                    _run.value = UiState.Success(it) },
                onFailure = { if (!quiet) _run.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    private fun loadJobs(fresh: Boolean, quiet: Boolean) {
        viewModelScope.launch {
            safeCall { gitHub.runArtifacts(owner, name, runId) }.onSuccess { _artifacts.value = it }
        }
        viewModelScope.launch {
            if (!quiet) _jobs.value = UiState.Loading
            safeCall { gitHub.runJobs(owner, name, runId, fresh) }.fold(
                onSuccess = { _jobs.value = UiState.Success(it) },
                onFailure = { if (!quiet) _jobs.value = UiState.Error(it.toUserMessage()) },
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
    private val _repo = MutableStateFlow<GhRepo?>(null)
    val repo: StateFlow<GhRepo?> = _repo.asStateFlow()
    private val _reviews = MutableStateFlow<List<GhReview>>(emptyList())
    val reviews: StateFlow<List<GhReview>> = _reviews.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _labels = MutableStateFlow<UiState<List<GhLabel>>>(UiState.Loading)
    val labels: StateFlow<UiState<List<GhLabel>>> = _labels.asStateFlow()
    private val _assignable = MutableStateFlow<UiState<List<GhActor>>>(UiState.Loading)
    val assignable: StateFlow<UiState<List<GhActor>>> = _assignable.asStateFlow()

    /** Whether the pull request's branch still exists; null when that doesn't matter here or isn't known. */
    private val _headExists = MutableStateFlow<Boolean?>(null)
    val headExists: StateFlow<Boolean?> = _headExists.asStateFlow()

    val comments = Pager<GhComment>(viewModelScope) { page ->
        gitHub.comments(owner, name, number, page) to null
    }
    val files = Pager<GhFileChange>(viewModelScope, pageSize = 100) { page ->
        gitHub.pullFiles(owner, name, number, page) to null
    }

    init {
        load()
        comments.ensureLoaded()
        viewModelScope.launch {
            _repo.value = safeCall { gitHub.repo(owner, name) }.getOrNull()
            if (_pull.value != null) checkHead()
        }
    }

    fun load() {
        viewModelScope.launch {
            _issue.value = UiState.Loading
            val result = safeCall { gitHub.issue(owner, name, number) }
            result.fold(
                onSuccess = { _issue.value = UiState.Success(ThreadChanges.apply(it)) },
                onFailure = { _issue.value = UiState.Error(it.toUserMessage()) },
            )
            val issue = result.getOrNull()
            if (issue != null && issue.isPull) loadPull()
        }
    }

    /** Auto refresh: re-read the thread and its newest comments without showing a spinner. Failures are ignored. */
    fun refreshQuietly() {
        if (_busy.value || _sending.value) return
        viewModelScope.launch {
            val fresh = safeCall { gitHub.issue(owner, name, number) }.getOrNull()?.let { ThreadChanges.apply(it) } ?: return@launch
            if ((_issue.value as? UiState.Success)?.data != fresh) _issue.value = UiState.Success(fresh)
            if (fresh.isPull) {
                safeCall { gitHub.pull(owner, name, number) }.getOrNull()?.let { val p = settled(it, fresh.htmlUrl); if (_pull.value != p) _pull.value = p }
                safeCall { gitHub.reviews(owner, name, number) }.getOrNull()?.let { if (_reviews.value != it) _reviews.value = it }
            }
            comments.quietReload()
        }
    }

    /** A pull request you have just merged stays merged, even if GitHub's next answer is a moment behind. */
    private fun settled(pull: GhPull, url: String): GhPull =
        if (ThreadChanges.isMerged(url)) pull.copy(merged = true, state = "closed") else pull

    /** The source branch of a closed or merged pull request, when it belongs to this repository. */
    private fun tidyableHead(): GhRef? {
        val pull = _pull.value ?: return null
        if (pull.state != "closed" && !pull.isMerged) return null
        val head = pull.head ?: return null
        if (!head.repo?.fullName.equals("$owner/$name", ignoreCase = true)) return null
        if (head.ref == _repo.value?.defaultBranch || head.ref == pull.base?.ref) return null
        return head
    }

    private suspend fun checkHead() {
        val head = tidyableHead()
        _headExists.value = head?.let { safeCall { gitHub.branchExists(owner, name, it.ref) }.getOrNull() }
    }

    fun restoreHead() {
        val head = tidyableHead() ?: return
        val sha = head.sha ?: return
        launchWrite("Couldn’t restore the branch.", { gitHub.restoreBranch(owner, name, head.ref, sha) }) {
            _headExists.value = true
            _messages.tryEmit("Restored ${head.ref}")
        }
    }

    fun deleteHead() {
        val head = tidyableHead() ?: return
        launchWrite("Couldn’t delete the branch.", { gitHub.deleteBranch(owner, name, head.ref) }) {
            _headExists.value = false
            _messages.tryEmit("Deleted ${head.ref}")
        }
    }

    fun revert(onDone: (Int) -> Unit) {
        val id = _pull.value?.nodeId ?: return
        launchWrite("Couldn’t revert.", { gitHub.revertPull(id) }) { onDone(it) }
    }

    private suspend fun loadPull() {
        val url = (_issue.value as? UiState.Success)?.data?.htmlUrl.orEmpty()
        _pull.value = safeCall { gitHub.pull(owner, name, number) }.getOrNull()?.let { settled(it, url) }
        _reviews.value = safeCall { gitHub.reviews(owner, name, number) }.getOrDefault(emptyList())
        checkHead()
    }

    // ----- Writing -----

    private fun <T> launchWrite(failure: String, block: suspend () -> T, onSuccess: (T) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall(block).fold(
                onSuccess = { onSuccess(it) },
                onFailure = { _messages.tryEmit("$failure ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }

    fun loadLabels() {
        if (_labels.value is UiState.Success) return
        viewModelScope.launch {
            _labels.value = UiState.Loading
            _labels.value = safeCall { gitHub.labels(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun loadAssignable() {
        if (_assignable.value is UiState.Success) return
        viewModelScope.launch {
            _assignable.value = UiState.Loading
            _assignable.value = safeCall { gitHub.assignableUsers(owner, name) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun edit(title: String, body: String, labels: List<String>, assignees: List<String>, onDone: () -> Unit) {
        if (title.isBlank()) return
        launchWrite("Couldn’t save the changes.", { gitHub.updateIssue(owner, name, number, title, body, labels, assignees) }) {
            _issue.value = UiState.Success(it)
            _messages.tryEmit("Saved")
            onDone()
        }
    }

    fun closeAsNotPlanned() {
        launchWrite("Couldn’t close it.", { gitHub.closeIssue(owner, name, number, notPlanned = true) }) {
            ThreadChanges.opened(it.htmlUrl, false)
            _issue.value = UiState.Success(it)
        }
    }

    fun merge(method: String, title: String, message: String, deleteBranch: Boolean, onDone: () -> Unit) {
        val head = _pull.value?.head
        val defaultBranch = _repo.value?.defaultBranch
        launchWrite(
            "Couldn’t merge.",
            {
                val result = gitHub.mergePull(owner, name, number, method, title.ifBlank { null }, message.ifBlank { null })
                if (!result.merged) throw IllegalStateException(result.message ?: "GitHub didn’t merge this pull request.")
            },
        ) {
            // Show it as merged straight away, here and in every list.
            (_issue.value as? UiState.Success)?.data?.let { old ->
                ThreadChanges.merged(old.htmlUrl)
                _issue.value = UiState.Success(ThreadChanges.apply(old))
            }
            _pull.value = _pull.value?.copy(merged = true, state = "closed")
            _messages.tryEmit("Pull request merged")
            onDone()
            viewModelScope.launch {
                // Tidy up the source branch when it lives in this repository and isn't the default branch.
                val sameRepo = head?.repo?.fullName.equals("$owner/$name", ignoreCase = true)
                if (deleteBranch && sameRepo && head?.ref != null && head.ref != defaultBranch) {
                    safeCall { gitHub.deleteBranch(owner, name, head.ref) }
                }
                checkHead()
                delay(1500)
                refreshQuietly()
                if (files.state.value.loaded) files.refresh()
            }
        }
    }

    fun updateBranch() {
        launchWrite("Couldn’t update the branch.", { gitHub.updatePullBranch(owner, name, number) }) {
            _messages.tryEmit("Branch update started. It can take a moment.")
            viewModelScope.launch {
                delay(2500)
                loadPull()
            }
        }
    }

    /**
     * Marks the pull request ready for review, or turns it back into a draft when [draft] is true.
     * The screen switches at once and goes back if GitHub refuses.
     */
    fun setDraft(draft: Boolean) {
        if (_busy.value) return
        val before = (_issue.value as? UiState.Success)?.data ?: return
        val pullBefore = _pull.value
        _busy.value = true
        _issue.value = UiState.Success(before.copy(draft = draft))
        _pull.value = pullBefore?.copy(draft = draft)
        viewModelScope.launch {
            val result = safeCall {
                val id = pullBefore?.nodeId?.takeIf { it.isNotBlank() }
                    ?: gitHub.pull(owner, name, number).nodeId?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("GitHub didn’t send this pull request’s id.")
                gitHub.setPullDraft(id, draft)
            }
            result.fold(
                onSuccess = {
                    _messages.tryEmit(if (draft) "Converted to draft" else "Ready for review")
                    // Merge status is worked out again by GitHub, so read it once more after a moment.
                    delay(1500)
                    loadPull()
                    safeCall { gitHub.issue(owner, name, number) }.getOrNull()?.let { _issue.value = UiState.Success(it) }
                },
                onFailure = {
                    _issue.value = UiState.Success(before)
                    _pull.value = pullBefore
                    _messages.tryEmit(
                        (if (draft) "Couldn’t convert to draft. " else "Couldn’t mark it ready. ") + it.toUserMessage(),
                    )
                },
            )
            _busy.value = false
        }
    }

    fun review(event: String, body: String, onDone: () -> Unit) {
        launchWrite("Couldn’t submit the review.", { gitHub.submitReview(owner, name, number, event, body.trim()) }) {
            _reviews.value = _reviews.value + it
            _messages.tryEmit(
                when (event) {
                    "APPROVE" -> "Approved"
                    "REQUEST_CHANGES" -> "Changes requested"
                    else -> "Review submitted"
                }
            )
            onDone()
        }
    }

    fun editComment(id: Long, text: String, onDone: () -> Unit) {
        if (text.isBlank()) return
        launchWrite("Couldn’t edit the comment.", { gitHub.editComment(owner, name, id, text.trim()) }) { updated ->
            comments.update { list -> list.map { if (it.id == id) updated else it } }
            onDone()
        }
    }

    fun deleteComment(id: Long) {
        launchWrite("Couldn’t delete the comment.", { gitHub.deleteComment(owner, name, id) }) {
            comments.update { list -> list.filter { it.id != id } }
            _messages.tryEmit("Comment deleted")
        }
    }

    /** Adds or removes the signed-in user's reaction. [commentId] null means the issue / pull request itself. */
    fun react(commentId: Long?, content: String, me: String) {
        viewModelScope.launch {
            val target = if (commentId == null) "$number" else "comments/$commentId"
            safeCall { gitHub.toggleReaction(owner, name, target, content, me) }.fold(
                onSuccess = { added ->
                    val delta = if (added) 1 else -1
                    if (commentId == null) {
                        (_issue.value as? UiState.Success)?.data?.let { i ->
                            _issue.value = UiState.Success(i.copy(reactions = (i.reactions ?: GhReactions()).adjusted(content, delta)))
                        }
                    } else {
                        comments.update { list ->
                            list.map { c ->
                                if (c.id == commentId) c.copy(reactions = (c.reactions ?: GhReactions()).adjusted(content, delta)) else c
                            }
                        }
                    }
                },
                onFailure = { _messages.tryEmit("Couldn’t react. ${it.toUserMessage()}") },
            )
        }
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
                    ThreadChanges.opened(it.htmlUrl, it.isOpen)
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

    /** Text of files that matched, for showing line numbers. A null value means it couldn't be read. */
    private val _sources = MutableStateFlow<Map<String, FileResult?>>(emptyMap())
    val sources: StateFlow<Map<String, FileResult?>> = _sources.asStateFlow()
    private val requested = HashSet<String>()
    private val fetchSlots = Semaphore(3)

    /** Called for results as they scroll into view. Search only covers the default branch, so no ref. */
    fun loadSource(path: String) {
        if (!requested.add(path)) return
        viewModelScope.launch {
            val file = fetchSlots.withPermit { safeCall { gitHub.file(owner, name, path) }.getOrNull() }
            if (file == null) requested.remove(path) // try again the next time it scrolls into view
            _sources.value = _sources.value + (path to file)
        }
    }

    init {
        loadPaths()
        // A file may have been edited or deleted since it was read, so read again.
        viewModelScope.launch {
            gitHub.writes.collect {
                requested.clear()
                _sources.value = emptyMap()
            }
        }
    }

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
