@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.edit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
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
import com.gitplay.app.ui.UploadViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.theme.MonoFont

/** Create a new text file, or edit / rename an existing one, and commit it. */
@Composable
fun FileEditorScreen(vm: FileEditorViewModel, actions: Actions) {
    val form by vm.form.collectAsStateWithLifecycle()
    val load by vm.load.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val branch by vm.branch.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }

    val dirty = vm.hasChanges
    val isMarkdown = form.path.substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "mdx")
    val leave = { if (dirty && !saving) confirmDiscard = true else actions.back() }

    BackHandler(enabled = dirty && !saving) { confirmDiscard = true }
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is EditorEvent.Saved -> if (event.openPr) actions.pullFromEditor(vm.owner, vm.name, event.branch) else actions.back()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = if (vm.isNew) "New file" else form.path.substringAfterLast('/'),
                subtitle = "${vm.owner}/${vm.name}" + (branch?.let { " · $it" } ?: ""),
                onBack = leave,
                actions = {
                    if (isMarkdown) {
                        TextButton(onClick = { preview = !preview }) { Text(if (preview) "Edit" else "Preview") }
                    }
                    TextButton(onClick = vm::save, enabled = !saving && load is UiState.Success) { Text("Commit") }
                },
            )
        },
    ) { padding ->
        when (val state = load) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(state.message, vm::loadOriginal, Modifier.padding(padding))
            is UiState.Success -> Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = form.path,
                    onValueChange = vm::setPath,
                    label = { Text(if (vm.isNew) "File path" else "File path (change it to rename or move)") },
                    placeholder = { Text("docs/notes.md") },
                    supportingText = { Text("Use / to put the file in a folder. Missing folders are created.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (preview && isMarkdown) {
                    MarkdownText(form.text, Modifier.fillMaxWidth().heightIn(min = 240.dp))
                } else {
                    OutlinedTextField(
                        value = form.text,
                        onValueChange = vm::setText,
                        label = { Text("Contents") },
                        textStyle = TextStyle(fontFamily = MonoFont, fontSize = 13.sp, lineHeight = 19.sp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    )
                }
                CommitOptions(
                    form = form.commit,
                    onChange = vm::setCommit,
                    baseBranch = branch,
                    messageHint = when {
                        vm.isNew -> "Create ${form.path.ifBlank { "file" }}"
                        else -> "Update ${form.path.substringAfterLast('/')}"
                    },
                )
                error?.let { ErrorNote(it) }
                Button(onClick = vm::save, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(if (form.commit.newBranch) "Commit to new branch" else "Commit changes")
                }
                Spacer(Modifier.size(24.dp))
            }
        }
    }

    if (confirmDiscard) {
        DiscardDialog(onDiscard = { confirmDiscard = false; actions.back() }, onStay = { confirmDiscard = false })
    }
}

/** Pick files from the phone and commit them into a folder of the repository. */
@Composable
fun UploadScreen(vm: UploadViewModel, actions: Actions) {
    val files by vm.files.collectAsStateWithLifecycle()
    val dir by vm.dir.collectAsStateWithLifecycle()
    val commit by vm.commit.collectAsStateWithLifecycle()
    val branch by vm.branch.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    val uploading = progress != null

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.add(uris)
    }

    val dirty = files.isNotEmpty()
    BackHandler(enabled = dirty && !uploading) { confirmDiscard = true }
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is EditorEvent.Saved -> if (event.openPr) actions.pullFromEditor(vm.owner, vm.name, event.branch) else actions.back()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = "Upload files",
                subtitle = "${vm.owner}/${vm.name}" + (branch?.let { " · $it" } ?: ""),
                onBack = { if (dirty && !uploading) confirmDiscard = true else actions.back() },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !uploading, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(Ic.Add), null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (files.isEmpty()) "Choose files" else "Add more files")
            }
            files.forEach { file ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(Ic.File), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (file.size >= 0) {
                            Text(formatSize(file.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { vm.remove(file) }, enabled = !uploading) { Icon(Icons.Default.Close, "Remove ${file.name}") }
                }
            }
            OutlinedTextField(
                value = dir,
                onValueChange = vm::setDir,
                label = { Text("Folder (leave empty for the repository root)") },
                placeholder = { Text("assets/images") },
                singleLine = true,
                enabled = !uploading,
                modifier = Modifier.fillMaxWidth(),
            )
            CommitOptions(
                form = commit,
                onChange = vm::setCommit,
                baseBranch = branch,
                messageHint = if (files.size > 1) "Add files" else "Add ${files.firstOrNull()?.name ?: "file"}",
            )
            InfoNote("Each file becomes its own commit. A file with the same name in that folder is replaced. Files up to 20 MB.")
            error?.let { ErrorNote(it) }
            progress?.let { (done, total) ->
                LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                Text("Uploaded $done of $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = vm::upload, enabled = files.isNotEmpty() && !uploading, modifier = Modifier.fillMaxWidth()) {
                Text(if (files.size > 1) "Upload ${files.size} files" else "Upload")
            }
            Spacer(Modifier.size(24.dp))
        }
    }

    if (confirmDiscard) {
        DiscardDialog(what = "your selection", onDiscard = { confirmDiscard = false; actions.back() }, onStay = { confirmDiscard = false })
    }
}
