@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.gists

import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gitplay.app.data.GistFilter
import com.gitplay.app.data.GistSort
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.arrangeGists
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhGist
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.GistEditorViewModel
import com.gitplay.app.ui.GistViewModel
import com.gitplay.app.ui.GistsViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.pagerFooter
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.edit.DiscardDialog
import com.gitplay.app.ui.edit.ErrorNote
import com.gitplay.app.ui.edit.SwitchRow
import com.gitplay.app.ui.code.CodeBlock
import com.gitplay.app.ui.code.CodeEditorField
import com.gitplay.app.ui.theme.MonoFont

// ---------- List ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GistsScreen(vm: GistsViewModel, prefs: UserPrefs, actions: Actions) {
    val state by vm.gists.state.collectAsStateWithLifecycle()
    val pinned by prefs.pinnedGists.collectAsStateWithLifecycle()
    val sort by prefs.gistSort.collectAsStateWithLifecycle()
    val showFiles by prefs.gistFileNames.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    val selection = rememberSelection()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(GistFilter.ALL) }
    var sortMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var loadingAll by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(emptyList<String>()) }

    val visible = remember(state.items, query, filter, sort, pinned) { arrangeGists(state.items, query, filter, sort, pinned) }
    val picked = visible.filter { selection.has(it.id) }
    LaunchedEffect(visible) { selection.retain(visible.map { it.id }) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    // "Load every gist" walks the pages one after another, and stops at the first failure.
    LaunchedEffect(loadingAll, state.items.size, state.loadingMore, state.endReached, state.error) {
        if (loadingAll) {
            if (state.endReached || state.error != null) loadingAll = false else vm.gists.loadMore()
        }
    }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun share(list: List<GhGist>) = shareText(context, list.joinToString("\n") { it.htmlUrl })

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allPinned = picked.isNotEmpty() && picked.all { it.id in pinned }
                val everything = selection.count == visible.size
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (everything) selection.clear() else selection.selectAll(visible.map { it.id }) },
                    allSelected = everything,
                ) {
                    IconButton(onClick = { prefs.setGistsPinned(picked.map { it.id }, !allPinned); selection.clear() }) {
                        Icon(painterResource(Ic.Pin), if (allPinned) "Unpin" else "Pin")
                    }
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { deleting = picked.map { it.id } }) { Icon(Icons.Default.Delete, "Delete") }
                }
            } else {
                val secret = state.items.count { !it.isPublic }
                BackTopBar(
                    "Gists", onBack = actions.back,
                    subtitle = if (state.items.isEmpty()) "Snippets and notes"
                    else plural(state.items.size, "gist") + (if (state.endReached) "" else " loaded") + (if (secret > 0) " · $secret secret" else ""),
                    actions = {
                        IconButton(onClick = actions.newGist) { Icon(Icons.Default.Add, "New gist") }
                        if (state.items.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                GistSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; prefs.setGistSort(s) },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (visible.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Select") }, onClick = { menu = false; selection.start(visible.first().id) })
                            }
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; settings = true })
                        }
                    },
                )
            }
        },
    ) { padding ->
        when {
            !state.loaded || (state.loading && state.items.isEmpty()) -> SkeletonList(rows = 5, modifier = Modifier.padding(padding))
            state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.gists::refresh, Modifier.padding(padding))
            state.items.isEmpty() -> MessageState(
                painterResource(Ic.Code), "No gists yet", "Gists are small shareable snippets. Create your first one.",
                Modifier.padding(padding), actionLabel = "New gist", onAction = actions.newGist,
            )
            else -> Column(Modifier.padding(padding)) {
                SearchField(query, { query = it }, "Search gists and file names")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GistFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
                }
                GitPullToRefresh(isRefreshing = state.refreshing, onRefresh = vm.gists::reload, modifier = Modifier.weight(1f)) {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (visible.isEmpty()) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Nothing matches", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = { filter = GistFilter.ALL; query = "" }) { Text("Show all") }
                                }
                            }
                        }
                        items(visible, key = { it.id }) { gist ->
                            val isPinned = gist.id in pinned
                            GistRow(
                                gist,
                                showFiles = showFiles,
                                pinned = isPinned,
                                selecting = selection.active,
                                selected = selection.has(gist.id),
                                onClick = { if (selection.active) selection.toggle(gist.id) else actions.gist(gist.id) },
                                onLongClick = { if (selection.active) selection.toggle(gist.id) else selection.start(gist.id) },
                                menu = listOf(
                                    "Edit" to { actions.editGist(gist.id) },
                                    (if (isPinned) "Unpin" else "Pin") to { prefs.setGistsPinned(listOf(gist.id), !isPinned) },
                                    "Select" to { selection.start(gist.id) },
                                    "Share" to { share(listOf(gist)) },
                                    "Copy link" to { copyText(context, "Gist link", gist.htmlUrl) },
                                    "Open on GitHub" to { uriHandler.openUri(gist.htmlUrl) },
                                    "Delete" to { deleting = listOf(gist.id) },
                                ),
                            )
                        }
                        pagerFooter(state, vm.gists::loadMore, vm.gists::loadMore)
                    }
                }
            }
        }
    }

    if (deleting.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleting = emptyList() },
            title = { Text(if (deleting.size == 1) "Delete this gist?" else "Delete ${deleting.size} gists?") },
            text = { Text("Removed from GitHub permanently. This can’t be undone.") },
            confirmButton = {
                TextButton(onClick = { vm.delete(deleting); deleting = emptyList(); selection.clear() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = emptyList() }) { Text("Cancel") } },
        )
    }

    if (settings) {
        ModalBottomSheet(onDismissRequest = { settings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                Text("Gist settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
                SettingsGroup(title = "Order", footer = "Pinned gists stay on top.") {
                    row {
                        ChoiceBlock {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GistSort.entries.forEach { o -> FilterChip(selected = o == sort, onClick = { prefs.setGistSort(o) }, label = { Text(o.label) }) }
                            }
                        }
                    }
                }
                SettingsGroup(title = "List") {
                    row { SwitchSetting("Show file names", "Under each gist", showFiles, onChange = prefs::setGistFileNames) }
                    row {
                        SettingRow(
                            title = if (loadingAll) "Loading…" else "Load every gist",
                            subtitle = if (state.endReached) "All ${state.items.size} are loaded" else "So search and sort cover all of them",
                            enabled = !loadingAll && !state.endReached,
                            onClick = { loadingAll = true },
                        )
                    }
                    row { SettingRow(title = "Share links to the gists shown", enabled = visible.isNotEmpty(), onClick = { settings = false; share(visible) }) }
                    row { SettingRow(title = "Unpin all", enabled = pinned.isNotEmpty(), onClick = { prefs.setGistsPinned(pinned, false) }) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GistRow(
    gist: GhGist,
    showFiles: Boolean,
    pinned: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
) {
    val haptics = LocalHapticFeedback.current
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().rowRule()
            .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(start = ScreenPadding, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) SelectMark(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pinned) Icon(painterResource(Ic.Pin), "Pinned", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(gist.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (!gist.isPublic) Tag("SECRET")
            }
            Text(
                "${plural(gist.files.size, "file")} · updated ${relativeTime(gist.updatedAt)}" +
                    if (gist.comments > 0) " · ${plural(gist.comments, "comment")}" else "",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showFiles) {
                Text(gist.files.keys.take(3).joinToString(", "), style = MaterialTheme.typography.bodySmall, fontFamily = MonoFont, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!selecting) {
            Box {
                IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Gist options") }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    menu.forEach { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() }) }
                }
            }
        }
    }
}

// ---------- Detail ----------

@Composable
fun GistScreen(vm: GistViewModel, actions: Actions) {
    val state by vm.gist.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val mine by vm.mine.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var confirmDelete by remember { mutableStateOf(false) }
    var reportMenu by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<com.gitplay.app.ui.report.ReportTarget?>(null) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val gist = (state as? UiState.Success)?.data
    reportTarget?.let { com.gitplay.app.ui.report.ReportSheet(it) { reportTarget = null } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(gist?.title ?: "Gist", onBack = actions.back, actions = {
                if (gist != null) {
                    IconButton(onClick = { shareText(context, gist.htmlUrl) }) { Icon(painterResource(Ic.Link), "Share") }
                    if (mine) {
                        IconButton(onClick = { actions.editGist(gist.id) }) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = { confirmDelete = true }, enabled = !busy) { Icon(Icons.Default.Delete, "Delete") }
                    }
                    if (!mine) androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { reportMenu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        androidx.compose.material3.DropdownMenu(expanded = reportMenu, onDismissRequest = { reportMenu = false }) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Report gist") },
                                onClick = { reportMenu = false; reportTarget = com.gitplay.app.ui.report.ReportTarget("gist", gist.htmlUrl.ifBlank { null }) },
                            )
                        }
                    }
                }
            })
        },
    ) { padding ->
        when (val s = state) {
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening gist…")
            is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val g = s.data
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tag(if (g.isPublic) "PUBLIC" else "SECRET")
                    Text("Updated ${relativeTime(g.updatedAt)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!g.description.isNullOrBlank()) Text(g.description, style = MaterialTheme.typography.bodyLarge)
                g.files.values.forEach { file ->
                    val content = file.content.orEmpty()
                    if (file.filename.substringAfterLast('.', "").lowercase() in setOf("md", "markdown")) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FileTypeIcon(file.filename, isDir = false, size = 20.dp)
                                    Spacer(Modifier.size(10.dp))
                                    Text(file.filename, style = MaterialTheme.typography.titleSmall, fontFamily = MonoFont, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TextButton(onClick = { copyText(context, file.filename, content) }) { Text("Copy") }
                                }
                                MarkdownText(content, Modifier.padding(14.dp))
                                if (file.truncated) TextButton(onClick = { uriHandler.openUri(g.htmlUrl) }) { Text("Large file, open the full gist on GitHub") }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CodeBlock(code = content, fileName = file.filename, collapseAfter = 60)
                            if (file.truncated) TextButton(onClick = { uriHandler.openUri(g.htmlUrl) }) { Text("Large file, open the full gist on GitHub") }
                        }
                    }
                }
                OutlinedButton(onClick = { uriHandler.openUri(g.htmlUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Open on GitHub") }
                Spacer(Modifier.size(24.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this gist?") },
            text = { Text("It’s removed permanently.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(actions.back) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

// ---------- Create / edit ----------

@Composable
fun GistEditorScreen(vm: GistEditorViewModel, actions: Actions) {
    val load by vm.load.collectAsStateWithLifecycle()
    val description by vm.description.collectAsStateWithLifecycle()
    val isPublic by vm.isPublic.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    val save = { vm.save { id -> actions.gistFromEditor(id) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(if (vm.isNew) "New gist" else "Edit gist", onBack = { confirmDiscard = true }, actions = {
                TextButton(onClick = { save() }, enabled = !saving && load is UiState.Success) { Text(if (vm.isNew) "Create" else "Save") }
            })
        },
    ) { padding ->
        when (val l = load) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(l.message, { actions.back() }, Modifier.padding(padding))
            is UiState.Success -> Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    description, vm::setDescription, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                files.forEach { file ->
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    file.filename, { vm.setFileName(file.key, it) }, label = { Text("File name") },
                                    placeholder = { Text("snippet.kt") }, singleLine = true, enabled = !file.existing,
                                    modifier = Modifier.weight(1f),
                                )
                                if (files.size > 1) {
                                    IconButton(onClick = { vm.removeFile(file.key) }) { Icon(Icons.Default.Close, "Remove file") }
                                }
                            }
                            CodeEditorField(
                                value = file.content,
                                onValueChange = { vm.setContent(file.key, it) },
                                fileName = file.filename,
                                minLines = 8,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                OutlinedButton(onClick = vm::addFile, modifier = Modifier.fillMaxWidth()) { Text("Add another file") }
                if (vm.isNew) SwitchRow("Public gist", isPublic, vm::setPublic, subtitle = if (isPublic) "Listed on your profile and searchable." else "Secret: only people with the link can see it.")
                error?.let { ErrorNote(it) }
                Button(onClick = { save() }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (vm.isNew) "Create gist" else "Save changes")
                }
                Spacer(Modifier.size(24.dp))
            }
        }
    }

    if (confirmDiscard) {
        DiscardDialog(what = "this gist", onDiscard = { confirmDiscard = false; actions.back() }, onStay = { confirmDiscard = false })
    }
}
