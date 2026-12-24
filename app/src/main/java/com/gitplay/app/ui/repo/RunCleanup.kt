package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.Ic

private enum class CleanupKind(val label: String, val noun: String, val statuses: List<String>) {
    FAILED("Failed runs", "failed", listOf("failure", "timed_out", "startup_failure")),
    CANCELLED("Cancelled runs", "cancelled", listOf("cancelled")),
    SKIPPED("Skipped runs", "skipped", listOf("skipped")),
}

/** "Delete old runs" above the run list; shows progress, with Stop, while a clean-up is running. */
@Composable
internal fun RunCleanupRow(vm: RepoDetailViewModel) {
    val progress by vm.cleanup.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<CleanupKind?>(null) }

    val running = progress
    if (running != null) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(running, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::stopCleanup) { Text("Stop") }
        }
    } else {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Box {
                TextButton(onClick = { menu = true }) {
                    Icon(painterResource(Ic.Trash), null, Modifier.padding(end = 8.dp).size(18.dp))
                    Text("Delete old runs")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    CleanupKind.entries.forEach { kind ->
                        DropdownMenuItem(text = { Text(kind.label) }, onClick = { menu = false; ask = kind })
                    }
                }
            }
        }
    }

    ask?.let { kind ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("Delete all ${kind.noun} runs?") },
            text = {
                Text(
                    "Every ${kind.noun} run in this repository is deleted with its logs and artifacts, not only those listed here. " +
                        "This can’t be undone. Keep this repository open until it finishes.",
                )
            },
            confirmButton = {
                TextButton(onClick = { ask = null; vm.deleteRuns(kind.statuses) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } },
        )
    }
}
