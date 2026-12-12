@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.gists

import androidx.compose.foundation.clickable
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

@Composable
fun GistsScreen(vm: GistsViewModel, actions: Actions) {
    val state by vm.gists.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar("Gists", onBack = actions.back, subtitle = "Snippets and notes", actions = {
                IconButton(onClick = actions.newGist) { Icon(Icons.Default.Add, "New gist") }
            })
        },
    ) { padding ->
        when {
            state.loading || !state.loaded -> SkeletonList(rows = 5, modifier = Modifier.padding(padding))
            state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.gists::refresh, Modifier.padding(padding))
            state.items.isEmpty() -> MessageState(
                painterResource(Ic.Code), "No gists yet", "Gists are small shareable snippets. Create your first one.",
                Modifier.padding(padding), actionLabel = "New gist", onAction = actions.newGist,
            )
            else -> LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(state.items, key = { it.id }) { gist -> GistRow(gist) { actions.gist(gist.id) } }
                pagerFooter(state, vm.gists::loadMore, vm.gists::loadMore)
            }
        }
    }
}

@Composable
private fun GistRow(gist: GhGist, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = ScreenPadding, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(gist.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (!gist.isPublic) Tag("SECRET")
        }
        Text(
            "${gist.files.size} file${if (gist.files.size == 1) "" else "s"} · updated ${relativeTime(gist.updatedAt)}",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(gist.files.keys.take(3).joinToString(", "), style = MaterialTheme.typography.bodySmall, fontFamily = MonoFont, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Detail ----------

@Composable
fun GistScreen(vm: GistViewModel, actions: Actions) {
    val state by vm.gist.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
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
                    IconButton(onClick = { actions.editGist(gist.id) }) { Icon(Icons.Default.Edit, "Edit") }
                    IconButton(onClick = { confirmDelete = true }, enabled = !busy) { Icon(Icons.Default.Delete, "Delete") }
                    androidx.compose.foundation.layout.Box {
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
            UiState.Loading -> LoadingState(Modifier.padding(padding))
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
