package com.gitplay.app.ui.editor

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.GlassPage
import com.gitplay.app.ui.components.LocalBase
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.shareUris
import com.gitplay.app.ui.downloads.Download
import com.gitplay.app.ui.downloads.Downloads
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SEARCH_LIMIT = 500_000L

/** Names inside a zip must differ, even when two files are called the same. */
private fun uniqueNames(names: List<String>): List<String> {
    val used = HashSet<String>()
    return names.map { name ->
        var candidate = name
        var n = 2
        while (!used.add(candidate.lowercase())) {
            val dot = name.lastIndexOf('.')
            candidate = if (dot > 0) "${name.take(dot)} (${n})${name.substring(dot)}" else "$name ($n)"
            n++
        }
        candidate
    }
}

/** A project as its own page: search (names and contents), sort, filter, import, share, export. */
@Composable
internal fun ProjectPage(
    project: StudioProject,
    files: List<StudioFile>,
    drafts: Set<String>,
    otherNames: List<String>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onNewFile: () -> Unit,
    onAdd: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRepository: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A dialog has no page behind it of its own: paint the solid base first, then the same glass as other pages.
        Box(Modifier.fillMaxSize().background(LocalBase.current)) {
            GlassPage {
                ProjectContent(project, files, drafts, otherNames, onClose, onOpen, onNewFile, onAdd, onRemove, onRename, onDelete, onRepository)
            }
        }
    }
}

@Composable
private fun ProjectContent(
    project: StudioProject,
    files: List<StudioFile>,
    drafts: Set<String>,
    otherNames: List<String>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onNewFile: () -> Unit,
    onAdd: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRepository: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var version by remember { mutableStateOf(0) }
    // Studio's own list holds text files only; a project can also hold images and other imports.
    val everything = remember(project, files, version) { Downloads.list(context) }
    val members = remember(project, everything) {
        project.files.mapNotNull { uri -> files.firstOrNull { it.uri == uri } ?: everything.firstOrNull { it.uri == uri }?.let { StudioFile(it, it.at) } }
    }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(StudioSort.RECENT) }
    var type by remember { mutableStateOf<String?>(null) }
    var texts by remember { mutableStateOf(emptyMap<String, String>()) }
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    // Contents are read once, and only when a search needs them.
    val searching = query.trim().length >= 2
    LaunchedEffect(members, searching) {
        if (!searching) return@LaunchedEffect
        val read = HashMap<String, String>()
        for (sf in members.filter { isKnownText(it.name) && it.file.bytes <= SEARCH_LIMIT }.take(200)) {
            val r = Downloads.readText(context, sf.file)
            if (r is Downloads.ReadOutcome.Ok) read[sf.uri] = r.file.text
        }
        texts = read
    }

    fun matchLine(uri: String): String? {
        if (!searching) return null
        val needle = query.trim()
        val text = texts[uri] ?: return null
        val at = text.indexOf(needle, ignoreCase = true)
        if (at < 0) return null
        val number = text.take(at).count { it == '\n' } + 1
        val line = text.substring(text.lastIndexOf('\n', at) + 1).substringBefore('\n').trim()
        return "Line $number: ${line.take(120)}"
    }

    val types = members.groupingBy { extensionOf(it.name).ifEmpty { "other" } }.eachCount().entries.sortedByDescending { it.value }
    val shown = members
        .filter { type == null || extensionOf(it.name).ifEmpty { "other" } == type }
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || matchLine(it.uri) != null }
        .ordered(sort)

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val added = uris.mapNotNull { uri -> Downloads.importFile(context, Downloads.displayName(context, uri) ?: "file", uri)?.uri }
            version++
            if (added.isNotEmpty()) onAdd(added)
            if (added.size < uris.size) Toast.makeText(context, "Some files couldn’t be imported", Toast.LENGTH_LONG).show()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { importUris(it) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { target ->
        if (target != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ZipOutputStream(checkNotNull(context.contentResolver.openOutputStream(target))).use { zip ->
                        uniqueNames(members.map { it.name }).forEachIndexed { i, name ->
                            zip.putNextEntry(ZipEntry(name))
                            checkNotNull(context.contentResolver.openInputStream(Uri.parse(members[i].uri))).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }.isSuccess
            }
            Toast.makeText(context, if (ok) "Project exported" else "Couldn’t export the project", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(list: List<StudioFile>, title: String) =
        shareUris(context, list.map { Uri.parse(it.uri) }, list.map { it.name }, title)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close project") }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(project.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${members.size} ${if (members.size == 1) "file" else "files"} · ${formatSize(members.sumOf { it.file.bytes.coerceAtLeast(0L) })}",
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More for this project") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    StudioSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text((if (s == sort) "✓ " else "") + "Sort: " + s.label) }, onClick = { menu = false; sort = s })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Rename project") }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(text = { Text("Delete project", color = scheme.error) }, onClick = { menu = false; deleting = true })
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(onClick = onNewFile, label = { Text("New file") })
            AssistChip(onClick = { picker.launch(arrayOf("*/*")) }, label = { Text("Import from phone") })
            AssistChip(onClick = { adding = true }, label = { Text("Add from app") })
            AssistChip(onClick = { share(members, project.name) }, label = { Text("Share all") }, enabled = members.isNotEmpty())
            AssistChip(onClick = { export.launch("${project.name}.zip") }, label = { Text("Export zip") }, enabled = members.isNotEmpty())
            AssistChip(onClick = onRepository, label = { Text("Make repository") }, enabled = members.isNotEmpty())
        }
        SearchField(query, { query = it }, "Search names and contents")
        if (types.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                types.forEach { (ext, count) ->
                    FilterChip(selected = type == ext, onClick = { type = if (type == ext) null else ext }, label = { Text("$ext $count") })
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp)) {
            if (shown.isEmpty()) item {
                Text(
                    if (members.isEmpty()) "No files yet. Create one or import from your phone." else "Nothing matches.",
                    Modifier.padding(vertical = 24.dp), color = scheme.onSurfaceVariant,
                )
            }
            items(shown, key = { it.uri }) { sf ->
                val open: () -> Unit = {
                    if (isKnownText(sf.name)) onOpen(sf.uri) else Downloads.openElsewhere(context, sf.file)
                }
                var more by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FileTypeIcon(sf.name, isDir = false, size = 30.dp)
                    Column(Modifier.weight(1f)) {
                        Text(sf.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatSize(sf.file.bytes.coerceAtLeast(0L)) + if (sf.uri in drafts) " · unsaved changes" else "",
                            style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                        )
                        matchLine(sf.uri)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 2, color = scheme.primary)
                        }
                    }
                    Box {
                        IconButton(onClick = { more = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.MoreVert, "More for ${sf.name}") }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            DropdownMenuItem(text = { Text("Open") }, onClick = { more = false; open() })
                            DropdownMenuItem(text = { Text("Share") }, onClick = { more = false; share(listOf(sf), sf.name) })
                            DropdownMenuItem(text = { Text("Open with other apps") }, onClick = { more = false; Downloads.openElsewhere(context, sf.file) })
                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { more = false; importDuplicate(scope, context, sf.file) { uri -> version++; onAdd(listOf(uri)) } })
                            DropdownMenuItem(text = { Text("Remove from project") }, onClick = { more = false; onRemove(sf.uri) })
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    if (adding) {
        PickFilesDialog(files.filter { it.uri !in project.files }.ordered(StudioSort.RECENT), onDismiss = { adding = false }, onAdd = { adding = false; onAdd(it) })
    }
    if (renaming) {
        ProjectNameDialog(project.name, otherNames, onDismiss = { renaming = false }, onConfirm = { renaming = false; onRename(it) })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete “${project.name}”?") },
            text = { Text("Only the group is removed. Its files stay on your phone.") },
            confirmButton = { TextButton(onClick = { deleting = false; onDelete() }) { Text("Delete", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

private fun importDuplicate(scope: kotlinx.coroutines.CoroutineScope, context: android.content.Context, file: Download, onMade: (String) -> Unit) {
    scope.launch {
        val name = copyName(file.name, Downloads.list(context).map { it.name })
        val made = Downloads.importFile(context, name, Uri.parse(file.uri))
        if (made != null) onMade(made.uri) else Toast.makeText(context, "Couldn’t duplicate the file", Toast.LENGTH_SHORT).show()
    }
}
