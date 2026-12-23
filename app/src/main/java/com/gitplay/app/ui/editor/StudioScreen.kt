@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.editor

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LanguageBar
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SectionHeader
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.glass
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.downloads.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A starting point in Studio: what the file is called and what it begins with (see [starterFor]). */
private class Starter(val label: String, val file: String)

private val Starters = listOf(
    Starter("Note", "notes.txt"),
    Starter("Markdown", "README.md"),
    Starter("Web page", "index.html"),
    Starter("JSON", "data.json"),
    Starter("Script", "script.sh"),
    Starter("Python", "main.py"),
    Starter("Config", "config.yml"),
)

private class NewFileRequest(val name: String, val text: String?, val project: String?)

/**
 * Studio: the editor's home, a tab inside Work next to Issues and Pull requests.
 *
 * - Pick up where you left off, with a peek at the file and a note when an unsaved draft is waiting.
 * - Start from a template, from the clipboard, or from a project starter (web page, Python, notes).
 * - Pin the files you keep coming back to, and group files into projects.
 * - Search, filter by kind and sort everything you have written.
 *
 * Files stay in Downloads/GitPlay, so they also show up in Downloads. Only the pins and project groups are stored
 * separately (see [StudioStore]).
 */
@Composable
fun StudioPane(actions: Actions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var files by remember { mutableStateOf<List<StudioFile>>(emptyList()) }
    var drafts by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loaded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var state by remember { mutableStateOf(StudioStore.load(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var kindName by rememberSaveable { mutableStateOf(StudioKind.ALL.name) }
    var resumeUri by remember { mutableStateOf(StudioStore.resume(context)) }
    var sort by remember { mutableStateOf(StudioStore.sort(context)) }
    var sortMenu by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf("") }

    var newFile by remember { mutableStateOf<NewFileRequest?>(null) }
    var newProject by remember { mutableStateOf<String?>(null) } // the Uri to add to it, or "" for none
    var openProject by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<StudioFile?>(null) }
    var deleting by remember { mutableStateOf<StudioFile?>(null) }
    var grouping by remember { mutableStateOf<StudioFile?>(null) }

    fun commit(next: StudioState) {
        state = next
        StudioStore.save(context, next)
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    // Coming back from the editor, everything shows what you just worked on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    LaunchedEffect(refresh) {
        val result = withContext(Dispatchers.IO) { loadStudio(context) }
        files = result.first
        drafts = result.second
        resumeUri = StudioStore.resume(context)
        now = System.currentTimeMillis()
        loaded = true
    }

    val kind = remember(kindName) { runCatching { StudioKind.valueOf(kindName) }.getOrDefault(StudioKind.ALL) }
    val byUri = remember(files) { files.associateBy { it.uri } }
    val shown = remember(files, kind, query, sort) { files.matching(kind, query).ordered(sort) }
    // "Continue where you left off" is only for work that is really unfinished: a file that was left open, or one
    // with unsaved changes. Once a file is saved and closed it is just another file in the list.
    val latest = remember(files, drafts, resumeUri) {
        files.firstOrNull { it.uri == resumeUri } ?: files.filter { it.uri in drafts }.maxByOrNull { it.edited }
    }
    val pinned = remember(files, state) { state.pinned.mapNotNull { byUri[it] } }
    val mix = remember(files) { languageMix(files) }

    // A short look inside the file you were last in.
    LaunchedEffect(latest?.uri, latest?.edited) {
        val top = latest
        preview = if (top == null || top.file.bytes > 256 * 1024) "" else {
            val read = Downloads.readText(context, top.file)
            if (read is Downloads.ReadOutcome.Ok) previewOf(read.file.text) else ""
        }
    }

    // ----- dialogs -----

    newFile?.let { req ->
        NewFileDialog(
            initial = req.name,
            content = req.text,
            onDismiss = { newFile = null },
            onCreated = { uri ->
                newFile = null
                req.project?.let { id -> commit(state.addFiles(id, listOf(uri))) }
                actions.textEditor(uri)
            },
        )
    }

    newProject?.let { addUri ->
        NewProjectDialog(
            existing = state.projects.map { it.name },
            onDismiss = { newProject = null },
            onCreate = { name, kit ->
                newProject = null
                scope.launch {
                    val taken = withContext(Dispatchers.IO) { Downloads.list(context).map { it.name } }
                    val made = mutableListOf<String>()
                    var failed = false
                    for (k in kitFiles(kit, name, taken)) {
                        val d = Downloads.createText(context, k.name, k.text)
                        if (d != null) made += d.uri else failed = true
                    }
                    if (failed) toast("Some starter files couldn’t be created.")
                    val (next, project) = state.addProject(name, made + listOfNotNull(addUri.ifEmpty { null }), System.currentTimeMillis())
                    commit(next)
                    refresh++
                    openProject = project.id
                }
            },
        )
    }

    renaming?.let { sf ->
        val names = remember { Downloads.list(context).map { it.name } }
        NameDialog(
            title = "Rename file",
            initial = sf.name,
            confirm = "Rename",
            existing = names,
            ignore = sf.name,
            onConfirm = { new ->
                renaming = null
                if (new != sf.name) scope.launch {
                    when (val r = Downloads.rename(context, sf.file, new)) {
                        is Downloads.RenameOutcome.Renamed -> {
                            if (r.download.uri != sf.uri) {
                                EditorDrafts.move(context, sf.uri, r.download.uri)
                                commit(state.move(sf.uri, r.download.uri))
                            }
                            refresh++
                        }
                        is Downloads.RenameOutcome.Failed -> toast(r.reason)
                    }
                }
            },
            onDismiss = { renaming = null },
        )
    }

    deleting?.let { sf ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${sf.name}?") },
            text = { Text("It is removed from your phone and from any project. Text files can be restored from Trash; files too large to open here can’t.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        // Keep the text first; if that fails the file stays.
                        val trash = (context.applicationContext as com.gitplay.app.GitPlayApp).container.trash
                        val read = Downloads.readText(context, sf.file)
                        if (read is Downloads.ReadOutcome.Ok) {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    trash.add(
                                        com.gitplay.app.data.TrashItem(kind = com.gitplay.app.data.TrashKind.DEVICE_FILE, title = sf.name, path = sf.name),
                                        listOf(encodeText(read.file.text, read.file.ending, read.file.bom)),
                                    )
                                }.isSuccess
                            }
                            if (!saved) { toast("Couldn’t copy it to the trash, so it wasn’t deleted"); return@launch }
                        }
                        withContext(Dispatchers.IO) { Downloads.delete(context, sf.file) }
                        EditorDrafts.delete(context, sf.uri)
                        commit(state.forget(sf.uri))
                        refresh++
                    }
                }) { Text("Delete", color = scheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }

    grouping?.let { sf ->
        GroupDialog(
            file = sf,
            state = state,
            onToggle = { id ->
                commit(if (sf.uri in (state.project(id)?.files ?: emptyList())) state.removeFile(id, sf.uri) else state.addFiles(id, listOf(sf.uri)))
            },
            onNewProject = { grouping = null; newProject = sf.uri },
            onDismiss = { grouping = null },
        )
    }

    state.project(openProject)?.let { project ->
        ProjectSheet(
            project = project,
            files = files,
            drafts = drafts,
            now = now,
            onClose = { openProject = null },
            onOpen = { uri -> actions.textEditor(uri) },
            onNewFile = { newFile = NewFileRequest("untitled.txt", null, project.id) },
            onAdd = { uris -> commit(state.addFiles(project.id, uris)) },
            onRemove = { uri -> commit(state.removeFile(project.id, uri)) },
            onRename = { name -> commit(state.renameProject(project.id, name)) },
            onDelete = { openProject = null; commit(state.deleteProject(project.id)) },
            otherNames = state.projects.filter { it.id != project.id }.map { it.name },
            onRepository = {
                scope.launch {
                    val store = (context.applicationContext as com.gitplay.app.GitPlayApp).container.localRepos
                    val made = withContext(Dispatchers.IO) {
                        runCatching {
                            val base = project.name.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-', '.').ifEmpty { "project" }.take(90)
                            var candidate = base
                            var n = 2
                            while (store.nameProblem(candidate) != null) candidate = "$base-${n++}"
                            val repo = store.create(candidate)
                            val members = Downloads.list(context).filter { it.uri in project.files }
                            for (d in members) {
                                context.contentResolver.openInputStream(android.net.Uri.parse(d.uri))?.use { store.import(repo.id, d.name, it) }
                            }
                            repo.id
                        }
                    }
                    openProject = null
                    made.fold(onSuccess = { actions.localRepo(it) }, onFailure = { toast(it.message ?: "Couldn’t create the repository") })
                }
            },
        )
    }

    // ----- actions -----

    val paste: () -> Unit = {
        val text = runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
        when {
            text.isNullOrBlank() -> toast("Nothing to paste. Copy some text first.")
            text.length > 1_000_000 -> toast("That is too much text to paste (over 1 MB).")
            else -> {
                val taken = Downloads.list(context).map { it.name }
                newFile = NewFileRequest(uniqueName(guessClipName(text), taken), normalizeNewlines(text), null)
            }
        }
    }

    val duplicate: (StudioFile) -> Unit = { sf ->
        scope.launch {
            val read = Downloads.readText(context, sf.file)
            if (read is Downloads.ReadOutcome.Ok) {
                val names = withContext(Dispatchers.IO) { Downloads.list(context).map { it.name } }
                val made = Downloads.createText(context, copyName(sf.name, names), read.file.text, read.file.ending, read.file.bom)
                if (made != null) {
                    var next = state
                    state.projectsOf(sf.uri).forEach { next = next.addFiles(it.id, listOf(made.uri)) }
                    commit(next)
                    refresh++
                    toast("Duplicated as ${made.name}")
                } else {
                    toast("Couldn’t duplicate the file.")
                }
            } else {
                toast("Couldn’t read the file.")
            }
        }
    }

    val fileRow: @Composable (StudioFile, Boolean) -> Unit = { sf, isPinned ->
        FileRow(
            file = sf,
            now = now,
            pinned = isPinned,
            draft = sf.uri in drafts,
            project = state.projectsOf(sf.uri).firstOrNull()?.name,
            onOpen = { actions.textEditor(sf.uri) },
        ) {
            FileMenu(
                pinned = isPinned,
                onOpen = { actions.textEditor(sf.uri) },
                onPin = { commit(state.togglePin(sf.uri)) },
                onGroup = { grouping = sf },
                onDuplicate = { duplicate(sf) },
                onRename = { renaming = sf },
                onOther = { Downloads.openElsewhere(context, sf.file) },
                onDelete = { deleting = sf },
            )
        }
    }

    // ----- sections -----

    val top: LazyListScope.() -> Unit = {
        if (latest != null) {
            item(key = "continue") {
                ContinueCard(latest, now, latest.uri in drafts, preview, Modifier.padding(horizontal = ScreenPadding).padding(top = 8.dp)) {
                    actions.textEditor(latest.uri)
                }
            }
        }
        item(key = "new") {
            Row(
                Modifier.padding(horizontal = ScreenPadding).padding(top = 12.dp).fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CreateTile("New file", "Saved on this phone", Ic.FilePlus, Modifier.weight(1f).fillMaxHeight()) {
                    newFile = NewFileRequest("untitled.txt", null, null)
                }
                CreateTile("New project", "Group files together", Ic.Add, Modifier.weight(1f).fillMaxHeight()) { newProject = "" }
            }
        }
        item(key = "startLabel") { SectionHeader("Start with") }
        item(key = "start") {
            LazyRow(contentPadding = PaddingValues(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "clipboard") {
                    Pill({ Icon(painterResource(Ic.Clipboard), null, Modifier.size(24.dp), tint = scheme.primary) }, "Clipboard", "paste as a file", paste)
                }
                items(Starters, key = { it.file }) { s ->
                    Pill({ FileTypeIcon(s.file, isDir = false, size = 24.dp) }, s.label, s.file) {
                        newFile = NewFileRequest(s.file, null, null)
                    }
                }
                item(key = "repository") {
                    Pill({ Icon(painterResource(Ic.GitHub), null, Modifier.size(24.dp), tint = scheme.onSurfaceVariant) }, "Repository", "on GitHub") { actions.newRepo() }
                }
                item(key = "files") {
                    Pill({ Icon(painterResource(Ic.Folder), null, Modifier.size(24.dp), tint = scheme.primary) }, "Files", "on this phone") { actions.studioFiles() }
                }
            }
        }
        if (pinned.isNotEmpty()) {
            item(key = "pinnedLabel") { SectionHeader("Pinned") }
            item(key = "pinned") {
                LazyRow(contentPadding = PaddingValues(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(pinned, key = { it.uri }) { sf -> PinnedTile(sf, now) { actions.textEditor(sf.uri) } }
                }
            }
        }
        item(key = "projectsLabel") {
            SectionHeader("Projects", action = {
                IconButton(onClick = { newProject = "" }) { Icon(painterResource(Ic.Add), "New project", Modifier.size(22.dp)) }
            })
        }
        item(key = "projects") {
            if (state.projects.isEmpty()) {
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().clip(shape).glass(shape, tint = 0.5f)
                        .clickable { newProject = "" }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painterResource(Ic.Folder), null, Modifier.size(24.dp), tint = scheme.primary)
                    Column {
                        Text("Group files into projects", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "A web page and its styles, a script and its notes: all in one place.",
                            style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.projects, key = { it.id }) { p ->
                        ProjectCard(p.name, p.files.size) { openProject = p.id }
                    }
                }
            }
        }
        if (files.size >= 2) {
            item(key = "overview") {
                Column(Modifier.padding(horizontal = ScreenPadding).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatStrip(
                        listOf(
                            files.size.toString() to "files",
                            formatSize(files.sumOf { it.file.bytes.coerceAtLeast(0L) }) to "written",
                            state.projects.size.toString() to "projects",
                        ),
                        compact = true,
                    )
                    if (mix.isNotEmpty()) LanguageBar(mix)
                }
            }
        }
    }

    val list: LazyListScope.() -> Unit = {
        item(key = "filesLabel") {
            SectionHeader("Files", action = {
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort files", Modifier.size(22.dp)) }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        StudioSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label) },
                                onClick = { sort = s; StudioStore.setSort(context, s); sortMenu = false },
                                trailingIcon = { if (sort == s) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            })
        }
        if (files.isNotEmpty()) {
            item(key = "search") { SearchField(query, { query = it }, "Search ${plural(files.size, "file")}") }
            item(key = "chips") {
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val kinds = StudioKind.entries.filter { it == StudioKind.ALL || it == kind || files.countOf(it) > 0 }
                        items(kinds, key = { it.name }) { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kindName = k.name },
                                label = { Text(if (k == StudioKind.ALL) "All ${files.size}" else "${k.label} ${files.countOf(k)}") },
                            )
                        }
                    }
                }
            }
        }
        when {
            loaded && files.isEmpty() -> item(key = "empty") {
                MessageState(
                    icon = painterResource(Ic.File),
                    title = "Nothing here yet",
                    message = "Start a file above, paste from the clipboard, or use “Open in Studio” on a file in a repository.",
                )
            }
            loaded && shown.isEmpty() -> item(key = "none") {
                MessageState(
                    icon = painterResource(Ic.Filter),
                    title = "No files match",
                    message = "Try another word, or switch the filter back to All.",
                    actionLabel = "Clear search",
                    onAction = { query = ""; kindName = StudioKind.ALL.name },
                )
            }
            else -> items(shown, key = { it.uri }) { sf ->
                Box(Modifier.animateItem()) { fileRow(sf, sf.uri in state.pinned) }
            }
        }
    }

    BoxWithConstraints(modifier) {
        val bottom = PaddingValues(bottom = navBarClearance())
        if (maxWidth >= 600.dp) {
            // Two side-by-side panes: start things on the left, your files on the right. Each pane scrolls on its
            // own and is clipped to its own width, so rows never run into the neighbour; the pair is centred and
            // capped on very wide screens instead of stretching edge to edge.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier.fillMaxHeight().widthIn(max = 1100.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LazyColumn(Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentPadding = bottom) { top() }
                    LazyColumn(Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentPadding = bottom) { list() }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) { top(); list() }
        }
    }
}

/** Every text file in Downloads/GitPlay that still exists, with when it was last changed, and which have an unsaved draft. */
private fun loadStudio(context: Context): Pair<List<StudioFile>, Set<String>> {
    val found = Downloads.list(context)
        .filter { isKnownText(it.name) }
        .filter { Downloads.exists(context, it) }
        .map { d -> StudioFile(d, Downloads.stamp(context, d).second.takeIf { it > 0 } ?: d.at) }
    return found to found.filter { EditorDrafts.has(context, it.uri) }.map { it.uri }.toSet()
}

// ---------- Pieces ----------

@Composable
private fun CreateTile(title: String, detail: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).glass(shape).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A quick-start chip: an icon, a name and a short hint, in the same glass as the tiles. */
@Composable
private fun Pill(icon: @Composable () -> Unit, label: String, hint: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.clip(shape).glass(shape, tint = 0.5f).clickable(onClickLabel = label, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                hint, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}

/** Where you left off: the file, when you edited it, a peek at its first lines, and a note about an unsaved draft. */
@Composable
private fun ContinueCard(file: StudioFile, now: Long, draft: Boolean, preview: String, modifier: Modifier, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).glass(shape).clickable(onClickLabel = "Open ${file.name}", onClick = onOpen).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FileTypeIcon(file.name, isDir = false, size = 32.dp)
            Column(Modifier.weight(1f)) {
                Text("Continue where you left off", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Text(
                    file.name, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Edited ${agoText(now, file.edited)} · ${languageOf(file.name)}",
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1,
                )
            }
            Icon(painterResource(Ic.Play), null, Modifier.size(22.dp), tint = scheme.primary)
        }
        if (preview.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(scheme.onSurface.copy(alpha = 0.06f)).padding(10.dp)) {
                Text(
                    preview, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (draft) Tag("Unsaved draft waiting", accent = scheme.tertiary, icon = Ic.History)
    }
}

@Composable
private fun PinnedTile(file: StudioFile, now: Long, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(150.dp).clip(shape).glass(shape, tint = 0.5f).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            FileTypeIcon(file.name, isDir = false, size = 24.dp)
            Icon(painterResource(Ic.PinFilled), null, Modifier.size(14.dp), tint = scheme.primary)
        }
        Text(file.name, style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(agoText(now, file.edited), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun ProjectCard(name: String, count: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(150.dp).clip(shape).glass(shape, tint = 0.5f).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(Ic.Folder), null, Modifier.size(24.dp), tint = scheme.primary)
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(plural(count, "file"), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/** One file in a list: icon, name, when and how big, a "draft" note, and a slot for what sits on the right. */
@Composable
private fun FileRow(
    file: StudioFile,
    now: Long,
    pinned: Boolean,
    draft: Boolean,
    project: String?,
    onOpen: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val meta = listOfNotNull(
        agoText(now, file.edited).ifEmpty { null },
        formatSize(file.file.bytes.coerceAtLeast(0L)),
        languageOf(file.name),
        project,
    ).joinToString(" · ")
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = ScreenPadding, end = 4.dp).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FileTypeIcon(file.name, isDir = false, size = 28.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        file.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (pinned) Icon(painterResource(Ic.PinFilled), "Pinned", Modifier.size(12.dp), tint = scheme.primary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        meta, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (draft) Tag("Draft", accent = scheme.tertiary)
                }
            }
            trailing()
        }
        HorizontalDivider(Modifier.padding(horizontal = ScreenPadding), color = scheme.outlineVariant)
    }
}

@Composable
private fun FileMenu(
    pinned: Boolean,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onGroup: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onOther: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    @Composable
    fun Item(label: String, icon: @Composable () -> Unit, tint: Boolean = false, action: () -> Unit) {
        DropdownMenuItem(
            text = { Text(label, color = if (tint) scheme.error else scheme.onSurface) },
            onClick = { open = false; action() },
            leadingIcon = icon,
        )
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More for this file") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Item("Open", { Icon(painterResource(Ic.Code), null, Modifier.size(20.dp)) }, action = onOpen)
            Item(
                if (pinned) "Unpin" else "Pin to top",
                { Icon(painterResource(if (pinned) Ic.PinOutline else Ic.PinFilled), null, Modifier.size(20.dp)) },
                action = onPin,
            )
            Item("Add to project…", { Icon(painterResource(Ic.Folder), null, Modifier.size(20.dp)) }, action = onGroup)
            Item("Duplicate", { Icon(painterResource(Ic.Copy), null, Modifier.size(20.dp)) }, action = onDuplicate)
            Item("Rename", { Icon(Icons.Default.Edit, null, Modifier.size(20.dp)) }, action = onRename)
            Item("Open with other apps", { Icon(painterResource(Ic.OpenNew), null, Modifier.size(20.dp)) }, action = onOther)
            Item("Delete", { Icon(Icons.Default.Delete, null, Modifier.size(20.dp), tint = scheme.error) }, tint = true, action = onDelete)
        }
    }
}

// ---------- Projects ----------

@Composable
private fun NewProjectDialog(existing: List<String>, onDismiss: () -> Unit, onCreate: (String, ProjectKit) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kit by remember { mutableStateOf(ProjectKit.EMPTY) }
    val focus = remember { FocusRequester() }
    val problem = remember(name, existing) { projectNameProblem(name, existing) }
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New project") },
        text = {
            val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                delay(200) // the dialog window needs focus before the keyboard will open
                focus.requestFocus()
                keyboard?.show()
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name") },
                    isError = problem != null && name.isNotBlank(),
                    supportingText = { Text(if (name.isBlank()) "Like “Portfolio” or “Scripts”" else problem ?: "Files stay in Downloads/GitPlay") },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Text("Start with", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                ProjectKit.entries.forEach { k ->
                    Row(
                        Modifier.fillMaxWidth().clickable { kit = k }.heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = kit == k, onClick = null)
                        Column {
                            Text(k.label, style = MaterialTheme.typography.bodyMedium)
                            Text(k.hint, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name.trim(), kit) }, enabled = problem == null) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tick the projects a file belongs to. Changes apply at once. */
@Composable
private fun GroupDialog(file: StudioFile, state: StudioState, onToggle: (String) -> Unit, onNewProject: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to project") },
        text = {
            Column {
                Text(file.name, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.projects.isEmpty()) {
                    Text("You have no projects yet.", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(state.projects, key = { it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggle(p.id) }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(checked = file.uri in p.files, onCheckedChange = null)
                            Icon(painterResource(Ic.Folder), null, Modifier.size(20.dp), tint = scheme.primary)
                            Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                TextButton(onClick = onNewProject) { Text("New project…") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun ProjectSheet(
    project: StudioProject,
    files: List<StudioFile>,
    drafts: Set<String>,
    now: Long,
    otherNames: List<String>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onNewFile: () -> Unit,
    onAdd: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRepository: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Studio's own list holds text files only; a project can also hold images and other imports.
    val everything = androidx.compose.ui.platform.LocalContext.current.let { c -> remember(project, files) { Downloads.list(c) } }
    val members = remember(project, files, everything) {
        project.files.mapNotNull { uri -> files.firstOrNull { it.uri == uri } ?: everything.firstOrNull { it.uri == uri }?.let { StudioFile(it, 0L) } }
    }
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    if (adding) {
        val candidates = files.filter { it.uri !in project.files }.ordered(StudioSort.RECENT)
        PickFilesDialog(candidates, onDismiss = { adding = false }, onAdd = { adding = false; onAdd(it) })
    }
    if (renaming) {
        ProjectNameDialog(project.name, otherNames, onDismiss = { renaming = false }, onConfirm = { renaming = false; onRename(it) })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete “${project.name}”?") },
            text = { Text("Only the group is removed. Its files stay on your phone.") },
            confirmButton = { TextButton(onClick = { deleting = false; onDelete() }) { Text("Delete", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val importScope = androidx.compose.runtime.rememberCoroutineScope()
    val importPick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) importScope.launch {
            val added = uris.mapNotNull { uri ->
                val name = Downloads.displayName(context, uri) ?: "file"
                Downloads.importFile(context, name, uri)?.uri
            }
            if (added.isNotEmpty()) onAdd(added)
            if (added.size < uris.size) android.widget.Toast.makeText(context, "Some files couldn’t be imported", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close project") }
                Icon(painterResource(Ic.Folder), null, Modifier.size(28.dp), tint = scheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(project.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${plural(members.size, "file")} · ${formatSize(members.sumOf { it.file.bytes.coerceAtLeast(0L) })}",
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More for this project") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename project") },
                            onClick = { menu = false; renaming = true },
                            leadingIcon = { Icon(Icons.Default.Edit, null, Modifier.size(20.dp)) },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete project", color = scheme.error) },
                            onClick = { menu = false; deleting = true },
                            leadingIcon = { Icon(Icons.Default.Delete, null, Modifier.size(20.dp), tint = scheme.error) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onNewFile, Modifier.weight(1f)) {
                    Icon(painterResource(Ic.FilePlus), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New file")
                }
                OutlinedButton(onClick = { adding = true }, Modifier.weight(1f)) { Text("Add files") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importPick.launch(arrayOf("*/*")) }, Modifier.weight(1f)) { Text("Import from phone") }
                OutlinedButton(onClick = onRepository, Modifier.weight(1f), enabled = members.isNotEmpty()) { Text("Make repository") }
            }
            if (members.isEmpty()) {
                Text(
                    "No files yet. Create one, or add files you already have.",
                    Modifier.padding(horizontal = ScreenPadding, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(Modifier.weight(1f)) {
                    items(members, key = { it.uri }) { sf ->
                        FileRow(sf, now, pinned = false, draft = sf.uri in drafts, project = null, onOpen = { if (isKnownText(sf.name)) onOpen(sf.uri) else Downloads.openElsewhere(context, sf.file) }) {
                            IconButton(onClick = { onRemove(sf.uri) }) { Icon(Icons.Default.Close, "Remove ${sf.name} from the project") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

@Composable
private fun ProjectNameDialog(initial: String, others: List<String>, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val problem = remember(name, others) { projectNameProblem(name, others, ignore = initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename project") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                isError = problem != null,
                supportingText = { Text(problem ?: "Files stay where they are") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = problem == null) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Choose files that are not in the project yet. */
@Composable
private fun PickFilesDialog(candidates: List<StudioFile>, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add files") },
        text = {
            if (candidates.isEmpty()) {
                Text("Every file is already in this project.", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(candidates, key = { it.uri }) { sf ->
                        val on = sf.uri in picked
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (on) picked - sf.uri else picked + sf.uri }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            FileTypeIcon(sf.name, isDir = false, size = 22.dp)
                            Text(
                                sf.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface,
                                fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(candidates.map { it.uri }.filter { it in picked }) }, enabled = picked.isNotEmpty()) {
                Text(if (picked.isEmpty()) "Add" else "Add ${picked.size}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Asks for a name, creates the file with a starter for its type, and reports its Uri through [onCreated]. The dialog stays
 * up until the file exists; the caller closes it from [onCreated] or [onDismiss].
 */
@Composable
fun NewFileDialog(
    initial: String = "untitled.txt",
    onDismiss: () -> Unit,
    onCreated: (uri: String) -> Unit,
    /** What the file starts with. Null means the starter for its type (see [starterFor]). */
    content: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val names = remember { Downloads.list(context).map { it.name } }
    var busy by remember { mutableStateOf(false) }
    NameDialog(
        title = "New file",
        initial = initial,
        confirm = "Create",
        existing = names,
        ignore = null,
        onConfirm = { name ->
            if (!busy) scope.launch {
                busy = true
                val made = Downloads.createText(context, name, content ?: starterFor(name))
                if (made == null) {
                    Toast.makeText(context, "Couldn’t create the file.", Toast.LENGTH_SHORT).show()
                    onDismiss()
                } else {
                    onCreated(made.uri)
                }
            }
        },
        onDismiss = onDismiss,
    )
}

/**
 * Copies a repository file's text into Downloads/GitPlay and returns its Uri, ready for the editor. An existing file with the
 * same name is never overwritten: the copy gets "(copy)" in its name.
 */
suspend fun importForEditing(context: Context, name: String, text: String): String? {
    val taken = Downloads.list(context).map { it.name }
    val finalName = if (taken.any { it.equals(name, ignoreCase = true) }) copyName(name, taken) else name
    val ending = if (text.contains("\r\n")) LineEnding.CRLF else LineEnding.LF
    return Downloads.createText(context, finalName, normalizeNewlines(text), ending)?.uri
}
