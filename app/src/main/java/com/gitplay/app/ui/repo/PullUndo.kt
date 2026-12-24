package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.ui.ThreadViewModel

/** What can be undone on a finished pull request: revert the merge, and restore or delete its branch. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PullUndo(vm: ThreadViewModel, pull: GhPull?, canWrite: Boolean, busy: Boolean, onReverted: (Int) -> Unit) {
    val headExists by vm.headExists.collectAsStateWithLifecycle()
    var confirmRevert by remember { mutableStateOf(false) }
    if (pull == null || !canWrite || (pull.state != "closed" && !pull.isMerged)) return

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pull.isMerged && !pull.nodeId.isNullOrBlank()) {
            OutlinedButton(onClick = { confirmRevert = true }, enabled = !busy) { Text("Revert") }
        }
        when (headExists) {
            false -> OutlinedButton(onClick = vm::restoreHead, enabled = !busy) { Text("Restore branch") }
            true -> OutlinedButton(onClick = vm::deleteHead, enabled = !busy) { Text("Delete branch") }
            null -> Unit
        }
    }
    if (confirmRevert) {
        AlertDialog(
            onDismissRequest = { confirmRevert = false },
            title = { Text("Revert this pull request?") },
            text = { Text("GitHub can’t unmerge. This opens a new pull request that undoes the changes; nothing changes until you merge it.") },
            confirmButton = { TextButton(onClick = { confirmRevert = false; vm.revert(onReverted) }) { Text("Create revert") } },
            dismissButton = { TextButton(onClick = { confirmRevert = false }) { Text("Cancel") } },
        )
    }
}
