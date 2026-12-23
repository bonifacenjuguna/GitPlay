@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.edit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.gitplay.app.ui.DiffState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.EditorEvent
import com.gitplay.app.ui.FileEditorViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.rememberCodeColors
import com.gitplay.app.ui.editor.EditorSurface
import com.gitplay.app.ui.editor.EditorToolDialogs
import com.gitplay.app.ui.editor.FindPanel
import com.gitplay.app.ui.editor.SymbolRow
import com.gitplay.app.ui.editor.extensionOf
import com.gitplay.app.ui.editor.rememberEditorTools
import com.gitplay.app.ui.editor.rememberFound
import com.gitplay.app.ui.editor.StatusStrip

/**
 * Create a new text file, or edit / rename an existing one, and commit it. The text area is the same editor used for files in
 * Downloads (colours, line numbers, undo and redo, status strip), and unsaved work is kept as a private draft. The commit
 * options (message, branch, pull request) open from the Commit button.
 */
@Composable
fun FileEditorScreen(vm: FileEditorViewModel, actions: Actions, prefs: UserPrefs) {
    val form by vm.form.collectAsStateWithLifecycle()
    val load by vm.load.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val branch by vm.branch.collectAsStateWithLifecycle()
    val draft by vm.pendingDraft.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val numbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var commitSheet by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val settings by prefs.editorSettings.collectAsStateWithLifecycle()
    val tools = rememberEditorTools()

    val dirty = vm.hasChanges
    val isMarkdown = form.path.substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "mdx")
    val leave = { if (dirty && !saving) confirmDiscard = true else actions.back() }
    val ready = load is UiState.Success

    BackHandler(enabled = dirty && !saving) { confirmDiscard = true }
    BackHandler(enabled = tools.findOpen) { tools.closeFind() } // registered last, so Back closes find before anything else
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is EditorEvent.Saved -> if (event.openPr) actions.pullFromEditor(vm.owner, vm.name, event.branch) else actions.back()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            BackTopBar(
                title = if (vm.isNew) "New file" else form.path.substringAfterLast('/'),
                subtitle = "${vm.owner}/${vm.name}" + (branch?.let { " · $it" } ?: ""),
                onBack = leave,
                actions = {
                    IconButton(onClick = vm::undo, enabled = ready && vm.buffer.canUndo && !preview, modifier = Modifier.size(42.dp)) {
                        Icon(painterResource(Ic.Undo), "Undo", Modifier.size(22.dp))
                    }
                    IconButton(onClick = vm::redo, enabled = ready && vm.buffer.canRedo && !preview, modifier = Modifier.size(42.dp)) {
                        Icon(painterResource(Ic.Redo), "Redo", Modifier.size(22.dp))
                    }
                    if (isMarkdown) {
                        TextButton(onClick = { preview = !preview }) { Text(if (preview) "Edit" else "Preview") }
                    }
                    TextButton(onClick = { commitSheet = true }, enabled = !saving && ready) { Text("Commit") }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Find and replace") },
                                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(20.dp)) },
                                enabled = ready && !preview,
                                onClick = {
                                    menu = false
                                    val sel = vm.buffer.value.selection
                                    tools.openFind(vm.buffer.value.text.substring(minOf(sel.start, sel.end), maxOf(sel.start, sel.end)))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Go to line") },
                                leadingIcon = { Icon(painterResource(Ic.Code), null, Modifier.size(20.dp)) },
                                enabled = ready && !preview,
                                onClick = { menu = false; tools.goToOpen = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Wrap long lines") },
                                leadingIcon = { Icon(painterResource(Ic.Wrap), null, Modifier.size(20.dp)) },
                                trailingIcon = { if (wrap) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                                onClick = { menu = false; prefs.setWrapLines(!wrap) },
                            )
                            DropdownMenuItem(
                                text = { Text("Line numbers") },
                                trailingIcon = { if (numbers) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                                onClick = { menu = false; prefs.setLineNumbers(!numbers) },
                            )
                            DropdownMenuItem(
                                text = { Text("Editor settings") },
                                leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(20.dp)) },
                                onClick = { menu = false; tools.settingsOpen = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (val state = load) {
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening file…")
            is UiState.Error -> ErrorState(state.message, vm::loadOriginal, Modifier.padding(padding))
            is UiState.Success -> Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding().imePadding()) {
                OutlinedTextField(
                    value = form.path,
                    onValueChange = vm::setPath,
                    label = { Text(if (vm.isNew) "File path" else "File path (change it to rename or move)") },
                    placeholder = { Text("docs/notes.md") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 6.dp),
                )
                if (preview && isMarkdown) {
                    MarkdownText(
                        form.text,
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 8.dp),
                    )
                } else {
                    val colors = rememberCodeColors()
                    val lang = remember(form.path) { CodeLangs.of(form.path) }
                    val colour = form.text.length <= 2_000_000
                    val extension = remember(form.path) { extensionOf(form.path) }
                    val found = rememberFound(tools, vm.buffer.value.text)
                    if (tools.findOpen) FindPanel(tools, found, vm.buffer.value, vm::onEdit, colors)
                    EditorSurface(
                        vm.buffer.value, vm::onEdit, colors, lang, colour, fontSize, wrap, numbers, Modifier.weight(1f),
                        settings = settings,
                        extension = extension,
                        found = found,
                        foundCurrent = if (found.isEmpty()) -1 else tools.current.coerceIn(0, found.lastIndex),
                        reveal = tools.reveal,
                        onFocusChange = { tools.editorFocused = it },
                    )
                    SymbolRow(tools, vm.buffer.value, vm::onEdit, settings, extension, colors)
                    StatusStrip(vm.buffer.value, colour, colors, lang, details = listOf("UTF-8"))
                }
            }
        }
    }

    EditorToolDialogs(tools, vm.buffer.value, vm::onEdit, settings, prefs::setEditorSettings, fontSize, prefs::setCodeFontSize)

    if (commitSheet) {
        ModalBottomSheet(onDismissRequest = { commitSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CommitOptions(
                    form = form.commit,
                    onChange = vm::setCommit,
                    baseBranch = branch,
                    messageHint = when {
                        vm.isNew -> "Create ${form.path.ifBlank { "file" }}"
                        else -> "Update ${form.path.substringAfterLast('/')}"
                    },
                )
                ReviewChanges(vm, form.text, form.path)
                error?.let { ErrorNote(it) }
                Button(onClick = vm::save, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(if (form.commit.newBranch) "Commit to new branch" else "Commit changes")
                }
                Spacer(Modifier.size(24.dp))
            }
        }
    }

    if (draft != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Restore your unsaved text?") },
            text = { Text("GitPlay kept a draft of this file that was never committed, perhaps because the app closed while you were typing.") },
            confirmButton = { TextButton(onClick = vm::restoreDraft) { Text("Restore") } },
            dismissButton = { TextButton(onClick = vm::discardDraft) { Text("Discard draft") } },
        )
    }

    if (confirmDiscard) {
        DiscardDialog(
            onDiscard = { confirmDiscard = false; vm.discardDraft(); actions.back() },
            onStay = { confirmDiscard = false },
        )
    }
}

/** "Review changes": what this commit will add and remove, worked out while the sheet is open. */
@Composable
private fun ReviewChanges(vm: FileEditorViewModel, text: String, path: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    val state by androidx.compose.runtime.produceState<DiffState>(DiffState.Loading, text, vm) {
        value = DiffState.Loading
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                if (text.length > 400_000) DiffState.Unavailable("This file is too large to compare line by line here.")
                else DiffState.Ready(
                    com.gitplay.app.data.upload.LineDiff.compute(vm.diffBase, text),
                    if (vm.isNew) com.gitplay.app.data.upload.ChangeStatus.NEW else com.gitplay.app.data.upload.ChangeStatus.MODIFIED,
                )
            }.getOrElse { DiffState.Failed("Couldn’t compare the changes.") }
        }
    }
    val ready = state as? DiffState.Ready
    Row(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Review changes", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (ready != null) {
            Text("+${ready.diff.added}", style = MaterialTheme.typography.labelLarge, color = com.gitplay.app.ui.theme.StatusColors.Open, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text("−${ready.diff.removed}", style = MaterialTheme.typography.labelLarge, color = com.gitplay.app.ui.theme.StatusColors.Closed, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        }
        Text(if (open) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (open) {
        DiffPanel(state, path.substringAfterLast('/'), onRetry = {})
        if (ready != null && !ready.diff.changed && vm.isMove(path)) {
            Text("Only the file’s location changes, so it will be renamed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
