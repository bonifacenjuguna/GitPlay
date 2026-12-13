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

/** Rename or move the open folder. Git has no folder rename, so every file in it is moved in one commit. */
@Composable
fun RenameFolderSheet(vm: RepoDetailViewModel, path: String, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var newPath by remember { mutableStateOf(path) }
    var message by remember { mutableStateOf("") }
    var useBranch by remember { mutableStateOf(false) }
    var branchName by remember { mutableStateOf(com.gitplay.app.ui.suggestBranchName("rename")) }
    val target = newPath.trim().trim('/')
    val changed = target.isNotEmpty() && target != path
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text("Rename folder", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                newPath, { newPath = it }, label = { Text("Folder path (change it to rename or move)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Every file in the folder moves to the new path in a single commit. File contents don’t change.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                message, { message = it }, label = { Text("Commit message (optional)") },
                placeholder = { Text(if (changed) "Rename $path to $target" else "Rename $path") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow("Commit to a new branch", useBranch, onChange = { useBranch = it })
            if (useBranch) {
                OutlinedTextField(
                    branchName, { branchName = it.replace(' ', '-') }, label = { Text("Branch name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(
                onClick = { vm.renameFolder(path, target, message, if (useBranch) branchName else null, onDismiss) },
                enabled = changed && !busy && (!useBranch || branchName.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Rename folder")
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

