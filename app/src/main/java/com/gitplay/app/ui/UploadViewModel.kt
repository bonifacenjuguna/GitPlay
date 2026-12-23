package com.gitplay.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.data.upload.ArchiveFormat
import com.gitplay.app.data.upload.ChangeStatus
import com.gitplay.app.data.upload.PasswordNeeded
import com.gitplay.app.data.upload.EvaluatedRow
import com.gitplay.app.data.upload.LineDiff
import com.gitplay.app.data.upload.LineDiffResult
import com.gitplay.app.data.upload.PlanItem
import com.gitplay.app.data.upload.PlanResult
import com.gitplay.app.data.upload.PlanSource
import com.gitplay.app.data.upload.RemoteBlob
import com.gitplay.app.data.upload.RemoteIndex
import com.gitplay.app.data.upload.ScanFailure
import com.gitplay.app.data.upload.ScanResult
import com.gitplay.app.data.upload.SourceKind
import com.gitplay.app.data.upload.UploadPlanner
import com.gitplay.app.data.upload.UploadRules
import com.gitplay.app.data.upload.UploadScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

// =====================================================================
// Upload files, folders and archives
// =====================================================================

sealed interface ScanState {
    data object Idle : ScanState
    data object Scanning : ScanState
    data class Ready(val result: ScanResult) : ScanState
    data class Failed(val message: String) : ScanState
    /** The archive is locked. [wrong] is true when a password was already tried. */
    data class NeedsPassword(val wrong: Boolean) : ScanState
}

/** Something the person picked. An archive is uploaded as a plain file unless [extract] is switched on. */
data class StagedSource(
    val id: Long,
    val kind: SourceKind,
    val uri: Uri,
    val name: String,
    val size: Long,
    val extract: Boolean = false,
    val stripWrapper: Boolean = true,
    val includeFolderName: Boolean = true,
    /** For archives: what the name suggests at first, then what the content turned out to be. */
    val format: ArchiveFormat? = null,
    /** The source read as one plain file (FILE, and an ARCHIVE that is not extracted). */
    val file: ScanState = ScanState.Idle,
    /** The files inside (ARCHIVE that is extracted, FOLDER). */
    val contents: ScanState = ScanState.Idle,
)

/** The scan that decides what this source contributes right now. */
val StagedSource.active: ScanState
    get() = when (kind) {
        SourceKind.FILE -> file
        SourceKind.ARCHIVE -> if (extract) contents else file
        SourceKind.FOLDER -> contents
    }

data class UploadOptions(
    val dir: String = "",
    val skipJunk: Boolean = true,
    val deleteMissing: Boolean = false,
    /** Destination paths the person unticked in the preview. */
    val excluded: Set<String> = emptySet(),
)

sealed interface RemoteState {
    data object Loading : RemoteState
    class Ready(val snapshot: GitHubRepository.TreeSnapshot, val checkedAt: Long) : RemoteState
    data class Failed(val message: String) : RemoteState
}

data class PreviewRow(
    val path: String,
    val status: ChangeStatus,
    val size: Long,
    val note: String?,
    val included: Boolean,
    val selectable: Boolean,
    /** Identifies this exact comparison (path + uploaded content + repository content), so a loaded diff stays valid. */
    val diffKey: String = path,
) {
    /** New, changed and deleted files can be opened to see the lines. */
    val canExpand: Boolean get() = status == ChangeStatus.NEW || status == ChangeStatus.MODIFIED || status == ChangeStatus.DELETE
}

/** What opening a file in the preview shows. */
sealed interface DiffState {
    data object Loading : DiffState
    class Ready(val diff: LineDiffResult, val status: ChangeStatus) : DiffState
    /** Nothing to show line by line: binary, an image, or too large for a phone screen. */
    data class Unavailable(val message: String) : DiffState
    data class Failed(val message: String) : DiffState
}

data class Preview(
    val rows: List<PreviewRow> = emptyList(),
    val added: Int = 0,
    val modified: Int = 0,
    val unchanged: Int = 0,
    val deleted: Int = 0,
    val skipped: Int = 0,
    val conflicts: Int = 0,
    val uploadBytes: Long = 0,
    val warnings: List<String> = emptyList(),
    /** Why the commit button is off, or null when it can be pressed. */
    val blocker: String? = null,
    /** Still reading files or checking the repository. */
    val busy: Boolean = false,
    val dirError: String? = null,
    val suggestedMessage: String = "",
    val comparedWith: String? = null,
    val remoteIncomplete: Boolean = false,
    val emptyRepo: Boolean = false,
    val remoteFailed: Boolean = false,
)

sealed interface CommitStage {
    data object Checking : CommitStage
    data class Preparing(val done: Int, val total: Int) : CommitStage
    data class Uploading(val done: Int, val total: Int) : CommitStage
    data object Committing : CommitStage
}

data class CommitResult(
    val branch: String,
    val commitSha: String,
    val added: Int,
    val modified: Int,
    val deleted: Int,
    val bytes: Long,
    val newBranch: Boolean,
    val message: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
class UploadViewModel(
    private val gitHub: GitHubRepository,
    private val context: Context,
    val owner: String,
    val name: String,
    ref: String?,
    dir: String,
) : ViewModel() {
    private var baseBranch: String? = ref
    private var nextId = 1L
    private val resolver get() = context.contentResolver

    private val _sources = MutableStateFlow<List<StagedSource>>(emptyList())
    val sources: StateFlow<List<StagedSource>> = _sources.asStateFlow()
    private val _options = MutableStateFlow(UploadOptions(dir = UploadRules.cleanDir(dir) ?: ""))
    val options: StateFlow<UploadOptions> = _options.asStateFlow()
    private val _commit = MutableStateFlow(CommitForm(branchName = suggestBranchName("upload")))
    val commit: StateFlow<CommitForm> = _commit.asStateFlow()
    private val _branch = MutableStateFlow(ref)
    val branch: StateFlow<String?> = _branch.asStateFlow()
    private val _remote = MutableStateFlow<RemoteState>(RemoteState.Loading)
    val remote: StateFlow<RemoteState> = _remote.asStateFlow()
    private val _progress = MutableStateFlow<Map<Long, Int>>(emptyMap())
    /** Files found so far while a big archive or folder is being read. */
    val scanProgress: StateFlow<Map<Long, Int>> = _progress.asStateFlow()
    private val _stage = MutableStateFlow<CommitStage?>(null)
    val stage: StateFlow<CommitStage?> = _stage.asStateFlow()
    private val _result = MutableStateFlow<CommitResult?>(null)
    val result: StateFlow<CommitResult?> = _result.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()
    private val _events = MutableSharedFlow<EditorEvent>(extraBufferCapacity = 2)
    val events: SharedFlow<EditorEvent> = _events.asSharedFlow()

    private val _diffs = MutableStateFlow<Map<String, DiffState>>(emptyMap())
    /** Opened files in the preview, by [PreviewRow.diffKey]. */
    val diffs: StateFlow<Map<String, DiffState>> = _diffs.asStateFlow()

    /** What the last preview compared: lets a file be opened without redoing the comparison. */
    private class DiffContext(val items: Map<String, PlanItem>, val remote: Map<String, String>, val ref: String?)
    @Volatile private var diffContext = DiffContext(emptyMap(), emptyMap(), null)

    private enum class Part { FILE, CONTENTS }
    private val scanJobs = HashMap<Pair<Long, Part>, Job>()
    private var commitJob: Job? = null
    private val folderCache = ConcurrentHashMap<String, Map<String, RemoteBlob>>()

    /** Picked archives are copied here once (7z and RAR need random access). Deleted when the screen goes away. */
    private val stageDir = File(context.cacheDir, "upload-src-${System.nanoTime()}")
    private val staged = ConcurrentHashMap<Long, File>()
    /** Passwords live only in memory, per archive, and only until the screen is closed. */
    private val passwords = ConcurrentHashMap<Long, String>()
    private val folderTypes = ConcurrentHashMap<String, Set<String>>()

    /** Only what the preview depends on from the commit form, so typing a message doesn't recompute it. */
    private val branchProblem = _commit.map { it.newBranch && it.branchName.isBlank() }.distinctUntilChanged()

    private class Inputs(val sources: List<StagedSource>, val options: UploadOptions, val remote: RemoteState, val branchMissing: Boolean)

    val preview: StateFlow<Preview> = combine(_sources, _options, _remote, branchProblem) { s, o, r, b -> Inputs(s, o, r, b) }
        .mapLatest { buildPreview(it.sources, it.options, it.remote, it.branchMissing) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Preview(busy = true))

    init {
        recheck()
        // A crash or a killed app can leave old copies behind; sweep the ones nobody can still be using.
        viewModelScope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 6 * 60 * 60 * 1000L
            context.cacheDir.listFiles { f -> f.name.startsWith("upload-") && f != stageDir && f.lastModified() < cutoff }
                ?.forEach { runCatching { it.deleteRecursively() } }
        }
    }

    override fun onCleared() {
        passwords.clear()
        staged.clear()
        runCatching { stageDir.deleteRecursively() }
        super.onCleared()
    }

    // ------------------------------------------------------------------ repository

    private suspend fun ensureBase(): String =
        baseBranch ?: gitHub.repo(owner, name).defaultBranch.also { baseBranch = it; _branch.value = it }

    /** Reads the branch again. Everything in the preview is compared against this. */
    fun recheck() {
        viewModelScope.launch {
            _remote.value = RemoteState.Loading
            folderCache.clear()
            folderTypes.clear()
            val result = safeCall { gitHub.treeSnapshot(owner, name, ensureBase()) }
            _remote.value = result.fold(
                onSuccess = { RemoteState.Ready(it, System.currentTimeMillis()) },
                onFailure = { RemoteState.Failed(it.toUserMessage()) },
            )
        }
    }

    // ------------------------------------------------------------------ choosing things

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val known = _sources.value.map { it.uri }.toSet()
            val fresh = uris.distinct().filter { it !in known }
            val described = withContext(Dispatchers.IO) { fresh.map { it to UploadScanner.describe(resolver, it) } }
            val added = described.mapNotNull { (uri, info) ->
                info?.let { (fileName, size) ->
                    val format = ArchiveFormat.guessFromName(fileName)?.takeIf { it.supported }
                    // Someone who only wanted the archive itself would have used "Add files", so unpack multi-file archives by default.
                    StagedSource(
                        nextId++, if (format != null) SourceKind.ARCHIVE else SourceKind.FILE, uri, fileName, size,
                        extract = format?.multiFile == true, format = format,
                    )
                }
            }
            _sources.update { it + added }
            added.forEach {
                if (!it.extract) startScan(it.id, Part.FILE)
                // Look inside archives right away, so a lock (or an unreadable archive) shows up early.
                if (it.kind == SourceKind.ARCHIVE) startScan(it.id, Part.CONTENTS)
            }
            val unreadable = described.size - added.size
            val duplicates = uris.distinct().size - fresh.size
            _notice.value = listOfNotNull(
                if (unreadable > 0) "Couldn’t read $unreadable ${if (unreadable == 1) "item" else "items"}." else null,
                if (duplicates > 0) "$duplicates already added." else null,
            ).joinToString(" ").ifBlank { null }
        }
    }

    fun addFolder(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            if (_sources.value.any { it.uri == treeUri }) { _notice.value = "That folder is already added."; return@launch }
            val folder = withContext(Dispatchers.IO) { UploadScanner.folderName(resolver, treeUri) }
            val source = StagedSource(nextId++, SourceKind.FOLDER, treeUri, folder, -1)
            _sources.update { it + source }
            startScan(source.id, Part.CONTENTS)
            _notice.value = null
        }
    }

    fun remove(id: Long) {
        scanJobs.keys.filter { it.first == id }.forEach { scanJobs.remove(it)?.cancel() }
        _sources.update { list -> list.filter { it.id != id } }
        _progress.update { it - id }
        passwords.remove(id)
        staged.remove(id)?.let { f -> viewModelScope.launch(Dispatchers.IO) { runCatching { f.delete() } } }
    }

    fun clearAll() {
        _sources.value.map { it.id }.forEach { remove(it) }
        _options.update { it.copy(excluded = emptySet()) }
    }

    /** Archives are never unpacked on their own: the person turns this on per archive. */
    fun setExtract(id: Long, extract: Boolean) {
        _sources.update { list -> list.map { if (it.id == id) it.copy(extract = extract) else it } }
        val source = _sources.value.firstOrNull { it.id == id } ?: return
        if (extract && source.contents is ScanState.Idle) startScan(id, Part.CONTENTS)
        if (!extract && source.file is ScanState.Idle) startScan(id, Part.FILE)
    }

    /** Tries [password] on a locked archive. A wrong one just asks again; nothing is stored on disk. */
    fun unlock(id: Long, password: String) {
        if (password.isEmpty()) return
        passwords[id] = password
        // Typing the password means they want what is inside, so switch to extracting.
        _sources.update { list -> list.map { if (it.id == id) it.copy(extract = true) else it } }
        startScan(id, Part.CONTENTS)
    }

    fun setStripWrapper(id: Long, on: Boolean) = _sources.update { list -> list.map { if (it.id == id) it.copy(stripWrapper = on) else it } }
    fun setIncludeFolderName(id: Long, on: Boolean) = _sources.update { list -> list.map { if (it.id == id) it.copy(includeFolderName = on) else it } }
    fun retryScan(id: Long) {
        val source = _sources.value.firstOrNull { it.id == id } ?: return
        startScan(id, if (source.kind == SourceKind.FILE || (source.kind == SourceKind.ARCHIVE && !source.extract)) Part.FILE else Part.CONTENTS)
    }

    fun dismissNotice() { _notice.value = null }

    private fun setState(id: Long, part: Part, state: ScanState) = _sources.update { list ->
        list.map { s -> if (s.id != id) s else if (part == Part.FILE) s.copy(file = state) else s.copy(contents = state) }
    }

    private fun startScan(id: Long, part: Part) {
        val source = _sources.value.firstOrNull { it.id == id } ?: return
        scanJobs.remove(id to part)?.cancel()
        setState(id, part, ScanState.Scanning)
        if (part == Part.CONTENTS) _progress.update { it - id }
        scanJobs[id to part] = viewModelScope.launch {
            val outcome: ScanState = withContext(Dispatchers.IO) {
                try {
                    val result = when {
                        part == Part.FILE -> UploadScanner.scanSingle(resolver, source.uri, source.name)
                        source.kind == SourceKind.ARCHIVE -> {
                            val local = staged[id]?.takeIf { it.exists() } ?: File(stageDir, "s$id").also {
                                UploadScanner.stageArchive(resolver, source.uri, it, source.size)
                                staged[id] = it
                            }
                            UploadScanner.scanArchive(local, source.name, passwords[id]) { n -> reportProgress(id, n) }
                        }
                        else -> UploadScanner.scanFolder(resolver, source.uri) { n -> reportProgress(id, n) }
                    }
                    ScanState.Ready(result)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PasswordNeeded) {
                    if (e.wrong) passwords.remove(id)
                    ScanState.NeedsPassword(e.wrong)
                } catch (e: ScanFailure) {
                    ScanState.Failed(e.message ?: "Couldn’t read “${source.name}”.")
                } catch (e: Throwable) {
                    ScanState.Failed("Couldn’t read “${source.name}”.")
                }
            }
            setState(id, part, outcome)
            if (outcome is ScanState.Ready && outcome.result.format != null) {
                _sources.update { list -> list.map { if (it.id == id) it.copy(format = outcome.result.format) else it } }
            }
            if (part == Part.CONTENTS) _progress.update { it - id }
        }
    }

    private fun reportProgress(id: Long, found: Int) {
        if (found % 20 == 0) _progress.update { it + (id to found) }
    }

    // ------------------------------------------------------------------ options

    fun setDir(value: String) = _options.update { it.copy(dir = value) }
    fun setSkipJunk(on: Boolean) = _options.update { it.copy(skipJunk = on) }
    fun setDeleteMissing(on: Boolean) = _options.update { it.copy(deleteMissing = on) }
    fun setIncluded(path: String, included: Boolean) =
        _options.update { it.copy(excluded = if (included) it.excluded - path else it.excluded + path) }

    fun setIncludedAll(paths: Collection<String>, included: Boolean) =
        _options.update { it.copy(excluded = if (included) it.excluded - paths.toSet() else it.excluded + paths) }

    fun setCommit(value: CommitForm) { _commit.value = value }
    fun clearError() { _error.value = null }

    // ------------------------------------------------------------------ preview

    private class Computed(val plan: PlanResult, val rows: List<EvaluatedRow>, val index: RemoteIndex)

    private fun planSources(sources: List<StagedSource>): List<PlanSource> = sources.map { s ->
        val entries = (s.active as? ScanState.Ready)?.result?.entries
        PlanSource(s.id, s.kind, s.name, s.extract, s.stripWrapper, s.includeFolderName, entries)
    }

    /** For huge repositories GitHub sends only part of the tree, so the folders we write into are listed one by one. */
    private suspend fun indexFor(snapshot: GitHubRepository.TreeSnapshot, paths: List<String>): RemoteIndex {
        if (!snapshot.truncated) return snapshot.index
        val blobs = HashMap(snapshot.index.blobs)
        val dirs = HashSet(snapshot.index.dirs)
        for (folder in paths.map { it.substringBeforeLast('/', "") }.toSet().take(60)) {
            val key = "${snapshot.headSha}:$folder"
            var listing = folderCache[key]
            if (listing == null) {
                val fetched = runCatching { gitHub.folderListing(owner, name, folder, snapshot.headSha) }.getOrDefault(emptyList())
                listing = fetched.filter { it.type == "file" }.associate { it.path to RemoteBlob(it.sha, "100644") }
                folderCache[key] = listing
                folderTypes[key] = fetched.filter { it.type == "dir" }.mapTo(HashSet()) { it.path }
            }
            blobs.putAll(listing)
            folderTypes[key]?.let { dirs.addAll(it) }
        }
        return RemoteIndex(blobs, dirs, complete = false)
    }

    private suspend fun compute(sources: List<StagedSource>, options: UploadOptions, snapshot: GitHubRepository.TreeSnapshot): Computed? {
        val dir = UploadRules.cleanDir(options.dir) ?: return null
        val plan = UploadPlanner.buildPlan(planSources(sources), dir, options.skipJunk)
        val index = indexFor(snapshot, plan.items.filter { it.skip == null }.map { it.path })
        val rows = UploadPlanner.evaluate(plan.items, index, dir, options.deleteMissing && index.complete)
        return Computed(plan, rows, index)
    }

    private fun suggest(rows: List<EvaluatedRow>, sources: List<StagedSource>): String {
        val added = rows.count { it.status == ChangeStatus.NEW }
        val modified = rows.count { it.status == ChangeStatus.MODIFIED }
        val deleted = rows.count { it.status == ChangeStatus.DELETE }
        val single = sources.singleOrNull()
        return UploadPlanner.suggestMessage(
            added, modified, deleted,
            singlePath = rows.singleOrNull { it.status in CHANGING }?.path,
            singleSourceName = single?.name,
            singleSourceKind = single?.let { if (it.kind == SourceKind.ARCHIVE && !it.extract) SourceKind.FILE else it.kind },
        )
    }

    private suspend fun buildPreview(sources: List<StagedSource>, options: UploadOptions, remote: RemoteState, branchMissing: Boolean): Preview {
        val scanning = sources.any { it.active is ScanState.Scanning || it.active is ScanState.Idle }
        val dirOk = UploadRules.cleanDir(options.dir) != null
        val dirError = if (dirOk) null else "A folder can’t contain “..” or “.git”."
        val snapshot = (remote as? RemoteState.Ready)?.snapshot
        val computed = if (snapshot != null && dirOk) compute(sources, options, snapshot) else null

        val rows = computed?.rows.orEmpty()
        if (computed != null) {
            diffContext = DiffContext(
                items = rows.mapNotNull { r -> r.item?.let { r.path to it } }.toMap(),
                remote = computed.index.blobs.mapValues { it.value.sha },
                ref = snapshot?.headSha?.takeIf { it.isNotEmpty() },
            )
        }
        // Only rows that would really change something are included; unchanged and skipped rows are shown but never selectable.
        val shown = rows.map { r ->
            val selectable = r.status in SELECTABLE
            PreviewRow(
                r.path, r.status, r.size, r.note,
                included = selectable && r.path !in options.excluded,
                selectable = selectable,
                diffKey = "${r.path}|${r.item?.sha}|${computed?.index?.blobs?.get(r.path)?.sha}",
            )
        }
        val included = shown.filter { it.included }
        val added = included.count { it.status == ChangeStatus.NEW }
        val modified = included.count { it.status == ChangeStatus.MODIFIED }
        val deleted = included.count { it.status == ChangeStatus.DELETE }
        val conflicts = included.count { it.status == ChangeStatus.CONFLICT }
        val bytes = included.filter { it.status == ChangeStatus.NEW || it.status == ChangeStatus.MODIFIED }.sumOf { it.size }

        val failed = sources.firstOrNull { it.active is ScanState.Failed }
        val locked = sources.firstOrNull { it.active is ScanState.NeedsPassword }
        val blocker: String? = when {
            sources.isEmpty() -> "Add files, a folder or an archive to begin."
            dirError != null -> dirError
            failed != null -> "“${failed.name}”: ${(failed.active as ScanState.Failed).message}"
            locked != null -> "Enter the password for “${locked.name}” or switch it to “Upload as is”."
            scanning -> "Reading your files…"
            remote is RemoteState.Loading -> "Checking the repository…"
            remote is RemoteState.Failed -> "Couldn’t compare with the repository. ${remote.message}"
            conflicts > 0 -> "Fix $conflicts ${if (conflicts == 1) "conflict" else "conflicts"} or untick ${if (conflicts == 1) "it" else "them"}."
            added + modified + deleted == 0 && rows.isNotEmpty() && rows.none { it.status in CHANGING } ->
                if (rows.any { it.status == ChangeStatus.UNCHANGED }) "Nothing to commit: everything already matches the repository." else "Nothing to commit: no usable files."
            added + modified + deleted == 0 -> "Tick at least one change to commit."
            added + modified + deleted > UploadRules.MAX_FILES -> "That’s more than ${UploadRules.MAX_FILES} files for one commit."
            bytes > UploadRules.MAX_COMMIT_BYTES -> "Too much data for one commit from a phone (limit 200 MB)."
            branchMissing -> "Enter a name for the new branch."
            else -> null
        }

        val compared = snapshot?.let {
            if (it.empty) "an empty repository" else "${it.branch} @ ${it.headSha.take(7)}"
        }
        val liveRows = rows.filter { it.path !in options.excluded }
        return Preview(
            rows = shown,
            added = added, modified = modified, deleted = deleted, conflicts = conflicts,
            unchanged = shown.count { it.status == ChangeStatus.UNCHANGED },
            skipped = shown.count { it.status == ChangeStatus.SKIPPED },
            uploadBytes = bytes,
            warnings = computed?.plan?.warnings.orEmpty(),
            blocker = blocker,
            busy = scanning || remote is RemoteState.Loading,
            dirError = dirError,
            suggestedMessage = suggest(liveRows, sources),
            comparedWith = compared,
            remoteIncomplete = snapshot?.truncated == true,
            emptyRepo = snapshot?.empty == true,
            remoteFailed = remote is RemoteState.Failed,
        )
    }

    // ------------------------------------------------------------------ opening a file

    /** Fetches both versions of one file and works out its lines. Cached by [PreviewRow.diffKey]. */
    fun loadDiff(row: PreviewRow, force: Boolean = false) {
        val key = row.diffKey
        val known = _diffs.value[key]
        if (known is DiffState.Loading || (!force && (known is DiffState.Ready || known is DiffState.Unavailable))) return
        _diffs.update { it + (key to DiffState.Loading) }
        viewModelScope.launch {
            val state = try {
                withContext(Dispatchers.IO) { buildDiff(row) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                DiffState.Failed(e.toUserMessage())
            }
            _diffs.update { it + (key to state) }
        }
    }

    private suspend fun buildDiff(row: PreviewRow): DiffState {
        val context = diffContext
        val old: String? = if (row.status == ChangeStatus.NEW) null else {
            val file = gitHub.file(owner, name, row.path, context.ref)
            if (file.image != null) return DiffState.Unavailable("This is an image, so there are no lines to compare.")
            if (file.text == null) return DiffState.Unavailable("This is a binary file, so there are no lines to compare.")
            if (file.truncated) return DiffState.Unavailable("This file is too large to compare on a phone.")
            file.text
        }
        val new: String? = if (row.status == ChangeStatus.DELETE) null else {
            val item = context.items[row.path] ?: return DiffState.Failed("This file is no longer part of the upload.")
            if (item.size > MAX_PREVIEW_BYTES) return DiffState.Unavailable("This file is too large to compare on a phone.")
            val bytes = readLocal(item)
            if (bytes.take(8000).any { it == 0.toByte() }) {
                return DiffState.Unavailable("This is a binary file, so there are no lines to compare.")
            }
            String(bytes, Charsets.UTF_8)
        }
        return DiffState.Ready(LineDiff.compute(old, new), row.status)
    }

    private suspend fun readLocal(item: PlanItem): ByteArray {
        val source = _sources.value.firstOrNull { it.id == item.sourceId }
            ?: throw IllegalStateException("This file is no longer part of the upload.")
        if (source.kind != SourceKind.ARCHIVE || !source.extract) return UploadScanner.readUri(resolver, Uri.parse(item.key))
        val local = staged[source.id]?.takeIf { it.exists() }
            ?: throw IllegalStateException("“${source.name}” is no longer available. Remove it and add it again.")
        val dir = File(context.cacheDir, "upload-view-${System.nanoTime()}")
        try {
            dir.mkdirs()
            val files = try {
                UploadScanner.extractArchiveEntries(local, source.name, passwords[source.id], setOf(item.key), dir) { }
            } catch (e: PasswordNeeded) {
                throw IllegalStateException("The password for “${source.name}” no longer works. Unlock it again.")
            }
            return files[item.key]?.readBytes() ?: throw IllegalStateException("Couldn’t open this file inside “${source.name}”.")
        } finally {
            runCatching { dir.deleteRecursively() }
        }
    }

    // ------------------------------------------------------------------ committing

    fun commit() {
        if (commitJob?.isActive == true) return
        val form = _commit.value
        val current = preview.value
        if (current.blocker != null || current.busy) return
        _error.value = null
        val sources = _sources.value
        val options = _options.value
        commitJob = viewModelScope.launch {
            val temp = File(context.cacheDir, "upload-${System.nanoTime()}")
            try {
                _stage.value = CommitStage.Checking
                val base = ensureBase()
                // Look at the branch again: it may have moved since the preview was made.
                val snapshot = gitHub.treeSnapshot(owner, name, base)
                val computed = compute(sources, options, snapshot) ?: throw IllegalStateException("That folder path isn’t valid.")
                val chosen = computed.rows.filter { it.path !in options.excluded }
                if (chosen.any { it.status == ChangeStatus.CONFLICT }) {
                    throw IllegalStateException("Some files clash with what is already in the repository. Untick them and try again.")
                }
                val toWrite = chosen.filter { it.status == ChangeStatus.NEW || it.status == ChangeStatus.MODIFIED }
                val toDelete = chosen.filter { it.status == ChangeStatus.DELETE }.map { it.path }
                if (toWrite.isEmpty() && toDelete.isEmpty()) {
                    throw IllegalStateException("There is nothing to commit. Everything already matches the repository.")
                }

                // Unpack only the archive entries that really changed, in one pass per archive.
                temp.mkdirs()
                val extracted = HashMap<Long, Map<String, File>>()
                val archives = sources.filter { it.kind == SourceKind.ARCHIVE && it.extract }
                val total = toWrite.count { w -> archives.any { it.id == w.item?.sourceId } }
                var prepared = 0
                for (archive in archives) {
                    val keys = toWrite.filter { it.item?.sourceId == archive.id }.mapTo(HashSet()) { it.item!!.key }
                    if (keys.isEmpty()) continue
                    val local = staged[archive.id]?.takeIf { it.exists() }
                        ?: throw IllegalStateException("“${archive.name}” is no longer available. Remove it and add it again.")
                    _stage.value = CommitStage.Preparing(prepared, total)
                    extracted[archive.id] = withContext(Dispatchers.IO) {
                        try {
                            UploadScanner.extractArchiveEntries(local, archive.name, passwords[archive.id], keys, temp) {
                                prepared++
                                _stage.value = CommitStage.Preparing(prepared, total)
                            }
                        } catch (e: PasswordNeeded) {
                            throw IllegalStateException("The password for “${archive.name}” no longer works. Unlock it again.")
                        }
                    }
                }

                val uploads = toWrite.map { row ->
                    val item = row.item!!
                    GitHubRepository.BlobUpload(row.path, item.sha!!, row.mode, item.size) {
                        withContext(Dispatchers.IO) {
                            val unpacked = extracted[item.sourceId]?.get(item.key)
                            val bytes = unpacked?.readBytes() ?: UploadScanner.readUri(resolver, Uri.parse(item.key))
                            if (UploadRules.gitBlobSha(bytes) != item.sha) {
                                throw IllegalStateException("“${row.path.substringAfterLast('/')}” changed after it was checked. Remove it and add it again.")
                            }
                            bytes
                        }
                    }
                }

                val added = toWrite.count { it.status == ChangeStatus.NEW }
                val modified = toWrite.size - added
                val message = form.fullMessage(suggest(chosen, sources))
                val createBranch = form.newBranch && !snapshot.empty
                _stage.value = CommitStage.Uploading(0, uploads.size)
                val sha = gitHub.commitSnapshot(
                    owner, name, snapshot,
                    createBranch = createBranch,
                    newBranchName = form.branchName,
                    message = message,
                    uploads = uploads,
                    deletes = toDelete,
                    onUploaded = { done ->
                        _stage.update { cur -> if (cur is CommitStage.Uploading && cur.done > done) cur else CommitStage.Uploading(done, uploads.size) }
                    },
                    onCommitting = { _stage.value = CommitStage.Committing },
                )
                val tagNote = gitHub.tagAfterCommit(owner, name, form.tag, sha)
                if (tagNote != null) _error.value = tagNote
                val target = if (createBranch) form.branchName.trim() else (baseBranch ?: snapshot.branch)
                _result.value = CommitResult(target, sha, added, modified, toDelete.size, toWrite.sumOf { it.size }, createBranch, message.lineSequence().first())
                if (createBranch && form.openPr) {
                    _events.tryEmit(EditorEvent.Saved(target, true, UploadRules.cleanDir(options.dir).orEmpty()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _error.value = e.toUserMessage()
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching { temp.deleteRecursively() }
                    _stage.value = null
                }
            }
        }
    }

    /** Stops an upload that is still sending files. Once the last step has started it can no longer be stopped. */
    fun cancelCommit() {
        if (_stage.value is CommitStage.Committing) return
        commitJob?.cancel()
    }

    /** After a successful commit: clear everything for another upload. */
    fun startOver() {
        _result.value = null
        _error.value = null
        clearAll()
        _commit.update { it.copy(message = "", branchName = suggestBranchName("upload")) }
        recheck()
    }

    private companion object {
        const val MAX_PREVIEW_BYTES = 400_000L
        val SELECTABLE = setOf(ChangeStatus.NEW, ChangeStatus.MODIFIED, ChangeStatus.CONFLICT, ChangeStatus.DELETE)
        val CHANGING = setOf(ChangeStatus.NEW, ChangeStatus.MODIFIED, ChangeStatus.DELETE)
    }
}
