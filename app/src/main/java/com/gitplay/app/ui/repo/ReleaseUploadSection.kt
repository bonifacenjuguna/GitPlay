package com.gitplay.app.ui.repo

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.model.GhAsset
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.data.upload.AssetJob
import com.gitplay.app.data.upload.AssetStage
import com.gitplay.app.data.upload.sameAssetName
import com.gitplay.app.data.upload.UploadScanner
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.TransferRow
import com.gitplay.app.ui.components.transferLine
import com.gitplay.app.ui.downloads.rememberNotificationAsk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class PendingAssets(val all: List<Uri>, val clashes: Map<Uri, String>)

/** Returns a function that opens the file picker for [release], asking first before replacing anything. */
@Composable
fun rememberAssetPicker(owner: String, repo: String, release: GhRelease): () -> Unit {
    val context = LocalContext.current
    val uploader = (context.applicationContext as GitPlayApp).container.releaseUploader
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<PendingAssets?>(null) }
    val withNotifications = rememberNotificationAsk()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val clashes = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val name = UploadScanner.describe(context.contentResolver, uri)?.first ?: return@mapNotNull null
                    if (release.assets.any { sameAssetName(it.name, name) }) uri to name else null
                }.toMap()
            }
            if (clashes.isEmpty()) withNotifications { uploader.add(owner, repo, release.id, uris) } else confirm = PendingAssets(uris, clashes)
        }
    }

    confirm?.let { picked ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Replace existing files?") },
            text = {
                Text(
                    picked.clashes.values.joinToString("\n") +
                        "\n\nThe old file is deleted before the new one uploads, and its download count is lost.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    withNotifications { uploader.add(owner, repo, release.id, picked.all, replace = picked.clashes.keys) }
                }) { Text("Replace", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirm = null
                    withNotifications { uploader.add(owner, repo, release.id, picked.all - picked.clashes.keys) }
                }) { Text("Skip these") }
            },
        )
    }

    return { picker.launch(arrayOf("*/*")) }
}

/**
 * Upload progress under a release, plus "Add files". Rows are flat with a hairline between them. A release that is
 * waiting for its files says so, because it will only go public once the last one is up.
 */
@Composable
fun ReleaseUploadSection(release: GhRelease, onAdd: () -> Unit) {
    val context = LocalContext.current
    val uploader = (context.applicationContext as GitPlayApp).container.releaseUploader
    val all by uploader.jobs.collectAsStateWithLifecycle()
    val held by uploader.held.collectAsStateWithLifecycle()
    val jobs = all.filter { it.releaseId == release.id }
    val clipboard = LocalClipboardManager.current
    val scheme = MaterialTheme.colorScheme

    Column {
        if (release.id in held) {
            Text(
                "Publishes when every file is uploaded",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
            )
        }
        jobs.forEachIndexed { index, job ->
            if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
            JobRow(job, onRemove = { uploader.remove(job.id) }, onRetry = { uploader.retry(job.id) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onAdd) {
                Icon(painterResource(Ic.Upload), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add files")
            }
            val sums = jobs.mapNotNull { j -> j.sha256?.let { "$it  ${j.name}" } }
            if (sums.isNotEmpty()) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(sums.joinToString("\n"))) }) {
                    Icon(painterResource(Ic.Copy), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SHA-256")
                }
            }
        }
    }
}

@Composable
private fun JobRow(job: AssetJob, onRemove: () -> Unit, onRetry: () -> Unit) {
    val active = job.stage == AssetStage.UPLOADING || job.stage == AssetStage.QUEUED
    TransferRow(
        fileName = job.name,
        title = job.name,
        status = when (job.stage) {
            AssetStage.QUEUED -> "Waiting"
            AssetStage.UPLOADING ->
                if (job.sent >= job.size && job.size > 0) "Finishing…" else transferLine(job.sent, job.size.coerceAtLeast(0), job.bytesPerSecond)
            AssetStage.DONE -> "Uploaded"
            AssetStage.FAILED -> job.error ?: "Upload failed"
        },
        fraction = if (job.stage == AssetStage.UPLOADING && job.size > 0) job.sent.toFloat() / job.size else if (job.stage == AssetStage.QUEUED) 0f else null,
        active = active,
        error = job.stage == AssetStage.FAILED,
    ) {
        if (job.stage == AssetStage.FAILED) TextButton(onClick = onRetry) { Text("Retry") }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Close, if (job.stage == AssetStage.DONE) "Dismiss" else "Cancel upload", Modifier.size(20.dp))
        }
    }
}

@Composable
fun DeleteAssetButton(owner: String, repo: String, asset: GhAsset) {
    val context = LocalContext.current
    val gitHub = (context.applicationContext as GitPlayApp).container.gitHub
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    IconButton(onClick = { error = null; ask = true }) {
        Icon(Icons.Default.Delete, "Delete ${asset.name}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Delete this file?") },
        text = { Text(error ?: "${asset.name} is removed from the release. This can’t be undone.") },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    safeCall { gitHub.deleteReleaseAsset(owner, repo, asset.id) }.fold(
                        onSuccess = { ask = false },
                        onFailure = { error = it.toUserMessage() },
                    )
                }
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
    )
}
