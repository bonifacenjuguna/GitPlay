package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.CandidateFilter
import com.gitplay.app.data.ProjectCandidate
import com.gitplay.app.data.ProjectDetail
import com.gitplay.app.data.ProjectField
import com.gitplay.app.data.ProjectItem
import com.gitplay.app.data.ProjectOption
import com.gitplay.app.data.ProjectOwner
import com.gitplay.app.data.ProjectSummary
import com.gitplay.app.data.ProjectsAccessException
import com.gitplay.app.data.ProjectsClient
import com.gitplay.app.data.ProjectsOverview
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- All projects ----------

data class ProjectsUi(
    val overview: ProjectsOverview? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** GitHub refused for lack of permission (as opposed to a network problem). */
    val denied: Boolean = false,
    /** GitHub's own words for why it refused, shown under "Details". */
    val detail: String? = null,
    /** When [probed]: the permissions GitHub says this token has, or null if it lists none (a GitHub App token). */
    val scopes: String? = null,
    val probed: Boolean = false,
)

class ProjectsViewModel(
    private val client: ProjectsClient,
    private val token: () -> String? = { null },
    private val probe: suspend () -> String? = { null },
    /** Show only this owner's projects (an organization Space opens Projects scoped to it). Null shows everything. */
    val owner: String? = null,
) : ViewModel() {
    /** Read when the screen opens; the screen words its permission help by it. */
    val signIn: com.gitplay.app.data.SignInKind = com.gitplay.app.data.signInKind(token())
    private val _state = MutableStateFlow(ProjectsUi())
    val state: StateFlow<ProjectsUi> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** What happened to a bulk change, in words, for the screen's snackbar. */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init { load() }

    fun load() {
        _state.value = ProjectsUi(loading = true)
        fetch()
    }

    private fun mapProjects(transform: (ProjectSummary) -> ProjectSummary?) {
        _state.update { ui ->
            val o = ui.overview ?: return@update ui
            val groups = o.groups.map { g -> g.copy(projects = g.projects.mapNotNull(transform)) }.filter { it.projects.isNotEmpty() }
            ui.copy(overview = o.copy(groups = groups))
        }
    }

    private fun Throwable.writeMessage(what: String): String =
        if (this is ProjectsAccessException) "Changing projects needs the “project” permission. Sign out and back in to grant it."
        else "Couldn’t $what. ${toUserMessage()}"

    /** Closes or reopens projects on screen at once, and puts back any that GitHub refuses. */
    fun setClosed(ids: Collection<String>, closed: Boolean) {
        val targets = ids.toSet()
        if (targets.isEmpty()) return
        mapProjects { if (it.id in targets) it.copy(closed = closed) else it }
        viewModelScope.launch {
            val failed = HashSet<String>()
            var problem: Throwable? = null
            targets.forEach { id ->
                safeCall { client.setClosed(id, closed) }.onFailure { failed += id; problem = it }
            }
            if (failed.isNotEmpty()) {
                mapProjects { if (it.id in failed) it.copy(closed = !closed) else it }
                _messages.tryEmit(problem?.writeMessage(if (closed) "close the project" else "reopen the project") ?: "Couldn’t update the project.")
            }
        }
    }

    /** Deletes project boards. Gone from the list at once; anything GitHub refuses comes back with a refresh. */
    fun delete(ids: Collection<String>) {
        val targets = ids.toSet()
        if (targets.isEmpty()) return
        mapProjects { if (it.id in targets) null else it }
        viewModelScope.launch {
            var failed = 0
            var problem: Throwable? = null
            targets.forEach { id ->
                safeCall { client.delete(id) }.onFailure { failed++; problem = it }
            }
            if (failed > 0) {
                refresh()
                _messages.tryEmit(problem?.writeMessage("delete the project") ?: "Couldn’t delete the project.")
            } else {
                _messages.tryEmit(if (targets.size == 1) "Project deleted" else "${targets.size} projects deleted")
            }
        }
    }

    /** Pull to refresh: keeps what is on screen until the new answer arrives. */
    fun refresh() {
        _state.update { it.copy(refreshing = true, error = null, denied = false) }
        fetch()
    }

    /** Who a new project can belong to: you first, then your organizations. */
    suspend fun owners(): Result<List<ProjectOwner>> = safeCall { client.owners() }

    /** Creates the project, refreshes the list behind the sheet and hands back the new project's id. */
    suspend fun create(owner: ProjectOwner, title: String, description: String, isPublic: Boolean): Result<String> =
        safeCall { client.create(owner.id, title, description, isPublic) }.also { if (it.isSuccess) refresh() }

    private fun fetch() {
        viewModelScope.launch {
            val result = safeCall { client.overview() }
            val refusal = result.exceptionOrNull() as? ProjectsAccessException
            // Only when GitHub refused: ask it what this token can really do, so the screen can say so instead of guessing.
            val scopes = if (refusal != null) probe() else null
            result.fold(
                onSuccess = { all ->
                    val shown = owner?.let { o -> all.copy(groups = all.groups.filter { g -> g.login.equals(o, ignoreCase = true) }) } ?: all
                    _state.value = ProjectsUi(overview = shown, loading = false)
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(
                            loading = false, refreshing = false,
                            error = e.toUserMessage(), denied = refusal != null,
                            detail = refusal?.message?.takeIf { m -> m.isNotBlank() },
                            scopes = scopes, probed = refusal != null,
                        )
                    }
                },
            )
        }
    }
}

// ---------- One project ----------

/** A bulk move that happened, with where each card was before so it can be undone. */
data class MovedCards(val message: String, val field: ProjectField, val before: Map<String, String?>)

data class BoardUi(
    val detail: ProjectDetail? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val denied: Boolean = false,
)

class ProjectViewModel(private val client: ProjectsClient, val projectId: String) : ViewModel() {
    private val _state = MutableStateFlow(BoardUi())
    val state: StateFlow<BoardUi> = _state.asStateFlow()
    private val _groupId = MutableStateFlow<String?>(null)
    /** The single-select field the board is grouped by. Null means "pick Status, or the first one". */
    val groupId: StateFlow<String?> = _groupId.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init { load() }

    fun load() {
        _state.value = BoardUi(loading = true)
        fetch()
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        fetch()
    }

    fun groupBy(fieldId: String) { _groupId.value = fieldId }

    private fun fetch() {
        viewModelScope.launch {
            safeCall { client.project(projectId) }.fold(
                onSuccess = { _state.value = BoardUi(detail = it, loading = false) },
                onFailure = { e ->
                    val keep = _state.value.detail
                    if (keep != null) {
                        // A failed refresh leaves the board you were looking at in place.
                        _state.update { it.copy(refreshing = false) }
                        _messages.tryEmit("Couldn’t refresh. ${e.toUserMessage()}")
                    } else {
                        _state.value = BoardUi(loading = false, error = e.toUserMessage(), denied = e is ProjectsAccessException)
                    }
                },
            )
        }
    }

    /** Moves a card at once, and puts it back if GitHub says no. */
    fun move(item: ProjectItem, field: ProjectField, option: ProjectOption) {
        val before = item.values[field.id]
        if (before == option.id) return
        setValue(item.id, field.id, option.id)
        viewModelScope.launch {
            safeCall { client.setOption(projectId, item.id, field.id, option.id) }.fold(
                onSuccess = { _messages.tryEmit("Moved to ${option.name}") },
                onFailure = { e ->
                    setValue(item.id, field.id, before)
                    _messages.tryEmit(
                        if (e is ProjectsAccessException) "Moving cards needs the “project” permission. Sign out and back in to grant it."
                        else "Couldn’t move the card. ${e.toUserMessage()}",
                    )
                },
            )
        }
    }

    // ----- Adding and removing cards -----

    private fun Throwable.writeMessage(): String =
        if (this is ProjectsAccessException) "Changing a project needs the “project” permission. Sign out and back in to grant it."
        else toUserMessage()

    /** Issues and pull requests to pick from. Blank text lists what you have been working on. */
    suspend fun candidates(text: String, filter: CandidateFilter): Result<List<ProjectCandidate>> =
        safeCall { client.candidates(text, filter) }

    /**
     * Adds an existing issue or pull request, into [option] of [field] when given. The card shows on the board at once.
     * The write is not cancelled if the sheet is closed while it runs.
     */
    suspend fun addExisting(c: ProjectCandidate, field: ProjectField?, option: ProjectOption?): Result<Unit> =
        withContext(NonCancellable) {
            safeCall { client.addExisting(projectId, c, field, option) }.fold(
                onSuccess = { insert(it, option); Result.success(Unit) },
                onFailure = { Result.failure(IllegalStateException(it.writeMessage())) },
            )
        }

    /** Adds a quick draft card (a note that is not an issue). */
    suspend fun addDraft(title: String, body: String, field: ProjectField?, option: ProjectOption?): Result<Unit> =
        withContext(NonCancellable) {
            safeCall { client.addDraft(projectId, title, body, field, option) }.fold(
                onSuccess = { insert(it, option); Result.success(Unit) },
                onFailure = { Result.failure(IllegalStateException(it.writeMessage())) },
            )
        }

    private fun insert(item: ProjectItem, option: ProjectOption?) {
        _state.update { ui ->
            val d = ui.detail ?: return@update ui
            // Adding something that is already there (say from another device) must not show it twice.
            if (d.items.any { it.id == item.id }) ui
            else ui.copy(detail = d.copy(items = d.items + item, total = d.total + 1))
        }
        if (option != null && item.values.isEmpty()) {
            _messages.tryEmit("Added, but it couldn’t go to ${option.name}. Use ⋮ on the card to move it.")
        }
    }

    /** Takes the card off the board at once, and puts it back where it was if GitHub says no. */
    fun remove(item: ProjectItem) {
        val index = _state.value.detail?.items?.indexOfFirst { it.id == item.id } ?: return
        if (index < 0) return
        _state.update { ui ->
            val d = ui.detail ?: return@update ui
            ui.copy(detail = d.copy(items = d.items.filter { it.id != item.id }, total = maxOf(d.total - 1, 0)))
        }
        viewModelScope.launch {
            safeCall { client.removeItem(projectId, item.id) }.fold(
                onSuccess = { _messages.tryEmit("Removed from the project") },
                onFailure = { e ->
                    _state.update { ui ->
                        val d = ui.detail ?: return@update ui
                        if (d.items.any { it.id == item.id }) ui
                        else ui.copy(detail = d.copy(
                            items = d.items.toMutableList().also { it.add(index.coerceAtMost(it.size), item) },
                            total = d.total + 1,
                        ))
                    }
                    _messages.tryEmit("Couldn’t remove the card. ${e.writeMessage()}")
                },
            )
        }
    }

    // ----- Several cards at once -----

    private val _moved = MutableSharedFlow<MovedCards>(extraBufferCapacity = 4)
    val moved: SharedFlow<MovedCards> = _moved.asSharedFlow()

    /** Moves every card in [ids] to [option] of [field]; null means no value. */
    fun moveAll(ids: Collection<String>, field: ProjectField, option: ProjectOption?) {
        val before = _state.value.detail?.items.orEmpty()
            .filter { it.id in ids && it.values[field.id] != option?.id }
            .associate { it.id to it.values[field.id] }
        if (before.isEmpty()) return
        viewModelScope.launch {
            val failed = write(field, before.keys.associateWith { option?.id }, before)
            val done = before - failed
            if (done.isNotEmpty()) {
                val count = if (done.size == 1) "1 card" else "${done.size} cards"
                val where = option?.name ?: "No ${field.name}"
                val missed = if (failed.isEmpty()) "" else " (${failed.size} failed)"
                _moved.tryEmit(MovedCards("Moved $count to $where$missed", field, done))
            }
        }
    }

    fun undoMove(move: MovedCards) {
        val now = _state.value.detail?.items.orEmpty().associate { it.id to it.values[move.field.id] }
        viewModelScope.launch { write(move.field, move.before, now) }
    }

    /** Shows [targets] at once, sends them one by one, puts back what GitHub refuses and returns those ids. */
    private suspend fun write(field: ProjectField, targets: Map<String, String?>, previous: Map<String, String?>): Set<String> {
        targets.forEach { (id, option) -> setValue(id, field.id, option) }
        val failed = HashSet<String>()
        var problem: Throwable? = null
        withContext(NonCancellable) {
            for ((id, option) in targets) {
                // A refused permission will refuse every card, so stop asking.
                if (problem is ProjectsAccessException) { failed += id; continue }
                safeCall {
                    if (option == null) client.clearOption(projectId, id, field.id)
                    else client.setOption(projectId, id, field.id, option)
                }.onFailure { failed += id; problem = it }
            }
        }
        failed.forEach { setValue(it, field.id, previous[it]) }
        problem?.let { _messages.tryEmit("Couldn’t move ${if (failed.size == 1) "a card" else "${failed.size} cards"}. ${it.writeMessage()}") }
        return failed
    }

    /** Takes several cards off the board. The ones GitHub refuses go back where they were. */
    fun removeAll(ids: Collection<String>) {
        val original = _state.value.detail?.items ?: return
        val targets = original.map { it.id }.filter { it in ids }
        if (targets.isEmpty()) return
        _state.update { ui ->
            val d = ui.detail ?: return@update ui
            ui.copy(detail = d.copy(items = d.items.filterNot { it.id in targets }, total = maxOf(d.total - targets.size, 0)))
        }
        viewModelScope.launch {
            val failed = HashSet<String>()
            var problem: Throwable? = null
            withContext(NonCancellable) {
                for (id in targets) {
                    if (problem is ProjectsAccessException) { failed += id; continue }
                    safeCall { client.removeItem(projectId, id) }.onFailure { failed += id; problem = it }
                }
            }
            if (failed.isEmpty()) {
                _messages.tryEmit(if (targets.size == 1) "Removed from the project" else "Removed ${targets.size} cards")
            } else {
                _state.update { ui ->
                    val d = ui.detail ?: return@update ui
                    val have = d.items.map { it.id }.toSet()
                    val items = original.filter { it.id in failed || it.id in have } +
                        d.items.filter { c -> original.none { it.id == c.id } }
                    ui.copy(detail = d.copy(items = items, total = d.total + failed.count { it !in have }))
                }
                _messages.tryEmit("Couldn’t remove ${failed.size} of ${targets.size}. ${problem?.writeMessage().orEmpty()}")
            }
        }
    }

    private fun setValue(itemId: String, fieldId: String, optionId: String?) {
        _state.update { ui ->
            val d = ui.detail ?: return@update ui
            ui.copy(detail = d.copy(items = d.items.map { i ->
                if (i.id != itemId) i
                else i.copy(values = if (optionId == null) i.values - fieldId else i.values + (fieldId to optionId))
            }))
        }
    }
}

// ---------- Board maths (pure, so the screen only draws) ----------

class BoardColumn(val option: ProjectOption?, val title: String, val items: List<ProjectItem>)

/** The field the board groups by: the chosen one, else "Status", else the first single-select field, else none. */
fun ProjectDetail.groupField(chosen: String?): ProjectField? =
    fields.firstOrNull { it.id == chosen }
        ?: fields.firstOrNull { it.name.equals("status", ignoreCase = true) }
        ?: fields.firstOrNull()

/** One column per option of [field] (in GitHub's order), plus "No <field>" when some cards have no value. */
fun boardColumns(detail: ProjectDetail, field: ProjectField?, query: String): List<BoardColumn> {
    val q = query.trim()
    val items = if (q.isEmpty()) detail.items else detail.items.filter { it.matches(q) }
    if (field == null) return listOf(BoardColumn(null, "All items", items))
    val known = field.options.map { it.id }.toSet()
    val columns = field.options.map { option ->
        BoardColumn(option, option.name, items.filter { it.values[field.id] == option.id })
    }
    val loose = items.filter { it.values[field.id] !in known }
    return if (loose.isEmpty()) columns else columns + BoardColumn(null, "No ${field.name}", loose)
}

private fun ProjectItem.matches(q: String): Boolean =
    title.contains(q, ignoreCase = true) ||
        (repo?.contains(q, ignoreCase = true) == true) ||
        (number != null && "#$number".contains(q, ignoreCase = true)) ||
        labels.any { it.name.contains(q, ignoreCase = true) } ||
        assignees.any { it.first.contains(q, ignoreCase = true) }
