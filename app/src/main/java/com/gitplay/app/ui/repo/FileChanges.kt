package com.gitplay.app.ui.repo

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.ui.FileViewModel
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.downloads.Downloads
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REPLACE_LIMIT = 40L * 1024 * 1024

internal enum class FileChange { REPLACE, RENAME, DUPLICATE }

private fun readPicked(context: Context, uri: Uri): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > REPLACE_LIMIT) return@use null
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }
}.getOrNull()

private class Picked(val name: String, val bytes: ByteArray)

/** The dialogs behind Replace file, Rename or move, and Duplicate. [onMoved] leaves a page whose file has gone. */
@Composable
internal fun FileChangeDialogs(vm: FileViewModel, change: FileChange?, onClose: () -> Unit, onMoved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val working by vm.working.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Picked?>(null) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val fileName = vm.path.substringAfterLast('/')

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { readPicked(context, uri) }
            if (bytes == null) {
                toast("Couldn’t read that file. The limit is 40 MB.")
            } else {
                error = null
                message = ""
                picked = Picked(Downloads.displayName(context, uri) ?: "file", bytes)
            }
        }
    }
    // Choosing "Replace file" opens the phone's picker straight away.
    androidx.compose.runtime.LaunchedEffect(change) {
        if (change == FileChange.REPLACE) {
            onClose()
            picker.launch(arrayOf("*/*"))
        }
    }

    picked?.let { p ->
        AlertDialog(
            onDismissRequest = { if (!working) picked = null },
            title = { Text("Replace $fileName?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("With ${p.name} (${formatSize(p.bytes.size.toLong())}). The file keeps its name, and the old version goes to Trash.")
                    if (!p.name.substringAfterLast('.', "").equals(fileName.substringAfterLast('.', ""), ignoreCase = true)) {
                        Text("These are different file types.", color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(message, { message = it }, label = { Text("Commit message") }, placeholder = { Text("Replace ${vm.path}") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !working, onClick = {
                    vm.replace(p.bytes, message, onDone = { picked = null; toast("File replaced") }, onError = { error = it })
                }) { Text(if (working) "Replacing…" else "Replace") }
            },
            dismissButton = { TextButton(onClick = { picked = null }, enabled = !working) { Text("Cancel") } },
        )
    }

    if (change == FileChange.RENAME || change == FileChange.DUPLICATE) {
        val keep = change == FileChange.DUPLICATE
        var path by remember(change) {
            val dot = fileName.lastIndexOf('.')
            val copy = if (dot > 0) fileName.substring(0, dot) + "-copy" + fileName.substring(dot) else "$fileName-copy"
            mutableStateOf(if (keep) vm.path.removeSuffix(fileName) + copy else vm.path)
        }
        AlertDialog(
            onDismissRequest = { if (!working) onClose() },
            title = { Text(if (keep) "Duplicate file" else "Rename or move") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Folders in the path are created as needed.")
                    OutlinedTextField(path, { path = it; error = null }, label = { Text("New path") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !working && path.isNotBlank() && path.trim().trim('/') != vm.path, onClick = {
                    vm.relocate(path, keep, onDone = {
                        onClose()
                        toast(if (keep) "Copy created" else "File moved")
                        if (!keep) onMoved()
                    }, onError = { error = it })
                }) { Text(if (working) "Working…" else if (keep) "Duplicate" else "Rename") }
            },
            dismissButton = { TextButton(onClick = onClose, enabled = !working) { Text("Cancel") } },
        )
    }
}
