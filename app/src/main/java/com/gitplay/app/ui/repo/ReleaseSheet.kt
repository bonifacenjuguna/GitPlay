@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.upload.UploadScanner
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.edit.DropdownField
import com.gitplay.app.ui.edit.SwitchRow
import com.gitplay.app.ui.downloads.rememberNotificationAsk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private data class Attachment(val uri: Uri, val name: String, val size: Long)

/** The next patch, minor, major and beta after [last], e.g. v1.0.0 -> v1.0.1. */
private fun nextTags(last: String?): List<String> {
    if (last == null) return listOf("v0.1.0", "v1.0.0", "v1.0.0-beta.1")
    val m = Regex("^(v?)(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})").find(last) ?: return emptyList()
    val (v, a, b, c) = m.destructured
    val minor = "$v$a.${b.toInt() + 1}.0"
    return listOf("$v$a.$b.${c.toInt() + 1}", minor, "$v${a.toInt() + 1}.0.0", "$minor-beta.1")
}

/** Create a release, or edit [editing]. */
@Composable
fun ReleaseSheet(vm: RepoDetailViewModel, editing: GhRelease? = null, latest: Boolean = false, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uploader = (context.applicationContext as GitPlayApp).container.releaseUploader
    val busy by vm.busy.collectAsStateWithLifecycle()
    val branchState by vm.branches.collectAsStateWithLifecycle()
    val released by vm.releases.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val withNotifications = rememberNotificationAsk()

    var tag by remember { mutableStateOf(editing?.tagName.orEmpty()) }
    var target by remember { mutableStateOf(editing?.target?.ifBlank { null } ?: vm.defaultBranch()) }
    var title by remember { mutableStateOf(editing?.name.orEmpty()) }
    var notes by remember { mutableStateOf(editing?.body.orEmpty()) }
    var generate by remember { mutableStateOf(true) }
    var draft by remember { mutableStateOf(editing?.draft ?: false) }
    var pre by remember { mutableStateOf(editing?.prerelease ?: false) }
    var files by remember { mutableStateOf(listOf<Attachment>()) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    val info = UploadScanner.describe(context.contentResolver, uri)
                    Attachment(uri, info?.first ?: "file", info?.second ?: -1)
                }
            }
            files = (files + picked).distinctBy { it.uri }
        }
    }

    fun typed(value: String) {
        tag = value.replace(' ', '-')
        if (editing == null && listOf("alpha", "beta", "-rc").any { tag.contains(it, ignoreCase = true) }) pre = true
    }

    // A release that isn't public yet and has files is saved as a draft first and published by the uploader once the
    // last file is up, so the release and its files appear together. An already public release has nothing to wait for.
    val waitForFiles = files.isNotEmpty() && !draft && (editing == null || editing.draft)

    /** Queues the picked files; names already on the release are reported by the uploader, never overwritten. */
    fun finish(releaseId: Long) {
        if (files.isNotEmpty()) uploader.add(vm.owner, vm.name, releaseId, files.map { it.uri }, publishWhenDone = if (waitForFiles) tag.trim() else null)
        onDismiss()
    }

    fun save() {
        error = null
        if (editing == null) {
            vm.createRelease(
                tag, target, title, notes, draft || waitForFiles, pre, generate && notes.isBlank(), { finish(it.id) }, { error = it },
                message = if (waitForFiles) "Uploading files. ${tag.trim()} publishes when they’re done" else null,
            )
        } else {
            val changes = buildJsonObject {
                put("tag_name", tag.trim())
                if (target != editing.target) put("target_commitish", target)
                put("name", title.trim())
                put("body", notes)
                put("draft", draft || waitForFiles)
                put("prerelease", pre)
            }
            vm.changeRelease(
                editing.id, changes, if (waitForFiles) "Uploading files. The release publishes when they’re done" else "Release updated",
                { finish(editing.id) }, { error = it },
            )
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (editing == null) "New release" else "Edit release", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                tag, ::typed, label = { Text("Tag") }, placeholder = { Text("v1.0.0") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Created from the branch below if it doesn’t exist yet.") },
            )
            if (editing == null && released.loaded) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    nextTags(released.items.firstOrNull()?.tagName).forEach { next ->
                        FilterChip(selected = tag == next, onClick = { typed(next) }, label = { Text(next) })
                    }
                }
            }
            // How it will be labelled in the list.
            ReleaseTags(tag, title, draft, pre, latest = if (editing == null) !draft && !pre else latest && !draft && !pre)
            val branches = (branchState as? UiState.Success)?.data?.map { it.name }.orEmpty()
            DropdownField("Target branch", target, branches.ifEmpty { listOf(target) }, { target = it })
            OutlinedTextField(
                title, { title = it }, label = { Text("Release title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                notes, { notes = it }, label = { Text("Release notes (Markdown)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            files.forEach { file ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileTypeIcon(file.name, isDir = false, size = 20.dp)
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (file.size >= 0) Text(formatSize(file.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { files = files - file }) { Icon(Icons.Default.Close, "Remove ${file.name}", Modifier.size(20.dp)) }
                }
            }
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(Ic.Upload), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (files.isEmpty()) "Add files" else "Add more files")
            }

            if (editing == null) SwitchRow("Generate notes from commits", generate, { generate = it })
            SwitchRow("Save as draft", draft, { draft = it })
            SwitchRow("Pre-release", pre, { pre = it })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (waitForFiles) Text(
                "The release is published after the last file finishes uploading.",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { if (files.isEmpty()) save() else withNotifications(::save) }, enabled = tag.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (editing != null) "Save changes" else if (draft) "Save draft" else "Publish release")
            }
        }
    }
}
