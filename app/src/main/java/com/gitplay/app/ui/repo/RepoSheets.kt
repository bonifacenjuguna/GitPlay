@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhWorkflow
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.edit.DropdownField
import com.gitplay.app.ui.edit.SwitchRow

@Composable
private fun SheetColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
            .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

/** Create a branch from another branch. */
@Composable
fun NewBranchSheet(vm: RepoDetailViewModel, branches: List<String>, current: String, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(current) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text("New branch", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                name, { name = it.replace(' ', '-') }, label = { Text("Branch name") }, singleLine = true,
                placeholder = { Text("feature/my-change") }, modifier = Modifier.fillMaxWidth(),
            )
            DropdownField("Create from", from, branches.ifEmpty { listOf(current) }, { from = it })
            Button(onClick = { vm.createBranch(name, from, onDismiss) }, enabled = name.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create branch")
            }
        }
    }
}

/** Start a workflow that has a workflow_dispatch trigger. */
@Composable
fun RunWorkflowSheet(vm: RepoDetailViewModel, branches: List<String>, current: String, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val workflows by vm.workflows.collectAsStateWithLifecycle()
    var branch by remember { mutableStateOf(current) }
    LaunchedEffect(Unit) { vm.loadWorkflows() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text("Run workflow", style = MaterialTheme.typography.titleLarge)
            DropdownField("Branch", branch, branches.ifEmpty { listOf(current) }, { branch = it })
            when (val w = workflows) {
                UiState.Loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                is UiState.Error -> Text(w.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> if (w.data.isEmpty()) {
                    Text("No active workflows in this repository.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(
                        "Only workflows with a workflow_dispatch trigger can be started. Workflows that need inputs aren’t supported yet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    w.data.forEach { wf -> WorkflowRow(wf, enabled = !busy) { vm.runWorkflow(wf, branch, onDismiss) } }
                }
            }
        }
    }
}

@Composable
private fun WorkflowRow(workflow: GhWorkflow, enabled: Boolean, onRun: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onRun).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(workflow.name, style = MaterialTheme.typography.bodyLarge)
            Text(workflow.path, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onRun, enabled = enabled) { Text("Run") }
    }
}

/** Publish a release (or save it as a draft). */
@Composable
fun NewReleaseSheet(vm: RepoDetailViewModel, branches: List<String>, defaultBranch: String, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var tag by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(defaultBranch) }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var generate by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf(false) }
    var pre by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text("New release", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                tag, { tag = it.replace(' ', '-') }, label = { Text("Tag") }, placeholder = { Text("v1.0.0") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Created from the branch below if it doesn’t exist yet.") },
            )
            DropdownField("Target branch", target, branches.ifEmpty { listOf(defaultBranch) }, { target = it })
            OutlinedTextField(
                title, { title = it }, label = { Text("Release title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                notes, { notes = it }, label = { Text("Release notes (Markdown)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            SwitchRow("Generate notes from commits", generate, { generate = it })
            SwitchRow("Save as draft", draft, { draft = it })
            SwitchRow("Pre-release", pre, { pre = it })
            Button(
                onClick = { vm.createRelease(tag, target, title, notes, draft, pre, generate && notes.isBlank(), onDismiss) },
                enabled = tag.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (draft) "Save draft" else "Publish release")
            }
        }
    }
}
