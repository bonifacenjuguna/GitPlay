package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.RepoDetailViewModel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** For a repository you can't write to: fork it, work on a new branch, then open a pull request from there. */
@Composable
internal fun ContributeDialog(vm: RepoDetailViewModel, onClose: () -> Unit, onReady: (GhRepo) -> Unit) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var branch by remember { mutableStateOf("patch-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMdd-HHmm"))) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!working) onClose() },
        title = { Text("Contribute a change") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("GitPlay forks this repository and makes a branch. Edit or upload files there, then choose New pull request.")
                OutlinedTextField(
                    branch,
                    { branch = it; error = null },
                    label = { Text("Branch name") },
                    singleLine = true,
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { uriHandler.openUri("https://github.com/${vm.owner}/${vm.name}/fork") }) { Text("Fork on GitHub instead") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working && branch.isNotBlank() && ' ' !in branch.trim(),
                onClick = {
                    working = true
                    error = null
                    scope.launch {
                        vm.prepareFork(branch).fold(
                            onSuccess = { onReady(it) },
                            onFailure = { error = it.toUserMessage() },
                        )
                        working = false
                    }
                },
            ) { Text(if (working) "Forking…" else "Fork and start") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !working) { Text("Cancel") } },
    )
}
