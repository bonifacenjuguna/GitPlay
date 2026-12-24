package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhArtifact
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.RepoDetailViewModel

/** Everything workflows have built in this repository, newest first. */
@Composable
internal fun ArtifactsDialog(vm: RepoDetailViewModel, onDismiss: () -> Unit) {
    val result by produceState<Result<List<GhArtifact>>?>(null) { value = vm.artifacts() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Build artifacts") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val r = result
                when {
                    r == null -> CircularProgressIndicator()
                    r.isFailure -> Text(r.exceptionOrNull()?.toUserMessage().orEmpty())
                    r.getOrThrow().isEmpty() -> Text("Nothing yet. A workflow keeps files with an actions/upload-artifact step.")
                    else -> r.getOrThrow().forEach { ArtifactRow(vm.owner, vm.name, it) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
