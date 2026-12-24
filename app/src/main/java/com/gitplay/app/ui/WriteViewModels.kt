package com.gitplay.app.ui

import com.gitplay.app.data.RefName
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCompare
import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRepoParent
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.editor.EditorDrafts
import com.gitplay.app.ui.editor.TextBuffer
import com.gitplay.app.ui.editor.normalizeNewlines
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

// =====================================================================
// Shared: where a change gets committed
// =====================================================================

/** The "commit message + commit to this branch / open a new branch" part shared by the editor and upload screens. */
data class CommitForm(
    val message: String = "",
    /** Optional longer text; GitHub shows it under the title as the commit's body. */
    val description: String = "",
    val newBranch: Boolean = false,
    val branchName: String = "",
    val openPr: Boolean = true,
    /** A Git tag to put on the new commit, for example v1.2.0. Blank for none. */
    val tag: String = "",
)

/** The title, then a blank line and the description when there is one: the shape Git uses for a commit body. */
fun CommitForm.fullMessage(fallback: String): String {
    val title = message.trim().ifBlank { fallback }
    val body = description.trim()
    return if (body.isEmpty()) title else "$title\n\n$body"
}

fun suggestBranchName(prefix: String): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    val suffix = (1..5).map { chars.random() }.joinToString("")
    return "gitplay/$prefix-$suffix"
}

// =====================================================================
// File editor: create, edit, rename
// =====================================================================

data class EditorForm(
    val path: String = "",
    val text: String = "",
    val commit: CommitForm = CommitForm(),
)

sealed interface EditorEvent {
    /** [branch] is where the commit landed; [openPr] asks the screen to continue to a pull request. */
    data class Saved(val branch: String, val openPr: Boolean, val path: String) : EditorEvent
}

class FileEditorViewModel(
    private val gitHub: GitHubRepository,
    val owner: String,
    val name: String,
    private val originalPath: String,
    ref: String?,
    dir: String,
    appContext: Context,
) : ViewModel() {
    val isNew: Boolean = originalPath.isEmpty()
    private val app = appContext.applicationContext

    /** The text on screen with its cursor and undo history. [form] keeps a copy of the text for the commit logic. */
    val buffer = TextBuffer()

    /** One draft per file being edited (or one for "a new file in this repository"). Private to the app; deleted after a commit. */
    private val draftKey = "repo:$owner/$name:${originalPath.ifEmpty { "<new>" }}"
    private val _pendingDraft = MutableStateFlow<String?>(null)
    /** Unsaved text from an earlier session, waiting for Restore or Discard. Stored as "path", a NUL, then the text. */
    val pendingDraft: StateFlow<String?> = _pendingDraft.asStateFlow()
    private var draftJob: Job? = null

    /** The file used Windows line endings. The editor shows plain "\n", and the commit writes them back so no line looks changed. */
    private var crlf = false

    private var baseBranch: String? = ref
    private var originalSha: String = ""
    private var originalText: String = ""

    /** The text as it is on GitHub right now, or null for a new file. The commit sheet diffs against it. */
    fun isMove(path: String): Boolean = !isNew && path.trim().trim('/') != originalPath
    val diffBase: String? get() = if (isNew) null else originalText

    private val _form = MutableStateFlow(
        EditorForm(
            path = if (isNew) dir.trim('/').let { if (it.isEmpty()) "" else "$it/" } else originalPath,
            commit = CommitForm(branchName = suggestBranchName(if (isNew) "add" else "edit")),
        )
    )
    val form: StateFlow<EditorForm> = _form.asStateFlow()

    /** Loading the existing file (edit mode only). */
    private val _load = MutableStateFlow<UiState<Unit>>(if (isNew) UiState.Success(Unit) else UiState.Loading)
    val load: StateFlow<UiState<Unit>> = _load.asStateFlow()
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _branch = MutableStateFlow(ref)
    /** The branch the change is based on; null until the default branch is known. */
    val branch: StateFlow<String?> = _branch.asStateFlow()
    private val _events = MutableSharedFlow<EditorEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<EditorEvent> = _events.asSharedFlow()

    init { loadOriginal() }

    fun loadOriginal() {
        viewModelScope.launch {
            if (baseBranch == null) {
                safeCall { gitHub.repo(owner, name) }.onSuccess {
                    baseBranch = it.defaultBranch
                    _branch.value = it.defaultBranch
                }
            }
            if (isNew) { findDraft(); return@launch }
            _load.value = UiState.Loading
            val result = safeCall {
                val info = gitHub.fileInfo(owner, name, originalPath, baseBranch)
                val file = gitHub.file(owner, name, originalPath, baseBranch)
                val text = file.text
                if (file.image != null || text == null) {
                    throw IllegalStateException("This looks like a binary file. GitPlay can only edit text files.")
                }
                if (file.truncated) throw IllegalStateException("This file is too large to edit safely in GitPlay.")
                info.sha to text
            }
            result.fold(
                onSuccess = { (sha, raw) ->
                    crlf = raw.contains("\r\n")
                    val text = normalizeNewlines(raw)
                    originalSha = sha
                    originalText = text
                    _form.update { it.copy(text = text) }
                    buffer.reset(text)
                    _load.value = UiState.Success(Unit)
                    findDraft()
                },
                onFailure = { _load.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun setPath(path: String) {
        _form.update { it.copy(path = path) }
        scheduleDraft()
    }

    fun setText(text: String) {
        _form.update { it.copy(text = text) }
        buffer.reset(text)
    }

    /** The editor reports a change: keep the commit form's copy of the text in step, and schedule a draft. */
    fun onEdit(value: TextFieldValue) {
        if (buffer.onChange(value)) {
            _form.update { it.copy(text = buffer.value.text) }
            scheduleDraft()
        }
    }

    fun undo() { if (buffer.undo()) afterHistoryMove() }
    fun redo() { if (buffer.redo()) afterHistoryMove() }

    private fun afterHistoryMove() {
        _form.update { it.copy(text = buffer.value.text) }
        scheduleDraft()
    }

    private fun scheduleDraft() {
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(800)
            val f = _form.value
            if (hasChanges) EditorDrafts.write(app, draftKey, f.path + "\u0000" + f.text) else EditorDrafts.delete(app, draftKey)
        }
    }

    private suspend fun findDraft() {
        val draft = EditorDrafts.read(app, draftKey) ?: return
        val at = draft.indexOf('\u0000')
        val text = if (at >= 0) draft.substring(at + 1) else draft
        val path = if (at >= 0) draft.substring(0, at) else _form.value.path
        if (text == _form.value.text && path == _form.value.path) EditorDrafts.delete(app, draftKey) else _pendingDraft.value = draft
    }

    fun restoreDraft() {
        val draft = _pendingDraft.value ?: return
        _pendingDraft.value = null
        val at = draft.indexOf('\u0000')
        val text = if (at >= 0) draft.substring(at + 1) else draft
        val path = if (at >= 0) draft.substring(0, at) else _form.value.path
        _form.update { it.copy(path = path, text = text) }
        buffer.replace(text)
    }

    /** Throws the draft away (you chose Discard, or the commit went through). */
    fun discardDraft() {
        _pendingDraft.value = null
        draftJob?.cancel()
        viewModelScope.launch { EditorDrafts.delete(app, draftKey) }
    }
    fun setCommit(commit: CommitForm) = _form.update { it.copy(commit = commit) }
    fun clearError() { _error.value = null }

    val hasChanges: Boolean
        get() {
            val f = _form.value
            return if (isNew) f.text.isNotEmpty() || f.path.trim('/').isNotEmpty() else f.text != originalText || f.path.trim().trim('/') != originalPath
        }

    fun save() {
        if (_saving.value) return
        val f = _form.value
        val path = f.path.trim().trim('/')
        when {
            path.isEmpty() || path.endsWith("/") -> { _error.value = "Enter a file name, for example docs/notes.md."; return }
            f.commit.newBranch && f.commit.branchName.isBlank() -> { _error.value = "Enter a name for the new branch."; return }
            !isNew && path == originalPath && f.text == originalText -> { _error.value = "There’s nothing to commit yet."; return }
            f.commit.tag.isNotBlank() && RefName.problem(f.commit.tag) != null -> { _error.value = "Tag: " + RefName.problem(f.commit.tag); return }
        }
        _saving.value = true
        _error.value = null
        viewModelScope.launch {
            val result = safeCall {
                val base = baseBranch ?: gitHub.repo(owner, name).defaultBranch
                val target = if (f.commit.newBranch) f.commit.branchName.trim() else base
                if (f.commit.newBranch) gitHub.createBranch(owner, name, target, base)
                val message = f.commit.fullMessage(
                    when {
                        isNew -> "Create $path"
                        path != originalPath -> "Rename $originalPath to $path"
                        else -> "Update $path"
                    }
                )
                val bytes = (if (crlf) f.text.replace("\n", "\r\n") else f.text).toByteArray(Charsets.UTF_8)
                val written = when {
                    isNew -> gitHub.saveFile(owner, name, path, message, bytes, null, target)
                    path == originalPath -> gitHub.saveFile(owner, name, path, message, bytes, originalSha, target)
                    else -> {
                        // Renaming is a create at the new path followed by a delete at the old one.
                        gitHub.saveFile(owner, name, path, message, bytes, null, target)
                        gitHub.removeFile(owner, name, originalPath, message, originalSha, target)
                    }
                }
                // The commit is already in: a tag that can't be made is reported, not treated as a failed commit.
                val tagNote = gitHub.tagAfterCommit(owner, name, f.commit.tag, written.commit?.sha)
                if (tagNote != null) android.widget.Toast.makeText(app, tagNote, android.widget.Toast.LENGTH_LONG).show()
                target
            }
            result.fold(
                onSuccess = { target ->
                    draftJob?.cancel()
                    EditorDrafts.delete(app, draftKey)
                    _events.tryEmit(EditorEvent.Saved(target, f.commit.newBranch && f.commit.openPr, path))
                },
                onFailure = { _error.value = it.toUserMessage() },
            )
            _saving.value = false
        }
    }
}

// =====================================================================
// New pull request
// =====================================================================

data class PullForm(
    val head: String = "",
    val base: String = "",
    val title: String = "",
    val body: String = "",
    val draft: Boolean = false,
)

class NewPullViewModel(
    private val gitHub: GitHubRepository,
    val owner: String,
    val name: String,
    private val initialHead: String?,
) : ViewModel() {
    private val _branches = MutableStateFlow<UiState<List<GhBranch>>>(UiState.Loading)
    /** Branches that can be merged from (this repository's). */
    val branches: StateFlow<UiState<List<GhBranch>>> = _branches.asStateFlow()
    private val _baseNames = MutableStateFlow<List<String>>(emptyList())
    /** Branches that can be merged into: the parent's when sending from a fork. */
    val baseNames: StateFlow<List<String>> = _baseNames.asStateFlow()
    private val _parent = MutableStateFlow<GhRepoParent?>(null)
    /** Set when this repository is a fork. */
    val parent: StateFlow<GhRepoParent?> = _parent.asStateFlow()
    private val _toParent = MutableStateFlow(true)
    val toParent: StateFlow<Boolean> = _toParent.asStateFlow()
    private val _form = MutableStateFlow(PullForm(head = initialHead.orEmpty()))
    val form: StateFlow<PullForm> = _form.asStateFlow()
    private val _compare = MutableStateFlow<UiState<GhCompare>?>(null)
    /** null when head and base are the same branch or not chosen yet. */
    val compare: StateFlow<UiState<GhCompare>?> = _compare.asStateFlow()
    private val _creating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = _creating.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var ownDefault = ""
    private var titleTouched = false
    private var compareJob: Job? = null
    private var baseJob: Job? = null

    init { load() }

    private val across: Boolean get() = _toParent.value && _parent.value != null
    private val targetOwner: String get() = if (across) _parent.value!!.owner.login else owner
    private val targetName: String get() = if (across) _parent.value!!.name else name
    private fun headSpec(head: String) = if (across) "$owner:$head" else head
    private fun sameBranch(f: PullForm) = !across && f.head == f.base

    fun load() {
        viewModelScope.launch {
            _branches.value = UiState.Loading
            val repo = safeCall { gitHub.repo(owner, name) }.getOrNull()
            _parent.value = repo?.parent
            val result = safeCall { gitHub.branches(owner, name) }
            result.fold(
                onSuccess = { list ->
                    _branches.value = UiState.Success(list)
                    ownDefault = repo?.defaultBranch ?: list.firstOrNull()?.name.orEmpty()
                    val head = _form.value.head.ifBlank {
                        list.map { it.name }.firstOrNull { it != ownDefault } ?: ownDefault
                    }
                    _form.update { it.copy(head = head) }
                    if (!titleTouched) _form.update { it.copy(title = humanize(head)) }
                    loadBases()
                },
                onFailure = { _branches.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    private fun loadBases() {
        baseJob?.cancel()
        compareJob?.cancel()
        _compare.value = null
        _baseNames.value = emptyList()
        _form.update { it.copy(base = "") }
        baseJob = viewModelScope.launch {
            val base = if (across) _parent.value!!.defaultBranch else ownDefault
            val names = safeCall { gitHub.branches(targetOwner, targetName) }.getOrNull()?.map { it.name }.orEmpty()
            _baseNames.value = if (base in names) names else listOf(base) + names
            _form.update { it.copy(base = base) }
            refreshCompare()
        }
    }

    private fun humanize(branch: String): String =
        branch.substringAfterLast('/').replace('-', ' ').replace('_', ' ').trim()
            .replaceFirstChar { it.uppercase() }

    fun setToParent(value: Boolean) {
        _toParent.value = value
        _error.value = null
        loadBases()
    }

    fun setHead(value: String) {
        _form.update { it.copy(head = value) }
        if (!titleTouched) _form.update { it.copy(title = humanize(value)) }
        refreshCompare()
    }

    fun setBase(value: String) {
        _form.update { it.copy(base = value) }
        refreshCompare()
    }

    fun setTitle(value: String) { titleTouched = true; _form.update { it.copy(title = value) } }
    fun setBody(value: String) = _form.update { it.copy(body = value) }
    fun setDraft(value: Boolean) = _form.update { it.copy(draft = value) }

    private fun refreshCompare() {
        compareJob?.cancel()
        val f = _form.value
        if (f.head.isBlank() || f.base.isBlank() || sameBranch(f)) {
            _compare.value = null
            return
        }
        compareJob = viewModelScope.launch {
            _compare.value = UiState.Loading
            _compare.value = safeCall { gitHub.compare(targetOwner, targetName, f.base, headSpec(f.head)) }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    /** GitHub's own "open a pull request" page, for when the app's sign-in isn't allowed to open it. */
    fun webUrl(): String {
        val f = _form.value
        return "https://github.com/$targetOwner/$targetName/compare/${Uri.encode(f.base, "/")}...${Uri.encode(headSpec(f.head), "/:")}?expand=1"
    }

    fun create(onDone: (owner: String, name: String, number: Int) -> Unit) {
        val f = _form.value
        if (_creating.value) return
        if (f.title.isBlank()) { _error.value = "Add a title."; return }
        if (f.head.isBlank() || f.base.isBlank() || sameBranch(f)) { _error.value = "Choose two different branches."; return }
        _creating.value = true
        _error.value = null
        val toOwner = targetOwner
        val toName = targetName
        viewModelScope.launch {
            safeCall { gitHub.createPull(toOwner, toName, f.title, f.body, headSpec(f.head), f.base, f.draft) }.fold(
                onSuccess = { onDone(toOwner, toName, it.number) },
                onFailure = { _error.value = it.toUserMessage() },
            )
            _creating.value = false
        }
    }
}

// =====================================================================
// Repository settings
// =====================================================================

data class RepoForm(
    val name: String = "",
    val description: String = "",
    val homepage: String = "",
    val topics: String = "",
    val isPrivate: Boolean = false,
    val hasIssues: Boolean = true,
    val hasWiki: Boolean = true,
    val hasProjects: Boolean = true,
    val defaultBranch: String = "",
    val archived: Boolean = false,
)

class RepoSettingsViewModel(
    private val gitHub: GitHubRepository,
    val owner: String,
    val name: String,
) : ViewModel() {
    private val _repo = MutableStateFlow<UiState<GhRepo>>(UiState.Loading)
    val repo: StateFlow<UiState<GhRepo>> = _repo.asStateFlow()
    private val _form = MutableStateFlow(RepoForm())
    val form: StateFlow<RepoForm> = _form.asStateFlow()
    private val _branches = MutableStateFlow<List<String>>(emptyList())
    val branches: StateFlow<List<String>> = _branches.asStateFlow()
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private var original = RepoForm()

    init { load() }

    /** True when another repository of this owner already uses [candidate]. */
    suspend fun nameTaken(candidate: String): Boolean {
        if (candidate.equals(name, ignoreCase = true)) return false
        val found = safeCall { gitHub.repo(owner, candidate) }.getOrNull() ?: return false
        // GitHub redirects old names to the renamed repository, so compare what actually came back.
        return found.name.equals(candidate, ignoreCase = true)
    }

    fun load() {
        viewModelScope.launch {
            _repo.value = UiState.Loading
            safeCall { gitHub.repo(owner, name) }.fold(
                onSuccess = { r ->
                    val f = RepoForm(
                        name = r.name,
                        description = r.description.orEmpty(),
                        homepage = r.homepage.orEmpty(),
                        topics = r.topics.joinToString(" "),
                        isPrivate = r.isPrivate,
                        hasIssues = r.hasIssues,
                        hasWiki = r.hasWiki,
                        hasProjects = r.hasProjects,
                        defaultBranch = r.defaultBranch,
                        archived = r.archived,
                    )
                    original = f
                    _form.value = f
                    _repo.value = UiState.Success(r)
                },
                onFailure = { _repo.value = UiState.Error(it.toUserMessage()) },
            )
            _branches.value = safeCall { gitHub.branches(owner, name) }.getOrNull()?.map { it.name }.orEmpty()
        }
    }

    fun update(transform: (RepoForm) -> RepoForm) = _form.update(transform)

    val isDirty: Boolean get() = _form.value != original

    private fun parseTopics(raw: String): List<String> =
        raw.split(' ', ',', '\n').map { it.trim().lowercase().removePrefix("#") }.filter { it.isNotEmpty() }.distinct()

    /** [onSaved] receives the repository name after saving (it changes when the repository is renamed). */
    fun save(onSaved: (String) -> Unit) {
        val f = _form.value
        if (_saving.value) return
        if (f.name.isBlank()) { _messages.tryEmit("A repository needs a name."); return }
        _saving.value = true
        viewModelScope.launch {
            val result = safeCall {
                val updated = gitHub.updateRepo(
                    owner, name, f.name, f.description, f.homepage, f.isPrivate,
                    f.hasIssues, f.hasWiki, f.hasProjects, f.defaultBranch.ifBlank { original.defaultBranch }, f.archived,
                )
                val topics = parseTopics(f.topics)
                if (topics != parseTopics(original.topics)) {
                    gitHub.setTopics(updated.owner.login, updated.name, topics)
                }
                updated
            }
            result.fold(
                onSuccess = {
                    original = f
                    _messages.tryEmit("Repository updated")
                    onSaved(it.name)
                },
                onFailure = { _messages.tryEmit("Couldn’t save. ${it.toUserMessage()}") },
            )
            _saving.value = false
        }
    }

    /** Keeps everything: the repository is renamed and archived until you restore it or delete it from the trash. */
    fun moveToTrash(onDone: () -> Unit) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            safeCall { gitHub.trashRepo(owner, name) }.fold(
                onSuccess = { onDone() },
                onFailure = { _messages.tryEmit("Couldn’t move to trash. ${it.toUserMessage()}") },
            )
            _saving.value = false
        }
    }

    fun delete(onDone: () -> Unit) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            safeCall { gitHub.deleteRepo(owner, name) }.fold(
                onSuccess = { onDone() },
                onFailure = { _messages.tryEmit("Couldn’t delete. ${it.toUserMessage()}") },
            )
            _saving.value = false
        }
    }
}

// =====================================================================
// New repository
// =====================================================================

data class NewRepoForm(
    val org: String? = null,
    val name: String = "",
    val description: String = "",
    val isPrivate: Boolean = true,
    val readme: Boolean = true,
    val gitignore: String? = null,
    val license: String? = null,
    /** The text used when [license] is "custom". */
    val customLicense: String = "",
)

class NewRepoViewModel(private val gitHub: GitHubRepository, spaces: com.gitplay.app.data.SpaceStore) : ViewModel() {
    // Inside an organization Space the new repository starts in that organization (still changeable).
    private val _form = MutableStateFlow(
        NewRepoForm(org = (spaces.current.value as? com.gitplay.app.data.Space.Org)?.let { spaces.displayLogin(it.login) }),
    )
    val form: StateFlow<NewRepoForm> = _form.asStateFlow()
    private val _orgs = MutableStateFlow<List<GhUser>>(emptyList())
    val orgs: StateFlow<List<GhUser>> = _orgs.asStateFlow()
    private val _creating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = _creating.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch { _orgs.value = safeCall { gitHub.orgs() }.getOrDefault(emptyList()) }
    }

    fun update(transform: (NewRepoForm) -> NewRepoForm) = _form.update(transform)

    fun create(onDone: (GhRepo, String?) -> Unit) {
        val f = _form.value
        if (_creating.value) return
        if (f.name.isBlank()) { _error.value = "Give the repository a name."; return }
        val custom = f.license == "custom"
        if (custom && f.customLicense.isBlank()) { _error.value = "Write your license, or pick another one."; return }
        _creating.value = true
        _error.value = null
        viewModelScope.launch {
            safeCall { gitHub.createRepo(f.org, f.name, f.description, f.isPrivate, f.readme, f.gitignore, f.license.takeUnless { custom }) }.fold(
                onSuccess = { repo ->
                    // The repository exists now, so a license that can't be added is a warning, not a failure.
                    val warning = if (!custom) null else safeCall {
                        gitHub.setCustomLicense(repo.owner.login, repo.name, f.customLicense, null)
                    }.exceptionOrNull()?.let { "Created, but the license wasn’t added. " + it.toUserMessage() }
                    onDone(repo, warning)
                },
                onFailure = { _error.value = it.toUserMessage() },
            )
            _creating.value = false
        }
    }
}

// =====================================================================
// Edit profile
// =====================================================================

data class ProfileForm(
    val name: String = "",
    val bio: String = "",
    val company: String = "",
    val location: String = "",
    val blog: String = "",
    val twitter: String = "",
    val links: List<String> = List(4) { "" },
)

class EditProfileViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    private val _user = MutableStateFlow<UiState<GhUser>>(UiState.Loading)
    val user: StateFlow<UiState<GhUser>> = _user.asStateFlow()
    private val _form = MutableStateFlow(ProfileForm())
    val form: StateFlow<ProfileForm> = _form.asStateFlow()
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var original = ProfileForm()
    private var savedLinks: List<String>? = null

    init { load() }

    fun load() {
        viewModelScope.launch {
            _user.value = UiState.Loading
            safeCall { gitHub.user() }.fold(
                onSuccess = {
                    savedLinks = safeCall { gitHub.socials(it.login) }.getOrNull()
                    val f = ProfileForm(
                        links = List(4) { i -> savedLinks?.getOrNull(i).orEmpty() },
                        name = it.name.orEmpty(),
                        bio = it.bio.orEmpty(),
                        company = it.company.orEmpty(),
                        location = it.location.orEmpty(),
                        blog = it.blog.orEmpty(),
                        twitter = it.twitter.orEmpty(),
                    )
                    original = f
                    _form.value = f
                    _user.value = UiState.Success(it)
                },
                onFailure = { _user.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun update(transform: (ProfileForm) -> ProfileForm) = _form.update(transform)

    val isDirty: Boolean get() = _form.value != original

    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (_saving.value) return
        _saving.value = true
        _error.value = null
        viewModelScope.launch {
            safeCall {
                gitHub.updateProfile(f.name, f.bio, f.company, f.location, f.blog, f.twitter)
                val links = f.links.map { it.trim() }.filter { it.isNotEmpty() }
                    .map { if (it.startsWith("http")) it else "https://$it" }.distinct()
                val old = savedLinks
                if (old != null) gitHub.setSocials(old, links)
                else check(links.isEmpty()) { "Profile saved, but GitHub didn’t allow access to social links." }
            }.fold(
                onSuccess = { onDone() },
                onFailure = { _error.value = it.toUserMessage() },
            )
            _saving.value = false
        }
    }
}

// =====================================================================
// Gists
// =====================================================================

class GistsViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    val gists = Pager<GhGist>(viewModelScope) { page -> gitHub.gists(page) to null }

    init {
        gists.ensureLoaded()
        // Creating, editing or deleting a gist anywhere in the app refreshes this list, without blanking it.
        viewModelScope.launch { gitHub.writes.collect { if (!deleting) gists.reload() } }
    }

    private var deleting = false
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Deletes gists for good. They leave the list at once; any that GitHub refuses come back with the reload. */
    fun delete(ids: Collection<String>) {
        val targets = ids.toSet()
        if (targets.isEmpty() || deleting) return
        deleting = true
        gists.update { list -> list.filterNot { it.id in targets } }
        viewModelScope.launch {
            var failed = 0
            var problem: Throwable? = null
            // Leaving the screen must not stop a delete halfway.
            withContext(NonCancellable) {
                targets.forEach { id -> safeCall { gitHub.deleteGist(id) }.onFailure { failed++; problem = it } }
            }
            deleting = false
            gists.reload()
            _messages.tryEmit(
                when {
                    failed > 0 -> "Couldn’t delete $failed of ${targets.size}. ${problem?.toUserMessage().orEmpty()}"
                    targets.size == 1 -> "Gist deleted"
                    else -> "${targets.size} gists deleted"
                },
            )
        }
    }
}

class GistViewModel(private val gitHub: GitHubRepository, val id: String) : ViewModel() {
    private val _gist = MutableStateFlow<UiState<GhGist>>(UiState.Loading)
    val gist: StateFlow<UiState<GhGist>> = _gist.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    /** Edit and Delete belong to the gist's owner only. False until the owner is known. */
    private val _mine = MutableStateFlow(false)
    val mine: StateFlow<Boolean> = _mine.asStateFlow()

    init {
        load()
        viewModelScope.launch { gitHub.writes.collect { quietReload() } }
    }

    fun load() {
        viewModelScope.launch {
            _gist.value = UiState.Loading
            _gist.value = safeCall { gitHub.gist(id) }.fold(
                onSuccess = { _mine.value = it.owner?.login.equals(gitHub.myLogin(), ignoreCase = true); UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    private fun quietReload() {
        viewModelScope.launch { safeCall { gitHub.gist(id) }.onSuccess { _gist.value = UiState.Success(it) } }
    }

    fun delete(onDone: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            safeCall { gitHub.deleteGist(id) }.fold(
                onSuccess = { onDone() },
                onFailure = { _messages.tryEmit("Couldn’t delete the gist. ${it.toUserMessage()}") },
            )
            _busy.value = false
        }
    }
}

/** One file being edited inside the gist editor. [existing] files keep their name. */
data class GistDraftFile(val key: Int, val filename: String, val content: String, val existing: Boolean)

class GistEditorViewModel(private val gitHub: GitHubRepository, private val id: String?) : ViewModel() {
    val isNew: Boolean = id == null

    private val _load = MutableStateFlow<UiState<Unit>>(if (id == null) UiState.Success(Unit) else UiState.Loading)
    val load: StateFlow<UiState<Unit>> = _load.asStateFlow()
    private val _description = MutableStateFlow("")
    val description: StateFlow<String> = _description.asStateFlow()
    private val _public = MutableStateFlow(false)
    val isPublic: StateFlow<Boolean> = _public.asStateFlow()
    private var nextKey = 1
    private val _files = MutableStateFlow(
        if (id == null) listOf(GistDraftFile(0, "", "", existing = false)) else emptyList()
    )
    val files: StateFlow<List<GistDraftFile>> = _files.asStateFlow()
    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var removedExisting = emptySet<String>()

    init { if (id != null) loadExisting(id) }

    fun loadExisting(gistId: String) {
        viewModelScope.launch {
            _load.value = UiState.Loading
            safeCall { gitHub.gist(gistId) }.fold(
                onSuccess = { g ->
                    _description.value = g.description.orEmpty()
                    _public.value = g.isPublic
                    _files.value = g.files.values.map { f ->
                        GistDraftFile(nextKey++, f.filename, f.content.orEmpty(), existing = true)
                    }
                    _load.value = if (g.files.values.any { it.truncated }) {
                        UiState.Error("This gist has files that are too large to edit in GitPlay.")
                    } else UiState.Success(Unit)
                },
                onFailure = { _load.value = UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun setDescription(value: String) { _description.value = value }
    fun setPublic(value: Boolean) { _public.value = value }

    fun setFileName(key: Int, value: String) = _files.update { list -> list.map { if (it.key == key) it.copy(filename = value) else it } }
    fun setContent(key: Int, value: String) = _files.update { list -> list.map { if (it.key == key) it.copy(content = value) else it } }

    fun addFile() = _files.update { it + GistDraftFile(nextKey++, "", "", existing = false) }

    fun removeFile(key: Int) {
        val target = _files.value.firstOrNull { it.key == key } ?: return
        if (target.existing) removedExisting = removedExisting + target.filename
        _files.update { list -> list.filter { it.key != key } }
    }

    fun clearError() { _error.value = null }

    fun save(onDone: (String) -> Unit) {
        if (_saving.value) return
        val list = _files.value
        if (list.isEmpty()) { _error.value = "A gist needs at least one file."; return }
        if (list.any { it.filename.isBlank() }) { _error.value = "Every file needs a name."; return }
        if (list.any { it.content.isEmpty() }) { _error.value = "GitHub doesn’t allow empty gist files."; return }
        if (list.map { it.filename.trim() }.toSet().size != list.size) { _error.value = "File names must be different."; return }
        _saving.value = true
        _error.value = null
        viewModelScope.launch {
            val result = safeCall {
                if (id == null) {
                    gitHub.createGist(_description.value, _public.value, list.associate { it.filename.trim() to it.content })
                } else {
                    val edits = LinkedHashMap<String, String?>()
                    removedExisting.forEach { edits[it] = null }
                    list.forEach { edits[it.filename.trim()] = it.content }
                    gitHub.updateGist(id, _description.value, edits)
                }
            }
            result.fold(
                onSuccess = { onDone(it.id) },
                onFailure = { _error.value = it.toUserMessage() },
            )
            _saving.value = false
        }
    }
}
