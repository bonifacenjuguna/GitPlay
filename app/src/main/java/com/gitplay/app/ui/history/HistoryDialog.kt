package com.gitplay.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.HistoryEditor
import com.gitplay.app.data.HistoryException
import com.gitplay.app.data.RefName
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.launch

private enum class Op(val label: String, val detail: String, val rewrites: Boolean = false) {
    REWORD("Edit message", "Change the title and description, also of an older commit.", true),
    SQUASH("Squash from here", "Fold this commit and all newer ones into one.", true),
    DROP("Drop commit", "Remove this commit and keep the newer ones.", true),
    RESET("Reset branch to here", "Remove every commit after this one.", true),
    REVERT("Revert", "Add a new commit that undoes this one."),
    PICK("Cherry-pick", "Copy this change onto the chosen branch."),
    MERGE("Merge into branch", "Merge history up to this commit into the chosen branch."),
    BRANCH("New branch here", "Start a branch at this commit."),
    TAG("Tag this commit", "Name this point, for example v1.0.0."),
}

/** Amend, squash, drop, revert and friends for one commit. */
@Composable
internal fun HistoryDialog(
    gitHub: GitHubRepository, owner: String, name: String, sha: String, message: String,
    onDismiss: () -> Unit, onDone: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var branches by remember { mutableStateOf(emptyList<String>()) }
    var branch by remember { mutableStateOf("") }
    var op by remember { mutableStateOf(Op.REWORD) }
    var text by remember { mutableStateOf(message) }
    var newName by remember { mutableStateOf("") }
    var backup by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        safeCall {
            val default = gitHub.repo(owner, name).defaultBranch
            default to gitHub.branches(owner, name).map { it.name }
        }.fold(
            onSuccess = { (default, list) -> branches = list; branch = default },
            onFailure = { error = it.toUserMessage() },
        )
    }

    fun apply() {
        busy = true
        error = null
        scope.launch {
            val git = gitHub.gitObjects(owner, name)
            val editor = HistoryEditor(git)
            safeCall {
                when (op) {
                    Op.REWORD -> editor.reword(branch, sha, text, backup)
                    Op.SQUASH -> editor.squash(branch, sha, text, backup)
                    Op.DROP -> editor.drop(branch, sha, backup)
                    Op.RESET -> editor.reset(branch, sha, backup)
                    Op.REVERT -> editor.revert(branch, sha)
                    Op.PICK -> editor.cherryPick(branch, sha)
                    Op.MERGE -> git.merge(branch, sha, "Merge ${sha.take(7)} into $branch")
                    Op.BRANCH -> { RefName.problem(newName)?.let { throw HistoryException(it) }; git.createBranch(newName.trim(), sha) }
                    Op.TAG -> gitHub.tagAfterCommit(owner, name, newName, sha)?.let { throw IllegalStateException(it.removePrefix("Committed, but the ")) }
                }
            }.fold(
                onSuccess = { onDone("${op.label}: done") },
                onFailure = { error = it.message?.takeIf { op == Op.TAG } ?: it.toUserMessage() },
            )
            busy = false
        }
    }

    val needsName = op == Op.BRANCH || op == Op.TAG
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Commit ${sha.take(7)}") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Op.entries.forEach { o ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = op == o, onClick = { op = o; error = null }, enabled = !busy)
                        Column {
                            Text(o.label)
                            if (op == o) Text(o.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (op == Op.REWORD || op == Op.SQUASH) {
                    OutlinedTextField(text, { text = it }, label = { Text("Message and description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
                if (needsName) {
                    OutlinedTextField(newName, { newName = it }, label = { Text(if (op == Op.TAG) "Tag name" else "Branch name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    Text("Branch", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    branches.forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = branch == b, onClick = { branch = b }, enabled = !busy)
                            Text(b)
                        }
                    }
                }
                if (op.rewrites) {
                    Text(
                        "This rewrites history. Anyone with a copy of the branch has to reset it, and commit signatures are lost.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Keep a backup branch", Modifier.weight(1f))
                        Switch(checked = backup, onCheckedChange = { backup = it })
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (busy) CircularProgressIndicator()
            }
        },
        confirmButton = {
            TextButton(onClick = ::apply, enabled = !busy && if (needsName) newName.isNotBlank() else branch.isNotBlank()) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Close") } },
    )
}
