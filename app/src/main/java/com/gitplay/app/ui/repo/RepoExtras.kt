package com.gitplay.app.ui.repo

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhArtifact
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.RepoDetailViewModel

private const val LICENSE_LIMIT = 200_000

/** Type, paste or import your own license text. */
@Composable
internal fun CustomLicenseDialog(branch: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(LICENSE_LIMIT)
                    var used = 0
                    while (used < buffer.size) {
                        val n = reader.read(buffer, used, buffer.size - used)
                        if (n < 0) break
                        used += n
                    }
                    String(buffer, 0, used)
                }
            }.getOrNull()?.let { text = it }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom license") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Committed to $branch as the repository’s license file.")
                OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Upload from phone") }
                OutlinedTextField(text, { text = it }, label = { Text("License text") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text("Commit") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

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
