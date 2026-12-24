@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.downloads

import androidx.compose.foundation.layout.width
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.TransferRow
import com.gitplay.app.ui.components.transferLine
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.upload.AssetStage
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Files page. Everything GitPlay keeps in Downloads/GitPlay, in two spaces: Downloads (repository ZIPs, release files,
 * single files) and Studio (what you wrote or edited in Studio). Anything moving to or from the phone, downloads and
 * uploads, shows at the top with its progress and speed.
 */
/** Files waiting for a yes before they are deleted from the phone. */
private class DeleteAsk(val files: List<Download>, val title: String? = null)

@Composable
fun DownloadsScreen(onBack: () -> Unit, onEdit: (uri: String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val selection = rememberSelection()
    val running by Downloads.active.collectAsStateWithLifecycle()
    val uploader = remember { (context.applicationContext as GitPlayApp).container.releaseUploader }
    val uploads by uploader.jobs.collectAsStateWithLifecycle()
    var studio by remember { mutableStateOf(Downloads.studioUris(context)) }
    var spaceName by rememberSaveable { mutableStateOf(FilesLaunch.space.name) }
    val space = FileSpace.valueOf(spaceName)

    var items by remember { mutableStateOf(Downloads.list(context)) }
    var missing by remember { mutableStateOf(emptySet<String>()) }
    var sort by remember { mutableStateOf(Downloads.sort(context)) }
    var askFirst by remember { mutableStateOf(Downloads.confirmDelete(context)) }
    var inEditor by remember { mutableStateOf(Downloads.openTextInEditor(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(DownloadKind.ALL) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<String?>(null) }
    var deleteAsk by remember { mutableStateOf<DeleteAsk?>(null) }

    fun reload() {
        val fresh = Downloads.list(context)
        if (fresh != items) items = fresh
        val marks = Downloads.studioUris(context)
        if (marks != studio) studio = marks
    }

    LaunchedEffect(running.size) { reload() } // a download just finished: show it at once
    LaunchedEffect(Unit) { while (true) { delay(1500); reload() } }
    // Files you removed in a file manager stay in the list, marked as missing, until you clear them.
    LaunchedEffect(items) {
        Downloads.markSeen(context) // being here is what clears the new-downloads number in the menu
        missing = withContext(Dispatchers.IO) { items.filterNot { Downloads.exists(context, it) }.map { it.uri }.toSet() }
        selection.retain(items.map { it.uri })
    }

    val present = remember(items, missing) { items.filterNot { it.uri in missing } }
    val storage = remember(present, space, studio) { storageOf(present.inSpace(space, studio)) }
    val inSpace = remember(items, space, studio) { items.inSpace(space, studio) }
    val kinds = remember(inSpace) { DownloadKind.entries.filter { it == DownloadKind.ALL || inSpace.any { d -> kindOf(d.name) == it } } }
    val visible = remember(inSpace, kind, query, sort) { inSpace.filtered(kind, query).ordered(sort) }
    val picked = visible.filter { selection.has(it.uri) }
    LaunchedEffect(kinds) { if (kind !in kinds) kind = DownloadKind.ALL }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun say(message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = actionLabel)
            if (result == SnackbarResult.ActionPerformed) action?.invoke()
        }
    }

    fun open(d: Download) {
        if (d.uri in missing) {
            say("That file is gone from your phone", "Remove") { Downloads.forget(context, listOf(d)); reload() }
            return
        }
        // Text opens in GitPlay's own editor; everything else (and everything, if the setting is off) goes to other apps.
        scope.launch {
            if (Downloads.opensInEditor(context, d)) onEdit(d.uri) else Downloads.openElsewhere(context, d)
        }
    }

    fun openElsewhere(d: Download) {
        if (d.uri in missing) {
            say("That file is gone from your phone", "Remove") { Downloads.forget(context, listOf(d)); reload() }
            return
        }
        Downloads.openElsewhere(context, d)
    }

    fun share(list: List<Download>) {
        val files = list.filter { it.uri !in missing }
        if (files.isEmpty()) return
        val send: Intent
        if (files.size == 1) {
            send = Intent(Intent.ACTION_SEND).setType(files[0].mime).putExtra(Intent.EXTRA_STREAM, Uri.parse(files[0].uri))
        } else {
            send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { Uri.parse(it.uri) }))
        }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val title = if (files.size == 1) files[0].name else "Share ${files.size} files"
        runCatching { context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Takes entries off the list (the files stay on the phone) and offers to bring them back. */
    fun forgetWithUndo(list: List<Download>) {
        if (list.isEmpty()) return
        val gone = list.toList()
        Downloads.forget(context, gone)
        reload()
        selection.clear()
        say(if (gone.size == 1) "Removed from the list" else "Removed ${gone.size} from the list", "Undo") {
            Downloads.restore(context, gone)
            reload()
        }
    }

    fun deleteNow(list: List<Download>) {
        scope.launch {
            val removed = withContext(Dispatchers.IO) { Downloads.delete(context, list) }
            selection.clear()
            reload()
            say(
                when (removed) {
                    0 -> "Removed from the list"
                    1 -> "Deleted 1 file"
                    else -> "Deleted $removed files"
                },
            )
        }
    }

    fun askDelete(list: List<Download>, title: String? = null) {
        if (list.isEmpty()) return
        if (list.size == 1 && !askFirst) deleteNow(list) else deleteAsk = DeleteAsk(list, title)
    }

    deleteAsk?.let { ask ->
        val single = ask.files.singleOrNull()
        AlertDialog(
            onDismissRequest = { deleteAsk = null },
            title = { Text(ask.title ?: if (single != null) "Delete this file?" else "Delete ${ask.files.size} files?") },
            text = {
                Text(
                    if (single != null) "“${titleOf(single.name)}” will be removed from your phone."
                    else "${formatSize(ask.files.sumOf { it.bytes })} will be freed. The files are removed from your phone and can’t be brought back.",
                )
            },
            confirmButton = {
                TextButton(onClick = { deleteAsk = null; deleteNow(ask.files) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteAsk = null }) { Text("Cancel") } },
        )
    }

    if (settings) {
        DownloadsSettings(
            sort = sort,
            onSort = { sort = it; Downloads.setSort(context, it) },
            askFirst = askFirst,
            onAskFirst = { askFirst = it; Downloads.setConfirmDelete(context, it) },
            openInEditor = inEditor,
            onOpenInEditor = { inEditor = it; Downloads.setOpenTextInEditor(context, it) },
            items = items,
            missingCount = missing.size,
            onDeleteOlder = { old, days -> settings = false; askDelete(old, "Delete files older than $days days?") },
            onRemoveMissing = {
                settings = false
                forgetWithUndo(items.filter { it.uri in missing })
            },
            onClearList = { settings = false; forgetWithUndo(items) },
            onDeleteAll = { settings = false; deleteAsk = DeleteAsk(items, "Delete all ${items.size} files?") },
            onOpenFolder = {
                settings = false
                runCatching { context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onDismiss = { settings = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allSelected = selection.count == visible.size
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (allSelected) selection.clear() else selection.selectAll(visible.map { it.uri }) },
                    allSelected = allSelected,
                ) {
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { forgetWithUndo(picked) }) { Icon(painterResource(Ic.ClearAll), "Remove from list") }
                    IconButton(onClick = { askDelete(picked) }) { Icon(Icons.Default.Delete, "Delete files") }
                }
            } else {
                BackTopBar(
                    title = "Files",
                    onBack = onBack,
                    actions = {
                        if (items.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                DownloadSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; sort = s; Downloads.setSort(context, s) },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (items.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Select") },
                                    leadingIcon = { Icon(painterResource(Ic.SelectAll), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; visible.firstOrNull()?.let { selection.start(it.uri) } },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = { Icon(painterResource(Ic.Filter), null, Modifier.size(20.dp)) },
                                onClick = { menu = false; settings = true },
                            )
                            if (running.size > 1) {
                                DropdownMenuItem(
                                    text = { Text("Cancel all downloads") },
                                    onClick = { menu = false; Downloads.cancelAll() },
                                )
                            }
                            if (items.isNotEmpty()) {
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Clear list") }, onClick = { menu = false; forgetWithUndo(items) })
                            }
                        }
                    },
                )
            }
        },
    ) { pad ->
        if (items.isEmpty() && running.isEmpty() && uploads.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                MessageState(
                    painterResource(Ic.Download),
                    "No files yet",
                    "Downloads from repositories and releases, and everything you write in Studio, are kept here.",
                )
            }
        } else {
            Column(Modifier.padding(pad).fillMaxSize()) {
                SpaceTabs(
                    space = space,
                    counts = FileSpace.entries.associateWith { items.inSpace(it, studio).size },
                    onPick = { spaceName = it.name; kind = DownloadKind.ALL },
                )
                if (inSpace.size > 6 || query.isNotEmpty()) SearchField(query, { query = it }, "Filter files")
                if (kinds.size > 2) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        kinds.forEach { k ->
                            val count = if (k == DownloadKind.ALL) items.size else items.count { kindOf(it.name) == k }
                            FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text("${k.label} $count") })
                        }
                    }
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 6.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (space != FileSpace.STUDIO) {
                        items(running, key = { "running-${it.id}" }) { r -> RunningRow(r) }
                        items(uploads, key = { "upload-${it.id}" }) { j ->
                            UploadRow(j, onCancel = { uploader.remove(j.id) }, onRetry = { uploader.retry(j.id) })
                        }
                    }
                    if (present.isNotEmpty() && visible.isNotEmpty()) item(key = "storage") { StorageCard(storage) }
                    if (visible.isEmpty() && (items.isNotEmpty() || space != FileSpace.ALL)) {
                        item(key = "nothing") {
                            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                                if (inSpace.isEmpty()) {
                                    MessageState(
                                        painterResource(Ic.Folder),
                                        if (space == FileSpace.STUDIO) "Nothing from Studio yet" else "No downloads yet",
                                        if (space == FileSpace.STUDIO) "Files you create in Studio are kept here, and open straight back in the editor."
                                        else "Open a repository and choose Download ZIP from its menu, or tap a file under a release.",
                                    )
                                } else MessageState(
                                    painterResource(Ic.Filter), "Nothing matches", "No file fits this filter.",
                                    actionLabel = "Show all",
                                    onAction = { kind = DownloadKind.ALL; query = "" },
                                )
                            }
                        }
                    }
                    items(visible, key = { it.uri }) { d ->
                        DownloadRow(
                            d = d,
                            gone = d.uri in missing,
                            selecting = selection.active,
                            selected = selection.has(d.uri),
                            menuOpen = rowMenu == d.uri,
                            onMenu = { rowMenu = if (it) d.uri else null },
                            onClick = { if (selection.active) selection.toggle(d.uri) else open(d) },
                            onLongClick = { if (selection.active) selection.toggle(d.uri) else selection.start(d.uri) },
                            onOpen = { open(d) },
                            onOpenElsewhere = { openElsewhere(d) },
                            onShare = { share(listOf(d)) },
                            onRemove = { forgetWithUndo(listOf(d)) },
                            onDelete = { askDelete(listOf(d)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RunningRow(r: ActiveDownload) {
    TransferRow(
        fileName = r.name,
        title = titleOf(r.name),
        status = transferLine(r.read, r.total, r.bps),
        fraction = r.fraction,
        active = true,
    ) { TextButton(onClick = { Downloads.cancel(r.id) }) { Text("Cancel") } }
}

/** An upload to a release, with the same progress, speed and time left a download shows. */
@Composable
private fun UploadRow(j: com.gitplay.app.data.upload.AssetJob, onCancel: () -> Unit, onRetry: () -> Unit) {
    val active = j.stage == AssetStage.UPLOADING || j.stage == AssetStage.QUEUED
    TransferRow(
        fileName = j.name,
        title = j.name,
        status = "${j.owner}/${j.repo} · " + when (j.stage) {
            AssetStage.QUEUED -> "Waiting to upload"
            AssetStage.UPLOADING ->
                if (j.sent >= j.size && j.size > 0) "Finishing…" else transferLine(j.sent, j.size.coerceAtLeast(0), j.bytesPerSecond)
            AssetStage.DONE -> "Uploaded"
            AssetStage.FAILED -> j.error ?: "Upload failed"
        },
        fraction = if (j.stage == AssetStage.UPLOADING && j.size > 0) j.sent.toFloat() / j.size else if (j.stage == AssetStage.QUEUED) 0f else null,
        active = active,
        error = j.stage == AssetStage.FAILED,
    ) {
        if (j.stage == AssetStage.FAILED) TextButton(onClick = onRetry) { Text("Retry") }
        if (j.stage == AssetStage.DONE) TextButton(onClick = onCancel) { Text("Dismiss") } else TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

/** Three plain words with a line under the chosen one. No chips, no boxes. */
@Composable
private fun SpaceTabs(space: FileSpace, counts: Map<FileSpace, Int>, onPick: (FileSpace) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            FileSpace.entries.forEach { s ->
                val picked = s == space
                Column(
                    // Without a width of its own the underline fills the row, which squeezed the other tabs into tall empty columns.
                    Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).clip(MaterialTheme.shapes.extraSmall).clickable { onPick(s) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${s.label} ${counts[s] ?: 0}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (picked) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                    )
                    Box(Modifier.height(2.dp).fillMaxWidth().background(if (picked) scheme.primary else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** Total size and where it goes: apps, archives and everything else, as one bar. */
@Composable
private fun StorageCard(s: StorageSummary) {
    val scheme = MaterialTheme.colorScheme
    val parts = listOf(
        Triple("Apps", s.apps, scheme.primary),
        Triple("Archives", s.archives, scheme.tertiary),
        Triple("Other", s.other, scheme.outline),
    ).filter { it.second > 0 }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatSize(s.bytes), style = MaterialTheme.typography.headlineSmall, color = scheme.primary)
                Text(
                    "  ·  ${plural(s.files, "file")}",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Mono("Downloads/GitPlay")
            }
            if (parts.size > 1) {
                Row(
                    Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    parts.forEach { (_, bytes, color) -> Box(Modifier.weight(bytes.toFloat()).fillMaxHeight().background(color)) }
                }
            }
            if (parts.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    parts.forEach { (name, bytes, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).background(color, CircleShape))
                            Text("$name ${formatSize(bytes)}", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    d: Download,
    gone: Boolean,
    selecting: Boolean,
    selected: Boolean,
    menuOpen: Boolean,
    onMenu: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpen: () -> Unit,
    onOpenElsewhere: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val shape = MaterialTheme.shapes.large
    Surface(
        shape = shape,
        color = if (selected) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clip(shape).combinedClickable(
            onClick = onClick,
            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
        ),
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = if (selecting) 14.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selecting) SelectMark(selected)
            Box(Modifier.alpha(if (gone) 0.5f else 1f)) { FileTypeIcon(d.name, isDir = false, size = 32.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(titleOf(d.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (gone) "File missing · tap to remove"
                    else "${formatSize(d.bytes)} · ${DateUtils.getRelativeTimeSpanString(d.at)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (gone) scheme.error else scheme.onSurfaceVariant,
                )
            }
            if (!selecting) {
                Box {
                    IconButton(onClick = { onMenu(true) }) {
                        Icon(Icons.Default.MoreVert, "More", Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                        if (!gone) {
                            DropdownMenuItem(
                                text = { Text("Open") },
                                leadingIcon = { Icon(painterResource(Ic.OpenNew), null, Modifier.size(20.dp)) },
                                onClick = { onMenu(false); onOpen() },
                            )
                            DropdownMenuItem(
                                text = { Text("Open with other apps") },
                                leadingIcon = { Icon(painterResource(Ic.OpenNew), null, Modifier.size(20.dp)) },
                                onClick = { onMenu(false); onOpenElsewhere() },
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(painterResource(Ic.Share), null, Modifier.size(20.dp)) },
                                onClick = { onMenu(false); onShare() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Select") },
                            leadingIcon = { Icon(painterResource(Ic.SelectAll), null, Modifier.size(20.dp)) },
                            onClick = { onMenu(false); onLongClick() },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove from list") },
                            leadingIcon = { Icon(painterResource(Ic.ClearAll), null, Modifier.size(20.dp)) },
                            onClick = { onMenu(false); onRemove() },
                        )
                        if (!gone) {
                            DropdownMenuItem(
                                text = { Text("Delete file", color = scheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, Modifier.size(20.dp), tint = scheme.error) },
                                onClick = { onMenu(false); onDelete() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsSettings(
    sort: DownloadSort,
    onSort: (DownloadSort) -> Unit,
    askFirst: Boolean,
    onAskFirst: (Boolean) -> Unit,
    openInEditor: Boolean,
    onOpenInEditor: (Boolean) -> Unit,
    items: List<Download>,
    missingCount: Int,
    onDeleteOlder: (List<Download>, Int) -> Unit,
    onRemoveMissing: () -> Unit,
    onClearList: () -> Unit,
    onDeleteAll: () -> Unit,
    onOpenFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var days by remember { mutableIntStateOf(30) }
    val old = remember(items, days) { olderThan(items, days, System.currentTimeMillis()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                "Download settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
            )
            SettingsGroup(title = "Order") {
                row {
                    ChoiceBlock {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DownloadSort.entries.forEach { s ->
                                FilterChip(selected = s == sort, onClick = { onSort(s) }, label = { Text(s.label) })
                            }
                        }
                    }
                }
            }
            SettingsGroup(title = "Opening") {
                row {
                    SwitchSetting(
                        "Open text files in GitPlay editor",
                        if (openInEditor) "On · tap a text file to edit it here" else "Off · every file opens in another app",
                        openInEditor,
                        onChange = onOpenInEditor,
                    )
                }
            }
            SettingsGroup(title = "Deleting") {
                row {
                    SwitchSetting(
                        "Ask before deleting a file",
                        if (askFirst) "On · deleting one file asks first" else "Off · deleting one file is immediate",
                        askFirst,
                        onChange = onAskFirst,
                    )
                }
            }
            SettingsGroup(title = "Clean up") {
                row {
                    ChoiceBlock {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(7, 30, 90).forEach { n ->
                                FilterChip(selected = n == days, onClick = { days = n }, label = { Text("$n days") })
                            }
                        }
                    }
                }
                row {
                    SettingRow(
                        title = "Delete files older than $days days",
                        subtitle = if (old.isEmpty()) "Nothing that old" else "${plural(old.size, "file")} · ${formatSize(old.sumOf { it.bytes })}",
                        enabled = old.isNotEmpty(),
                        titleColor = scheme.error,
                        onClick = { onDeleteOlder(old, days) },
                    )
                }
                if (missingCount > 0) {
                    row {
                        SettingRow(
                            title = "Remove missing files from the list",
                            subtitle = plural(missingCount, "entry", "entries"),
                            onClick = onRemoveMissing,
                        )
                    }
                }
                row { SettingRow(title = "Open Downloads folder", onClick = onOpenFolder) }
            }
            SettingsGroup {
                row { SettingRow(title = "Clear list, keep the files", enabled = items.isNotEmpty(), onClick = onClearList) }
                row { SettingRow(title = "Delete all files", titleColor = scheme.error, enabled = items.isNotEmpty(), onClick = onDeleteAll) }
            }
        }
    }
}
