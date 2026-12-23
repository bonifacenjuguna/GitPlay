@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.edit

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.gitplay.app.ui.CommitForm
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.upload.ArchiveFormat
import com.gitplay.app.data.upload.ChangeStatus
import com.gitplay.app.data.upload.DiffKind
import com.gitplay.app.data.upload.DiffLine
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import com.gitplay.app.data.upload.LineDiffResult
import com.gitplay.app.data.upload.SourceKind
import com.gitplay.app.data.upload.UploadPlanner
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.CommitResult
import com.gitplay.app.ui.CommitStage
import com.gitplay.app.ui.DiffState
import com.gitplay.app.ui.EditorEvent
import com.gitplay.app.ui.Preview
import com.gitplay.app.ui.PreviewRow
import com.gitplay.app.ui.RemoteState
import com.gitplay.app.ui.ScanState
import com.gitplay.app.ui.StagedSource
import com.gitplay.app.ui.UploadViewModel
import com.gitplay.app.ui.active
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LocalBase
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.theme.MonoFont

private val NewColor = Color(0xFF2EA043)
private val ChangedColor = Color(0xFF1B6BFF)
private val DeleteColor = Color(0xFFD1242F)
private val SkipColor = Color(0xFFD97706)

/** Offered first in the "Archive" picker. Providers label archives inconsistently, so generic binary is allowed too. */
private val ARCHIVE_MIME_TYPES = arrayOf(
    "application/zip", "application/x-zip-compressed", "application/x-7z-compressed",
    "application/vnd.rar", "application/x-rar-compressed", "application/x-rar",
    "application/x-tar", "application/gzip", "application/x-gzip", "application/x-compressed-tar",
    "application/x-bzip2", "application/x-xz", "application/octet-stream",
)

private fun accentFor(format: ArchiveFormat?): Color = when (format) {
    ArchiveFormat.ZIP -> Color(0xFFD97706)
    ArchiveFormat.SEVEN_Z -> Color(0xFF7C3AED)
    ArchiveFormat.RAR -> Color(0xFFBE185D)
    ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ -> Color(0xFF0E7490)
    ArchiveFormat.GZ, ArchiveFormat.BZ2, ArchiveFormat.XZ, ArchiveFormat.ZSTD -> Color(0xFF4D7C0F)
    null -> Color(0xFF6B7280)
}

private enum class RowFilter(val label: String) {
    ALL("All"), NEW("New"), CHANGED("Changed"), UNCHANGED("Unchanged"), SKIPPED("Skipped"), DELETED("Deleted"), CONFLICTS("Conflicts");

    fun matches(row: PreviewRow): Boolean = when (this) {
        ALL -> true
        NEW -> row.status == ChangeStatus.NEW
        CHANGED -> row.status == ChangeStatus.MODIFIED
        UNCHANGED -> row.status == ChangeStatus.UNCHANGED
        SKIPPED -> row.status == ChangeStatus.SKIPPED
        DELETED -> row.status == ChangeStatus.DELETE
        CONFLICTS -> row.status == ChangeStatus.CONFLICT
    }
}

/**
 * Upload files, folders and archives into a repository as ONE commit.
 * Nothing is unpacked or committed on its own: the person chooses what an archive does (and unlocks it when it has a
 * password), sees exactly what will change (compared with the branch), unticks anything they don't want, and only then commits.
 */
@Composable
fun UploadScreen(vm: UploadViewModel, actions: Actions) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val commit by vm.commit.collectAsStateWithLifecycle()
    val branch by vm.branch.collectAsStateWithLifecycle()
    val remote by vm.remote.collectAsStateWithLifecycle()
    val progress by vm.scanProgress.collectAsStateWithLifecycle()
    val stage by vm.stage.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val diffs by vm.diffs.collectAsStateWithLifecycle()

    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(RowFilter.ALL) }
    var query by remember { mutableStateOf("") }
    val working = stage != null
    val dirty = sources.isNotEmpty() && result == null
    val imeVisible = WindowInsets.isImeVisible

    val filesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.addFiles(uris) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> vm.addFolder(uri) }
    val pickFiles = { filesPicker.launch(arrayOf("*/*")) }
    val pickArchives = { filesPicker.launch(ARCHIVE_MIME_TYPES) }
    val pickFolder = { folderPicker.launch(null) }

    BackHandler(enabled = working || dirty) { if (working) confirmCancel = true else confirmDiscard = true }
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is EditorEvent.Saved -> if (event.openPr) actions.pullFromEditor(vm.owner, vm.name, event.branch) else actions.back()
            }
        }
    }

    val visible = remember(preview.rows, filter, query) {
        val needle = query.trim()
        preview.rows.filter { filter.matches(it) && (needle.isEmpty() || it.path.contains(needle, ignoreCase = true)) }
    }
    val count = preview.added + preview.modified
    val commitLabel = when {
        count > 0 && preview.deleted > 0 -> "Commit $count ${if (count == 1) "file" else "files"} and delete ${preview.deleted}"
        count > 0 -> "Commit $count ${if (count == 1) "file" else "files"}" + if (commit.newBranch && !preview.emptyRepo) " to new branch" else ""
        preview.deleted > 0 -> "Delete ${preview.deleted} ${if (preview.deleted == 1) "file" else "files"}"
        else -> "Commit"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = "Upload",
                subtitle = "${vm.owner}/${vm.name}" + (branch?.let { " · $it" } ?: ""),
                onBack = { if (working) confirmCancel = true else if (dirty) confirmDiscard = true else actions.back() },
                actions = {
                    if (dirty && !working) TextButton(onClick = vm::clearAll) { Text("Clear") }
                },
            )
        },
        bottomBar = {
            // The commit button is always one thumb away, however long the preview gets. It steps aside while typing.
            if (dirty && !imeVisible && error == null) {
                CommitBar(
                    preview = preview,
                    stage = stage,
                    label = commitLabel,
                    onCommit = { if (preview.deleted > 0) confirmDelete = true else vm.commit() },
                    onCancel = { confirmCancel = true },
                )
            }
        },
    ) { padding ->
        val finished = result
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (finished != null) {
                item(key = "done") {
                    SuccessPanel(
                        result = finished,
                        repo = "${vm.owner}/${vm.name}",
                        onView = { actions.commit(vm.owner, vm.name, finished.commitSha) },
                        onDone = actions.back,
                        onMore = vm::startOver,
                    )
                }
                return@LazyColumn
            }
            val failure = error
            if (failure != null && stage == null) {
                item(key = "failed") {
                    FailurePanel(
                        message = failure,
                        onRetry = { vm.clearError(); vm.commit() },
                        onBack = vm::clearError,
                    )
                }
                return@LazyColumn
            }

            if (sources.isEmpty()) {
                item(key = "empty") {
                    EmptyState(repo = vm.name, onFiles = pickFiles, onFolder = pickFolder, onArchive = pickArchives)
                }
            } else {
                item(key = "add") {
                    AddMoreRow(enabled = !working, onFiles = pickFiles, onFolder = pickFolder, onArchive = pickArchives)
                }
            }

            notice?.let { message -> item(key = "notice") { DismissibleNote(message, vm::dismissNotice) } }

            items(sources, key = { it.id }) { source ->
                SourceCard(
                    source = source,
                    found = progress[source.id],
                    enabled = !working,
                    onRemove = { vm.remove(source.id) },
                    onExtract = { vm.setExtract(source.id, it) },
                    onStrip = { vm.setStripWrapper(source.id, it) },
                    onFolderName = { vm.setIncludeFolderName(source.id, it) },
                    onRetry = { vm.retryScan(source.id) },
                    onUnlock = { vm.unlock(source.id, it) },
                )
            }

            if (sources.isNotEmpty()) {
                item(key = "options") {
                    OptionsCard(
                        dir = options.dir,
                        repo = vm.name,
                        dirError = preview.dirError,
                        skipJunk = options.skipJunk,
                        deleteMissing = options.deleteMissing,
                        showReplace = !preview.remoteIncomplete && !preview.emptyRepo,
                        enabled = !working,
                        onDir = vm::setDir,
                        onSkipJunk = vm::setSkipJunk,
                        onDeleteMissing = vm::setDeleteMissing,
                    )
                }

                item(key = "commit-form") {
                    CommitCard(
                        form = commit,
                        onChange = vm::setCommit,
                        baseBranch = branch,
                        messageHint = preview.suggestedMessage.ifBlank { "Add files" },
                        emptyRepo = preview.emptyRepo,
                        enabled = !working,
                    )
                }

                changesItems(
                    preview = preview,
                    remote = remote,
                    visible = visible,
                    diffs = diffs,
                    onLoadDiff = vm::loadDiff,
                    enabled = !working,
                    filter = filter,
                    onFilter = { filter = it },
                    query = query,
                    onQuery = { query = it },
                    onRecheck = vm::recheck,
                    onToggle = vm::setIncluded,
                    onToggleMany = vm::setIncludedAll,
                )

            }
        }
    }

    if (confirmDiscard) {
        DiscardDialog(what = "your selection", onDiscard = { confirmDiscard = false; actions.back() }, onStay = { confirmDiscard = false })
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Stop uploading?") },
            text = { Text("Nothing has been committed yet, so your repository stays exactly as it was.") },
            confirmButton = {
                TextButton(onClick = { confirmCancel = false; vm.cancelCommit() }) { Text("Stop") }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep going") } },
        )
    }
    if (confirmDelete) {
        val where = if (options.dir.isBlank()) "the whole repository" else "“${options.dir.trim().trim('/')}/”"
        val message = "This commit deletes ${preview.deleted} ${if (preview.deleted == 1) "file" else "files"} in $where that aren’t part of this upload. " +
            "They stay in the repository’s history, but they’ll be gone from the branch."
        if (options.dir.isBlank()) {
            TypeToConfirmDialog(
                title = "Replace the whole repository?",
                message = message,
                phrase = "replace",
                confirmLabel = "Commit",
                onConfirm = { confirmDelete = false; vm.commit() },
                onDismiss = { confirmDelete = false },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete ${preview.deleted} ${if (preview.deleted == 1) "file" else "files"}?") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = false; vm.commit() }) {
                        Text("Commit", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------- picking

@Composable
private fun EmptyState(repo: String, onFiles: () -> Unit, onFolder: () -> Unit, onArchive: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Add to $repo", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Choose what to upload. Nothing is committed until you’ve seen exactly what changes.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilesDropZone(onFiles)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SourceTile("Folder", "Keeps its subfolders", onFolder, Modifier.weight(1f).fillMaxHeight()) {
                FileTypeIcon("src", isDir = true, size = 28.dp)
            }
            SourceTile("Archive", "Zip, 7z, rar and more", onArchive, Modifier.weight(1f).fillMaxHeight()) {
                FileTypeIcon("archive.zip", isDir = false, size = 28.dp)
            }
        }
        ArchiveSupport()
        HowItWorks()
        InfoNote(
            "Archives are unpacked for you; switch one to “Upload as file” to keep it as a single file. " +
                "Android doesn’t let apps pick a storage root or the Downloads folder itself. Choose a folder inside them.",
        )
    }
}

/** The main way in: a big dashed "drop" area (the universal sign for "put things here") with a little stack of pages. */
@Composable
private fun FilesDropZone(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dash = scheme.primary.copy(alpha = .5f)
    Surface(onClick = onClick, shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind {
                    val w = 1.5.dp.toPx()
                    drawRoundRect(
                        dash,
                        topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx()),
                        style = Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(16f, 11f))),
                    )
                }
                .padding(vertical = 24.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PageStack()
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Choose files", style = MaterialTheme.typography.titleMedium)
                Text("Any type, as many as you like", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PageStack() {
    val scheme = MaterialTheme.colorScheme
    val paper = RoundedCornerShape(10.dp)
    Box(Modifier.size(width = 96.dp, height = 74.dp), contentAlignment = Alignment.Center) {
        listOf(-12f to (-20).dp, 12f to 20.dp).forEach { (angle, dx) ->
            Box(
                Modifier.offset(x = dx, y = 3.dp).size(width = 44.dp, height = 56.dp).rotate(angle).clip(paper)
                    .background(scheme.surfaceContainerLowest).border(1.dp, scheme.outlineVariant, paper),
            )
        }
        Box(
            Modifier.size(width = 52.dp, height = 64.dp).clip(RoundedCornerShape(12.dp)).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(Ic.FilePlus), null, Modifier.size(28.dp), tint = scheme.onPrimary) }
    }
}

@Composable
private fun SourceTile(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) { icon() }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ArchiveSupport() {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(Ic.Archive), null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                Text("Archives it can open", style = MaterialTheme.typography.titleSmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.RAR, ArchiveFormat.TAR_GZ,
                    ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR, ArchiveFormat.GZ,
                ).forEach { Tag(it.label, accent = accentFor(it)) }
            }
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(Ic.Lock), null, Modifier.padding(top = 2.dp).size(16.dp), tint = scheme.onSurfaceVariant)
                Text(
                    "Password-protected zip, 7z and rar files work too. You’ll be asked for the password.",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** An honest three-step sequence, so numbering-by-icon and the connecting line carry real order. */
@Composable
private fun HowItWorks() {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("What happens next", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            StepDot(Ic.Upload, "Pick")
            Box(Modifier.weight(1f).padding(top = 17.dp).height(2.dp).clip(CircleShape).background(scheme.outlineVariant))
            StepDot(Ic.Eye, "Review")
            Box(Modifier.weight(1f).padding(top = 17.dp).height(2.dp).clip(CircleShape).background(scheme.outlineVariant))
            StepDot(Ic.Commit, "One commit")
        }
    }
}

@Composable
private fun StepDot(icon: Int, label: String) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun AddMoreRow(enabled: Boolean, onFiles: () -> Unit, onFolder: () -> Unit, onArchive: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onFiles, enabled = enabled, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) {
            Icon(painterResource(Ic.FilePlus), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Files", maxLines = 1)
        }
        OutlinedButton(onClick = onFolder, enabled = enabled, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) {
            Icon(painterResource(Ic.Folder), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Folder", maxLines = 1)
        }
        OutlinedButton(onClick = onArchive, enabled = enabled, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) {
            Icon(painterResource(Ic.Archive), null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Archive", maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------------------------- sources

@Composable
private fun SourceCard(
    source: StagedSource,
    found: Int?,
    enabled: Boolean,
    onRemove: () -> Unit,
    onExtract: (Boolean) -> Unit,
    onStrip: (Boolean) -> Unit,
    onFolderName: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onUnlock: (String) -> Unit,
) {
    val isArchive = source.kind == SourceKind.ARCHIVE
    val state = source.active
    val ready = (state as? ScanState.Ready)?.result
    val inside = source.contents
    val insideReady = (inside as? ScanState.Ready)?.result
    val wrapper = if (isArchive && source.extract) ready?.entries?.let { UploadPlanner.wrapperOf(it) } else null
    val reading = state is ScanState.Scanning || state is ScanState.Idle
    val lookingInside = isArchive && !source.extract && inside is ScanState.Scanning
    var unlockOpen by remember { mutableStateOf(false) }

    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FileTypeIcon(source.name, isDir = source.kind == SourceKind.FOLDER)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(source.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (reading || lookingInside) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                        if (isArchive && source.format != null) Tag(source.format.label, accent = accentFor(source.format))
                        if (inside is ScanState.NeedsPassword || insideReady?.encrypted == true) {
                            Tag("Locked", accent = SkipColor, icon = null)
                        }
                        val detail = when {
                            reading -> if (found != null && found > 0) "Reading… $found files" else "Reading…"
                            lookingInside -> if (found != null && found > 0) "Looking inside… $found files" else "Looking inside…"
                            isArchive && source.extract && ready != null ->
                                "${ready.entries.size} files · ${formatSize(ready.entries.sumOf { it.size })} unpacked"
                            isArchive && insideReady != null ->
                                listOfNotNull(
                                    if (source.size >= 0) formatSize(source.size) else null,
                                    "${insideReady.entries.size} files inside",
                                ).joinToString(" · ")
                            source.kind == SourceKind.FOLDER && ready != null ->
                                "${ready.entries.size} files · ${formatSize(ready.entries.sumOf { it.size })}"
                            source.size >= 0 -> formatSize(source.size)
                            else -> null
                        }
                        if (detail != null) {
                            Text(
                                detail, Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(onClick = onRemove, enabled = enabled) { Icon(Icons.Default.Close, "Remove ${source.name}") }
            }

            if (isArchive) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = source.extract, onClick = { onExtract(true) }, enabled = enabled,
                        label = { Text("Extract contents", maxLines = 1) }, modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = !source.extract, onClick = { onExtract(false) }, enabled = enabled,
                        label = { Text("Upload as file", maxLines = 1) }, modifier = Modifier.weight(1f),
                    )
                }
            }

            when {
                // Locked: ask for the password right where the problem is.
                isArchive && inside is ScanState.NeedsPassword && (source.extract || unlockOpen || inside.wrong) ->
                    UnlockPanel(wrong = inside.wrong, enabled = enabled, onUnlock = onUnlock)
                isArchive && inside is ScanState.NeedsPassword ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Password-protected. Enter the password to look inside or extract it.",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { unlockOpen = true }, enabled = enabled) { Text("Unlock") }
                    }
                state is ScanState.Failed -> {
                    Text(state.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Row {
                        TextButton(onClick = onRetry, enabled = enabled) { Text("Try again") }
                        if (isArchive && source.extract) {
                            TextButton(onClick = { onExtract(false) }, enabled = enabled) { Text("Upload as file instead") }
                        }
                    }
                }
                // The archive can still be uploaded as it is; just say why it cannot be opened.
                isArchive && !source.extract && inside is ScanState.Failed ->
                    Text(
                        "Can’t look inside: ${inside.message.replaceFirstChar { it.lowercase() }}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }

            if (isArchive && source.extract && ready != null) {
                when {
                    ready.entries.isEmpty() -> Text("This archive has no files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    wrapper != null -> CompactSwitch(
                        title = "Remove wrapper folder “$wrapper”",
                        subtitle = if (source.stripWrapper) "Files go straight into your destination folder." else "Files keep the “$wrapper/” folder.",
                        checked = source.stripWrapper, onChange = onStrip, enabled = enabled,
                    )
                    else -> Text("No wrapper folder, so files keep their paths.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (source.kind == SourceKind.FOLDER && ready != null) {
                if (ready.entries.isEmpty()) {
                    Text("This folder has no files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    CompactSwitch(
                        title = "Keep the folder name",
                        subtitle = if (source.includeFolderName) "Files go into “${source.name}/”." else "Files go straight into your destination folder.",
                        checked = source.includeFolderName, onChange = onFolderName, enabled = enabled,
                    )
                }
            }
            if (ready != null && ready.ignored > 0 && source.kind != SourceKind.FILE && (source.kind == SourceKind.FOLDER || source.extract)) {
                Text(
                    "Ignored ${ready.ignored} ${if (ready.ignored == 1) "item" else "items"} in .git or node_modules.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Password entry for a locked archive. The password is kept in memory only and is never written anywhere. */
@Composable
private fun UnlockPanel(wrong: Boolean, enabled: Boolean, onUnlock: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val submit = { if (password.isNotEmpty()) onUnlock(password) }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Lock, null, Modifier.size(20.dp), tint = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Column {
                    Text("Password required", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (wrong) "That password didn’t work, or the archive is damaged."
                        else "This archive is encrypted. Enter its password to see and extract what’s inside.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                isError = wrong,
                enabled = enabled,
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { submit() }, enabled = enabled && password.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Unlock") }
        }
    }
}

@Composable
private fun CompactSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun DismissibleNote(message: String, onDismiss: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Dismiss") }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- commit card

/** Message, optional description and where it goes, in one glass card that sits above the list of changes. */
@Composable
private fun CommitCard(
    form: CommitForm,
    onChange: (CommitForm) -> Unit,
    baseBranch: String?,
    messageHint: String,
    emptyRepo: Boolean,
    enabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    var describe by remember { mutableStateOf(form.description.isNotBlank()) }
    Column(
        Modifier.fillMaxWidth().liquidGlass(shape, 24.dp, rememberAmbient(), depth = 24.dp).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(Ic.Commit), null, Modifier.size(18.dp), tint = scheme.primary)
            Text("Commit", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (!describe) TextButton(onClick = { describe = true }, enabled = enabled) { Text("Add description") }
        }
        OutlinedTextField(
            value = form.message,
            onValueChange = { onChange(form.copy(message = it, newBranch = if (emptyRepo) false else form.newBranch)) },
            label = { Text("Message") },
            placeholder = { Text(messageHint) },
            singleLine = true,
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        CommitTypeChips(form.message) { onChange(form.copy(message = it)) }
        TagField(form.tag, { onChange(form.copy(tag = it)) }, enabled)
        if (describe) {
            OutlinedTextField(
                value = form.description,
                onValueChange = { onChange(form.copy(description = it)) },
                label = { Text("Description (optional)") },
                minLines = 2,
                maxLines = 6,
                enabled = enabled,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (emptyRepo) {
            Text(
                "This repository has no commits yet, so the first upload goes straight to its default branch.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.onSurface.copy(alpha = 0.07f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DestinationOption("To ${baseBranch ?: "default branch"}", !form.newBranch, enabled, Modifier.weight(1f)) { onChange(form.copy(newBranch = false)) }
                DestinationOption("New branch", form.newBranch, enabled, Modifier.weight(1f)) { onChange(form.copy(newBranch = true)) }
            }
            Text(
                if (form.newBranch) "Keeps the original safe and lets you review it in a pull request." else "Goes live immediately.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            if (form.newBranch) {
                OutlinedTextField(
                    value = form.branchName,
                    onValueChange = { onChange(form.copy(branchName = it.replace(' ', '-'))) },
                    label = { Text("New branch name") },
                    singleLine = true,
                    enabled = enabled,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SwitchRow(
                    title = "Open a pull request next",
                    checked = form.openPr,
                    onChange = { onChange(form.copy(openPr = it)) },
                    enabled = enabled,
                )
            }
        }
    }
}

@Composable
private fun DestinationOption(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.primary else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------------------------------- options

@Composable
private fun OptionsCard(
    dir: String,
    repo: String,
    dirError: String?,
    skipJunk: Boolean,
    deleteMissing: Boolean,
    showReplace: Boolean,
    enabled: Boolean,
    onDir: (String) -> Unit,
    onSkipJunk: (Boolean) -> Unit,
    onDeleteMissing: (Boolean) -> Unit,
) {
    val cleaned = dir.trim().trim('/')
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = dir,
            onValueChange = onDir,
            label = { Text("Destination folder (empty = repository root)") },
            placeholder = { Text("assets/images") },
            supportingText = { Text(dirError ?: ("Goes to $repo/$cleaned").trimEnd('/') + "/") },
            isError = dirError != null,
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow(
            title = "Skip junk files",
            subtitle = ".DS_Store, __MACOSX, Thumbs.db and similar leftovers",
            checked = skipJunk,
            onChange = onSkipJunk,
            enabled = enabled,
        )
        if (showReplace) {
            SwitchRow(
                title = "Replace folder contents",
                subtitle = "Also delete files in ${if (cleaned.isEmpty()) "the whole repository" else "“$cleaned/”"} that aren’t in this upload.",
                checked = deleteMissing,
                onChange = onDeleteMissing,
                enabled = enabled,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------- preview

private fun LazyListScope.changesItems(
    preview: Preview,
    remote: RemoteState,
    visible: List<PreviewRow>,
    diffs: Map<String, DiffState>,
    onLoadDiff: (PreviewRow, Boolean) -> Unit,
    enabled: Boolean,
    filter: RowFilter,
    onFilter: (RowFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onRecheck: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onToggleMany: (Collection<String>, Boolean) -> Unit,
) {
    if (preview.remoteIncomplete || preview.warnings.isNotEmpty()) {
        item(key = "changes-notes") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preview.remoteIncomplete) InfoNote("This repository is very large, so GitHub only sent part of it. Changes are compared folder by folder.")
                preview.warnings.forEach { InfoNote(it) }
            }
        }
    }
    item(key = "changes") {
        ChangesCard(preview, remote, visible, diffs, onLoadDiff, enabled, filter, onFilter, query, onQuery, onRecheck, onToggle, onToggleMany)
    }
}

/**
 * Every change in one glass card of fixed maximum height that scrolls on its own, so a 3,000-file upload doesn't push
 * everything else a mile down the page. The checkbox in the header selects (or clears) everything currently shown.
 */
@Composable
private fun ChangesCard(
    preview: Preview,
    remote: RemoteState,
    visible: List<PreviewRow>,
    diffs: Map<String, DiffState>,
    onLoadDiff: (PreviewRow, Boolean) -> Unit,
    enabled: Boolean,
    filter: RowFilter,
    onFilter: (RowFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onRecheck: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onToggleMany: (Collection<String>, Boolean) -> Unit,
) {
    // One file is open at a time, so the card stays a sensible size.
    var openKey by remember { mutableStateOf<String?>(null) }
    val anyOpen = openKey != null && visible.any { it.canExpand && it.diffKey == openKey }
    val selectable = visible.filter { it.selectable }
    val ticked = selectable.count { it.included }
    val master = when {
        selectable.isEmpty() || ticked == 0 -> ToggleableState.Off
        ticked == selectable.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val compared = when (remote) {
        RemoteState.Loading -> "Checking the repository…"
        is RemoteState.Failed -> "Couldn’t check the repository."
        is RemoteState.Ready -> "Compared with ${preview.comparedWith ?: "the branch"}"
    }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().liquidGlass(shape, 24.dp, rememberAmbient(), depth = 24.dp).padding(bottom = 4.dp)) {
        Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TriStateCheckbox(
                state = master,
                onClick = { onToggleMany(selectable.map { it.path }, master != ToggleableState.On) },
                enabled = enabled && selectable.isNotEmpty(),
            )
            Column(Modifier.weight(1f)) {
                Text("Changes", style = MaterialTheme.typography.titleSmall)
                Text(compared, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onRecheck, enabled = enabled && remote !is RemoteState.Loading) { Icon(Icons.Default.Refresh, "Check again") }
        }

        if (preview.rows.isNotEmpty()) {
            // The pills are the counters too: a coloured dot, the label and how many.
            val counts = RowFilter.entries.associateWith { f -> preview.rows.count { f.matches(it) } }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RowFilter.entries.filter { it == RowFilter.ALL || (counts[it] ?: 0) > 0 }.forEach { f ->
                    val dot = when (f) {
                        RowFilter.NEW -> NewColor
                        RowFilter.CHANGED -> ChangedColor
                        RowFilter.DELETED, RowFilter.CONFLICTS -> DeleteColor
                        RowFilter.SKIPPED -> SkipColor
                        else -> null
                    }
                    FilterPill(f.label, counts[f] ?: 0, dot, filter == f) { onFilter(f) }
                }
            }
            if (preview.rows.size > 8) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    placeholder = { Text("Filter ${preview.rows.size} files") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, "Clear filter") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                )
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = scheme.onSurface.copy(alpha = 0.09f))
            if (visible.isEmpty()) {
                Text("No files match.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            } else {
                // Bounded height, so a list inside the page list is fine: it scrolls by itself, then hands over to the page.
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (anyOpen) 520.dp else 340.dp)) {
                    items(visible) { row ->
                        val open = row.canExpand && openKey == row.diffKey
                        Column {
                            Box(Modifier.padding(horizontal = 8.dp)) {
                                PreviewRowItem(
                                    row = row,
                                    enabled = enabled,
                                    expanded = open,
                                    diff = diffs[row.diffKey],
                                    onToggle = onToggle,
                                    onExpand = {
                                        if (open) openKey = null else { openKey = row.diffKey; onLoadDiff(row, false) }
                                    },
                                    onRetry = { onLoadDiff(row, true) },
                                )
                            }
                            HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), color = scheme.onSurface.copy(alpha = 0.06f))
                        }
                    }
                }
            }
            Text(
                if (selectable.isEmpty()) "${visible.size} shown" else "$ticked of ${selectable.size} selected · ${visible.size} shown",
                Modifier.padding(start = 18.dp, top = 8.dp, end = 16.dp, bottom = 6.dp),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FilterPill(label: String, count: Int, dot: Color?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) scheme.primary.copy(alpha = 0.16f) else scheme.onSurface.copy(alpha = 0.07f))
            .border(1.dp, if (selected) scheme.primary.copy(alpha = 0.55f) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot != null) Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (selected) scheme.primary else scheme.onSurface)
        Text("$count", style = MaterialTheme.typography.labelLarge, color = if (selected) scheme.primary else scheme.onSurfaceVariant)
    }
}

/** Accent colours are picked for light pages; lift them on dark ones so small text stays readable. */
@Composable
private fun inkOf(color: Color): Color {
    val dark = LocalBase.current.luminance() < 0.5f
    return if (dark) lerp(color, Color.White, 0.35f) else lerp(color, Color.Black, 0.25f)
}

@Composable
private fun PreviewRowItem(
    row: PreviewRow,
    enabled: Boolean,
    expanded: Boolean,
    diff: DiffState?,
    onToggle: (String, Boolean) -> Unit,
    onExpand: () -> Unit,
    onRetry: () -> Unit,
) {
    val dim = if (row.selectable && !row.included) 0.45f else 1f
    val (label, accent) = when (row.status) {
        ChangeStatus.NEW -> "New" to NewColor
        ChangeStatus.MODIFIED -> "Changed" to ChangedColor
        ChangeStatus.UNCHANGED -> "Same" to null
        ChangeStatus.DELETE -> "Delete" to DeleteColor
        ChangeStatus.SKIPPED -> "Skipped" to SkipColor
        ChangeStatus.CONFLICT -> "Conflict" to DeleteColor
    }
    val scheme = MaterialTheme.colorScheme
    val statusInk = if (accent != null) inkOf(accent) else scheme.onSurfaceVariant
    val folder = row.path.substringBeforeLast('/', "")
    val file = row.path.substringAfterLast('/')
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(
                    when {
                        // The row opens the file; the checkbox on the left is what ticks it.
                        row.canExpand -> Modifier.clickable(onClick = onExpand)
                        row.selectable && enabled -> Modifier.clickable { onToggle(row.path, !row.included) }
                        else -> Modifier
                    },
                )
                .alpha(dim),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (row.selectable) {
                Checkbox(checked = row.included, onCheckedChange = { onToggle(row.path, it) }, enabled = enabled)
            } else {
                Spacer(Modifier.width(24.dp))
            }
            FileTypeIcon(file, isDir = false, size = 22.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    file,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont, fontSize = 13.sp),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (folder.isNotEmpty()) {
                    Text(
                        "$folder/",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.5.sp),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (row.note != null) {
                    Text(row.note, style = MaterialTheme.typography.labelSmall, color = if (row.status == ChangeStatus.CONFLICT) scheme.error else scheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (accent != null) Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = statusInk, fontWeight = FontWeight.SemiBold)
                }
                if (row.size > 0) Text(formatSize(row.size), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            if (row.canExpand) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    if (expanded) "Hide changes" else "Show changes",
                    Modifier.size(20.dp).rotate(turn),
                    tint = scheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.width(4.dp))
            }
        }
        if (expanded && row.canExpand) DiffPanel(diff, row.path, onRetry)
    }
}

// ---------------------------------------------------------------------------------------------------- opened file: lines in red and green

private const val FIRST_LINES = 120
private const val MORE_LINES = 200

@Composable
internal fun DiffPanel(diff: DiffState?, fileName: String, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (LocalBase.current.luminance() < 0.5f) Color.Black.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.045f),
        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.onSurface.copy(alpha = 0.08f)),
    ) {
        when (diff) {
            null, DiffState.Loading -> Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Opening…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            is DiffState.Failed -> Column(Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 2.dp)) {
                Text(diff.message, style = MaterialTheme.typography.bodySmall, color = scheme.error)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
            is DiffState.Unavailable -> Text(
                diff.message,
                Modifier.fillMaxWidth().padding(14.dp),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            is DiffState.Ready -> DiffLines(diff.diff, diff.status, fileName)
        }
    }
}

@Composable
private fun DiffLines(diff: LineDiffResult, status: ChangeStatus, fileName: String) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalBase.current.luminance() < 0.5f
    val addInk = if (dark) lerp(NewColor, Color.White, 0.35f) else lerp(NewColor, Color.Black, 0.25f)
    val delInk = if (dark) lerp(DeleteColor, Color.White, 0.35f) else lerp(DeleteColor, Color.Black, 0.15f)
    val code = com.gitplay.app.ui.code.rememberCodeColors()
    if (!diff.changed) {
        Text(
            "The text is the same. Only line endings or the file’s mode differ.",
            Modifier.fillMaxWidth().padding(14.dp),
            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
        )
        return
    }
    var shown by remember(diff) { mutableIntStateOf(FIRST_LINES) }
    val lines = diff.lines
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (status) {
                    ChangeStatus.NEW -> "New file"
                    ChangeStatus.DELETE -> "Deleted file"
                    else -> "Changes"
                },
                Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
            )
            if (diff.added > 0) {
                Text(
                    "+${diff.added}", style = MaterialTheme.typography.labelMedium, color = addInk, fontWeight = FontWeight.Bold, fontFamily = MonoFont,
                    modifier = Modifier.clip(CircleShape).background(NewColor.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            if (diff.removed > 0) {
                Text(
                    "−${diff.removed}", style = MaterialTheme.typography.labelMedium, color = delInk, fontWeight = FontWeight.Bold, fontFamily = MonoFont,
                    modifier = Modifier.clip(CircleShape).background(DeleteColor.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        HorizontalDivider(color = scheme.onSurface.copy(alpha = 0.08f))
        val visible = lines.take(shown)
        val coloured = remember(visible, fileName, code) {
            com.gitplay.app.ui.code.highlightEachLine(
                visible.filter { it.kind != DiffKind.GAP }.map { it.text },
                com.gitplay.app.ui.code.CodeLangs.of(fileName), code,
            )
        }
        val hScroll = rememberScrollState()
        Box(Modifier.background(code.bg).horizontalScroll(hScroll)) {
            Column(Modifier.width(IntrinsicSize.Max)) {
                var next = 0
                visible.forEach { line ->
                    val text = if (line.kind == DiffKind.GAP) null else coloured[next++]
                    DiffRow(line, text, code, hScroll)
                }
            }
        }
        if (lines.size > shown) {
            val more = minOf(MORE_LINES, lines.size - shown)
            TextButton(onClick = { shown += MORE_LINES }, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("Show $more more lines")
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DiffRow(line: DiffLine, text: androidx.compose.ui.text.AnnotatedString?, code: com.gitplay.app.ui.code.CodeColors, scroll: androidx.compose.foundation.ScrollState) {
    val style = remember(code) { com.gitplay.app.ui.code.codeTextStyle(12f, code.text) }
    if (line.kind == DiffKind.GAP) {
        Text(
            "\u22EF  ${line.folded} unchanged lines",
            style = style.copy(color = code.hunkInk, fontSize = 11.sp),
            modifier = Modifier.fillMaxWidth().background(code.hunkBg).padding(horizontal = 10.dp, vertical = 3.dp),
        )
        return
    }
    val (bg, gutterBg, ink, sign) = when (line.kind) {
        DiffKind.ADD -> listOf(code.addBg, code.addGutter, code.addInk, "+")
        DiffKind.DEL -> listOf(code.delBg, code.delGutter, code.delInk, "\u2212")
        else -> listOf(Color.Transparent, Color.Transparent, code.lineNumber, " ")
    }
    val solidGutter = (gutterBg as Color).compositeOver(code.gutter)
    val numberStyle = style.copy(color = code.lineNumber, fontSize = 10.5.sp, textAlign = TextAlign.End)
    Row(Modifier.fillMaxWidth().background(bg as Color)) {
        Row(Modifier.offset { IntOffset(scroll.value, 0) }.zIndex(1f).background(solidGutter)) {
            Text(if (line.oldNo > 0) "${line.oldNo}" else "", Modifier.width(38.dp).padding(end = 6.dp), style = numberStyle, softWrap = false)
            Text(if (line.newNo > 0) "${line.newNo}" else "", Modifier.width(38.dp).padding(end = 6.dp), style = numberStyle, softWrap = false)
            Text(sign as String, Modifier.width(18.dp), style = style.copy(color = ink as Color, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, softWrap = false)
        }
        Text(text ?: androidx.compose.ui.text.AnnotatedString(line.text.ifEmpty { " " }), style = style, softWrap = false, modifier = Modifier.padding(start = 6.dp, end = 14.dp))
    }
}

// ---------------------------------------------------------------------------------------------------- commit bar, progress and result

/** Pinned to the bottom: what is about to happen (or why it can't yet), progress while it runs, and the one big button. */
@Composable
private fun CommitBar(preview: Preview, stage: CommitStage?, label: String, onCommit: () -> Unit, onCancel: () -> Unit) {
    val working = stage != null
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = ScreenPadding, vertical = 10.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                stage != null -> StageIndicator(stage)
                preview.blocker != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (preview.busy) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(preview.blocker, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    val newInk = inkOf(NewColor)
                    val changedInk = inkOf(ChangedColor)
                    val deletedInk = inkOf(DeleteColor)
                    Text(
                        buildAnnotatedString {
                            var first = true
                            fun sep() { if (!first) append("  ·  "); first = false }
                            if (preview.added > 0) { sep(); withStyle(SpanStyle(color = newInk, fontWeight = FontWeight.SemiBold)) { append("${preview.added} new") } }
                            if (preview.modified > 0) { sep(); withStyle(SpanStyle(color = changedInk, fontWeight = FontWeight.SemiBold)) { append("${preview.modified} changed") } }
                            if (preview.deleted > 0) { sep(); withStyle(SpanStyle(color = deletedInk, fontWeight = FontWeight.SemiBold)) { append("${preview.deleted} deleted") } }
                            if (preview.uploadBytes > 0) { sep(); append("uploads ${formatSize(preview.uploadBytes)}") }
                            sep(); append("one commit")
                        },
                        style = MaterialTheme.typography.bodySmall, color = muted,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (working) {
                    OutlinedButton(onClick = onCancel, enabled = stage !is CommitStage.Committing) { Text("Cancel") }
                }
                Button(onClick = onCommit, enabled = preview.blocker == null && !working, modifier = Modifier.weight(1f)) { Text(label, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun StageIndicator(stage: CommitStage) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (stage) {
            CommitStage.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Checking the repository…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is CommitStage.Preparing -> {
                LinearProgressIndicator(progress = { if (stage.total == 0) 0f else stage.done.toFloat() / stage.total }, modifier = Modifier.fillMaxWidth())
                Text("Unpacking ${stage.done} of ${stage.total}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is CommitStage.Uploading -> {
                LinearProgressIndicator(progress = { if (stage.total == 0) 0f else stage.done.toFloat() / stage.total }, modifier = Modifier.fillMaxWidth())
                Text("Uploading ${stage.done} of ${stage.total}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CommitStage.Committing -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Creating the commit…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "Nothing appears in the repository until every file is uploaded.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The result mark: a ring that draws itself, then a tick (or an exclamation mark) that draws itself inside it.
 * Strokes instead of a filled badge with an icon on top, so it reads as one calm gesture rather than a sticker.
 */
@Composable
private fun ResultMark(color: Color, failed: Boolean) {
    val glow = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val mark = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        glow.animateTo(1f, tween(450))
        ring.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        mark.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }
    Canvas(Modifier.size(112.dp)) {
        val stroke = 4.dp.toPx()
        val w = size.width
        val h = size.height
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.20f * glow.value), color.copy(alpha = 0.03f * glow.value))),
            radius = w / 2,
        )
        val inset = stroke / 2 + 8.dp.toPx()
        drawCircle(color.copy(alpha = 0.16f), radius = (w - 2 * inset) / 2, style = Stroke(stroke))
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * ring.value,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - 2 * inset, h - 2 * inset),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        if (!failed) {
            val tick = Path().apply {
                moveTo(w * 0.31f, h * 0.52f)
                lineTo(w * 0.45f, h * 0.65f)
                lineTo(w * 0.70f, h * 0.37f)
            }
            val measure = PathMeasure().also { it.setPath(tick, false) }
            val part = Path()
            measure.getSegment(0f, measure.length * mark.value, part, true)
            drawPath(part, color, style = Stroke(stroke * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            val top = h * 0.30f
            val bottom = h * 0.58f
            drawLine(color, Offset(w / 2, top), Offset(w / 2, top + (bottom - top) * mark.value), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
            drawCircle(color.copy(alpha = mark.value), radius = stroke * 0.8f, center = Offset(w / 2, h * 0.70f))
        }
    }
}

@Composable
private fun DetailRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** One number with its colour dot and label: plain ink on glass, no filled boxes. */
@Composable
private fun ResultFigure(count: Int, label: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SuccessPanel(result: CommitResult, repo: String, onView: () -> Unit, onDone: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val figures = listOf(
        Triple(result.added, "New", NewColor),
        Triple(result.modified, "Changed", ChangedColor),
        Triple(result.deleted, "Deleted", DeleteColor),
    ).filter { it.first > 0 }
    Column(
        Modifier.fillMaxWidth().padding(top = 28.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ResultMark(NewColor, failed = false)
        Spacer(Modifier.height(18.dp))
        Text("Committed", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(repo, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (result.message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "“${result.message}”",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        Spacer(Modifier.height(24.dp))

        Column(
            Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp), 28.dp, rememberAmbient(), depth = 28.dp).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // One thin bar shows how the commit splits; the numbers below say it in words.
            if (figures.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    figures.forEach { (n, _, color) -> Box(Modifier.weight(n.toFloat()).fillMaxSize().background(color)) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    figures.forEachIndexed { index, (n, label, color) ->
                        if (index > 0) Box(Modifier.width(1.dp).height(32.dp).background(scheme.onSurface.copy(alpha = 0.12f)))
                        ResultFigure(n, label, color, Modifier.weight(1f))
                    }
                }
            }
            HorizontalDivider(color = scheme.onSurface.copy(alpha = 0.09f))
            DetailRow("Branch") {
                Tag(result.branch + if (result.newBranch) " · new" else "", accent = ChangedColor)
            }
            if (result.bytes > 0) {
                DetailRow("Uploaded") { Text(formatSize(result.bytes), style = MaterialTheme.typography.bodyMedium) }
            }
            DetailRow("Commit") {
                Row(
                    Modifier.clip(CircleShape).clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Commit", result.commitSha))
                        com.gitplay.app.ui.components.confirmCopied(context, "Commit id copied")
                    }.padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Mono(result.commitSha.take(7), color = scheme.onSurface)
                    Icon(painterResource(Ic.Copy), "Copy commit id", Modifier.size(15.dp), tint = scheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onView, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("View commit") }
        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("Upload more") }
    }
}

@Composable
private fun FailurePanel(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 28.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ResultMark(DeleteColor, failed = true)
        Spacer(Modifier.height(18.dp))
        Text("Commit failed", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("Nothing was committed", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(scheme.errorContainer.copy(alpha = 0.75f))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("What went wrong", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onErrorContainer.copy(alpha = 0.8f))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = scheme.onErrorContainer)
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Try again") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Back to my files") }
    }
}
