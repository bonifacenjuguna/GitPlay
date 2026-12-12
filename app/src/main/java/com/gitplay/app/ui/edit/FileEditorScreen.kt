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
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.FileTypeIcon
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
