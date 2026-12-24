@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.editor

import androidx.compose.material.icons.filled.Close
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.matchesQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.code.CODE_CHAR_WIDTH_EM
import com.gitplay.app.ui.code.CodeColors
import com.gitplay.app.ui.code.CodeLang
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.codeTextStyle
import com.gitplay.app.ui.code.highlightCode
import com.gitplay.app.ui.code.rememberCodeColors
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.downloads.Download
import com.gitplay.app.ui.downloads.Downloads

/** Above this many characters the editor stops colouring, so typing stays smooth. */
private const val COLOUR_LIMIT = 80_000

/** Full-screen editor for one file saved by GitPlay. */
@Composable
fun EditorScreen(vm: EditorViewModel, prefs: UserPrefs, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val numbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val settings by prefs.editorSettings.collectAsStateWithLifecycle()
    val tools = rememberEditorTools()
    var menu by remember { mutableStateOf(false) }
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    // Markdown opens rendered (Settings > Render Markdown files); the menu switches back to editing.
    var preview by rememberSaveable(vm.currentUri) { mutableStateOf<Boolean?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }

    /** Something that would replace the text on screen (leaving, another file, a new file) waits here while unsaved changes are dealt with. */
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun guarded(action: () -> Unit) {
        when {
            !vm.dirty -> action()
            // With autosave on there is nothing to ask: write, then carry on. A conflict or failure still shows.
            settings.autoSave && vm.pendingDraft == null -> vm.save(quiet = true, after = action)
            else -> waiting = action
        }
    }

    val entry = vm.download
    val name = entry?.name.orEmpty()
    val ready = vm.phase == EditorPhase.READY
    // A different file means a different search.
    LaunchedEffect(vm.currentUri) { tools.closeFind() }
    val isMarkdown = name.substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "mdx")
    // A new, empty file opens ready to type in.
    LaunchedEffect(vm.currentUri, vm.phase) {
        if (vm.phase == EditorPhase.READY && preview == null) preview = renderMd && isMarkdown && vm.value.text.isNotBlank()
    }
    val activity = context as? android.app.Activity
    androidx.compose.runtime.DisposableEffect(vm) {
        onDispose { if (activity?.isChangingConfigurations != true) vm.closed() }
    }
    BackHandler(enabled = vm.dirty) { guarded(onBack) }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = tools.findOpen) { tools.closeFind() } // the most recent handler wins, so Back closes find first

    LaunchedEffect(vm.value.text, settings.autoSave, vm.pendingDraft, vm.conflict, vm.saving) {
        if (!settings.autoSave || !vm.dirty || vm.pendingDraft != null || vm.conflict || vm.saving) return@LaunchedEffect
        kotlinx.coroutines.delay(1500)
        vm.save(quiet = true)
    }
    // Leaving the app saves at once.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        if (settings.autoSave && vm.dirty && vm.pendingDraft == null && !vm.conflict) vm.save(quiet = true)
    }

    LaunchedEffect(vm.notice) {
        val n = vm.notice ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            n.text,
            actionLabel = if (n.offerCopy) "Save a copy" else null,
            duration = if (n.offerCopy) SnackbarDuration.Indefinite else SnackbarDuration.Short,
        )
        vm.noticeShown(n)
        if (result == SnackbarResult.ActionPerformed) vm.saveCopy()
    }

    waiting?.let { action ->
        AlertDialog(
            onDismissRequest = { waiting = null },
            title = { Text("Save your changes?") },
            text = { Text("“$name” has changes that aren’t saved.") },
            confirmButton = {
                Row {
                    TextButton(onClick = { waiting = null; vm.discard(); action() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { waiting = null; vm.save { action() } }) { Text("Save") }
                }
            },
            dismissButton = { TextButton(onClick = { waiting = null }) { Text("Cancel") } },
        )
    }

    if (vm.pendingDraft != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Restore your unsaved text?") },
            text = { Text("GitPlay kept a draft of “$name” that was never saved, perhaps because the app closed while you were typing.") },
            confirmButton = { TextButton(onClick = vm::restoreDraft) { Text("Restore") } },
            dismissButton = { TextButton(onClick = vm::dropDraft) { Text("Discard draft") } },
        )
    }

    if (vm.conflict) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("This file changed") },
            text = { Text("Another app changed “$name” after you opened it. Saving now would replace that change.") },
            confirmButton = {
                Row {
                    TextButton(onClick = vm::reload) { Text("Reload") }
                    TextButton(onClick = vm::copyInsteadOfOverwrite) { Text("Save a copy") }
                    TextButton(onClick = vm::overwrite) { Text("Overwrite", color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }

    EditorToolDialogs(tools, vm.value, vm::onChange, settings, prefs::setEditorSettings, fontSize, prefs::setCodeFontSize)

    if (renaming && entry != null) {
        val others = remember(renaming) { Downloads.list(context).map { it.name } }
        NameDialog(
            title = "Rename file",
            initial = entry.name,
            confirm = "Rename",
            existing = others,
            ignore = entry.name,
            onConfirm = { renaming = false; if (it != entry.name) vm.rename(it) },
            onDismiss = { renaming = false },
        )
    }

    if (creating) {
        val others = remember(creating) { Downloads.list(context).map { it.name } }
        NameDialog(
            title = "New file",
            initial = "untitled.txt",
            confirm = "Create",
            existing = others,
            ignore = null,
            onConfirm = { creating = false; vm.createFile(it) },
            onDismiss = { creating = false },
        )
    }

    if (showInfo && entry != null) {
        val text = vm.value.text
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("File info") },
            text = {
                Column {
                    InfoLine("Name", entry.name)
                    InfoLine("Size", formatSize(vm.fileBytes))
                    InfoLine("Lines", lineCountOf(text).toString())
                    InfoLine("Line endings", vm.ending.label)
                    InfoLine("Encoding", if (vm.bom) "UTF-8 with byte order mark" else "UTF-8")
                    InfoLine("Folder", "Downloads/GitPlay")
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = false, // a swipe from the edge would fight with the back gesture and with selecting text
        drawerContent = {
            ModalDrawerSheet {
                EditorPanel(
                    onClose = { scope.launch { drawer.close() } },
                    currentUri = vm.currentUri,
                    visible = drawer.isOpen,
                    onNew = { scope.launch { drawer.close() }; guarded { creating = true } },
                    onPick = { picked ->
                        scope.launch { drawer.close() }
                        if (picked.uri != vm.currentUri) guarded { vm.open(picked.uri) }
                    },
                )
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().imePadding()) },
            topBar = {
                BackTopBar(
                    title = if (vm.dirty) "$name  •" else name.ifEmpty { "Editor" },
                    onBack = { guarded(onBack) },
                    actions = {
                        IconButton(onClick = { scope.launch { drawer.open() } }, modifier = Modifier.size(42.dp)) {
                            Icon(Icons.Default.Menu, "Files", Modifier.size(22.dp))
                        }
                        IconButton(onClick = vm::undo, enabled = ready && vm.canUndo, modifier = Modifier.size(42.dp)) {
                            Icon(painterResource(Ic.Undo), "Undo", Modifier.size(22.dp))
                        }
                        IconButton(onClick = vm::redo, enabled = ready && vm.canRedo, modifier = Modifier.size(42.dp)) {
                            Icon(painterResource(Ic.Redo), "Redo", Modifier.size(22.dp))
                        }
                        IconButton(onClick = { vm.save() }, enabled = ready && vm.dirty && !vm.saving, modifier = Modifier.size(42.dp)) {
                            Icon(painterResource(Ic.Save), "Save", Modifier.size(22.dp))
                        }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (ready) {
                                    DropdownMenuItem(
                                        text = { Text("New file") },
                                        leadingIcon = { Icon(painterResource(Ic.FilePlus), null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; guarded { creating = true } },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save") },
                                        leadingIcon = { Icon(painterResource(Ic.Save), null, Modifier.size(20.dp)) },
                                        enabled = vm.dirty && !vm.saving,
                                        onClick = { menu = false; vm.save() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save a copy") },
                                        leadingIcon = { Icon(painterResource(Ic.Copy), null, Modifier.size(20.dp)) },
                                        enabled = !vm.saving,
                                        onClick = { menu = false; vm.saveCopy() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Default.Edit, null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; renaming = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Find and replace") },
                                        leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(20.dp)) },
                                        enabled = vm.tier == SizeTier.NORMAL && preview != true,
                                        onClick = {
                                            menu = false
                                            val sel = vm.value.selection
                                            tools.openFind(vm.value.text.substring(minOf(sel.start, sel.end), maxOf(sel.start, sel.end)))
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Go to line") },
                                        leadingIcon = { Icon(painterResource(Ic.Code), null, Modifier.size(20.dp)) },
                                        enabled = preview != true,
                                        onClick = { menu = false; tools.goToOpen = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Editor settings") },
                                        leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; tools.settingsOpen = true },
                                    )
                                    if (isMarkdown) {
                                        DropdownMenuItem(
                                            text = { Text(if (preview == true) "Back to editing" else "Preview Markdown") },
                                            leadingIcon = { Icon(Icons.Default.Edit, null, Modifier.size(20.dp)) },
                                            onClick = { menu = false; preview = preview != true },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Wrap long lines") },
                                        leadingIcon = { Icon(painterResource(Ic.Wrap), null, Modifier.size(20.dp)) },
                                        trailingIcon = { if (wrap) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                                        onClick = { menu = false; prefs.setWrapLines(!wrap) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Line numbers") },
                                        leadingIcon = { Icon(painterResource(Ic.Code), null, Modifier.size(20.dp)) },
                                        trailingIcon = { if (numbers) Icon(Icons.Default.Check, null, Modifier.size(18.dp)) },
                                        onClick = { menu = false; prefs.setLineNumbers(!numbers) },
                                    )
                                }
                                if (entry != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open with other apps") },
                                        leadingIcon = { Icon(painterResource(Ic.OpenNew), null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; Downloads.openElsewhere(context, entry) },
                                    )
                                }
                                if (ready && entry != null) {
                                    DropdownMenuItem(
                                        text = { Text("Share") },
                                        leadingIcon = { Icon(painterResource(Ic.Share), null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; share(context, vm, entry) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("File info") },
                                        leadingIcon = { Icon(painterResource(Ic.File), null, Modifier.size(20.dp)) },
                                        onClick = { menu = false; showInfo = true },
                                    )
                                }
                                DropdownMenuItem(text = { Text("Close") }, onClick = { menu = false; guarded(onBack) })
                            }
                        }
                    },
                )
            },
        ) { padding ->
            when (vm.phase) {
                EditorPhase.LOADING -> LoadingState(Modifier.padding(padding), label = "Opening ${name.ifEmpty { "file" }}…", detail = "Bigger files can take a few seconds")
                EditorPhase.FAILED -> MessageState(
                    icon = painterResource(Ic.File),
                    title = if (vm.tooBig) "Too big to edit here" else "Can’t edit this file here",
                    message = vm.failure.orEmpty(),
                    modifier = Modifier.padding(padding),
                    actionLabel = "Open with other apps",
                    onAction = { entry?.let { Downloads.openElsewhere(context, it) } },
                )
                EditorPhase.READY -> if (preview == true) {
                    com.gitplay.app.ui.components.MarkdownText(
                        vm.value.text,
                        Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    )
                } else EditorBody(
                    vm = vm,
                    fileName = name,
                    fontSize = fontSize,
                    wrap = wrap,
                    showNumbers = numbers,
                    tools = tools,
                    settings = settings,
                    modifier = Modifier.padding(padding).fillMaxSize().navigationBarsPadding().imePadding(),
                )
            }
        }
    }
}

/** Asks for a file name, checking it as you type. The extension is not selected, so typing replaces just the name. */
@Composable
internal fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    existing: List<String>,
    ignore: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.substringBeforeLast('.', initial).length))) }
    val focus = remember { FocusRequester() }
    val problem = remember(field.text, existing) { nameProblem(field.text, existing, ignore) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(200) // the dialog window needs focus before the keyboard will open
                focus.requestFocus()
                keyboard?.show()
            }
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                isError = problem != null && field.text.isNotBlank(),
                supportingText = { Text(if (field.text.isBlank()) "Include the extension, like notes.md" else problem ?: "Saved in Downloads/GitPlay") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(field.text.trim()) }, enabled = problem == null) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The side panel: New file, a search box, and your text files in Downloads/GitPlay, most recently edited first. */
@Composable
private fun EditorPanel(onClose: () -> Unit, currentUri: String, visible: Boolean, onNew: () -> Unit, onPick: (Download) -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var files by remember { mutableStateOf<List<Download>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        files = withContext(Dispatchers.IO) {
            Downloads.list(context)
                .filter { isKnownText(it.name) || it.uri == currentUri }
                .filter { Downloads.exists(context, it) }
                .map { it to (Downloads.stamp(context, it).second.takeIf { t -> t > 0 } ?: it.at) }
                .sortedByDescending { it.second }
                .map { it.first }
        }
        loaded = true
    }

    val shown = remember(files, query) { files.filter { matchesQuery(it.name, query) } }
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        if (visible) androidx.activity.compose.BackHandler(onBack = onClose)
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Back to the editor") }
            Text("Files", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
        }
        FilledTonalButton(onClick = onNew, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Icon(painterResource(Ic.FilePlus), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("New file")
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Search files") },
            leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(20.dp)) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
        )
        if (loaded && shown.isEmpty()) {
            Text(
                if (files.isEmpty()) "No text files yet. Create one, or download one from a repository." else "Nothing matches “$query”.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(shown, key = { it.uri }) { d ->
                val current = d.uri == currentUri
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (current) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onPick(d) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FileTypeIcon(d.name, isDir = false, size = 28.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            d.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (current) scheme.primary else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(formatSize(d.bytes), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(112.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Shares the file. With unsaved changes a small text is shared as it is on screen; a big one has to be saved first. */
private fun share(context: Context, vm: EditorViewModel, entry: Download) {
    val send = if (vm.dirty) {
        val text = vm.value.text
        if (text.length > 100_000) return
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    } else {
        Intent(Intent.ACTION_SEND).setType(entry.mime).putExtra(Intent.EXTRA_STREAM, Uri.parse(entry.uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, entry.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun EditorBody(
    vm: EditorViewModel,
    fileName: String,
    fontSize: Float,
    wrap: Boolean,
    showNumbers: Boolean,
    tools: EditorTools,
    settings: EditorSettings,
    modifier: Modifier = Modifier,
) {
    val colors = rememberCodeColors()
    val lang = remember(fileName) { CodeLangs.of(fileName) }
    val colour = vm.tier == SizeTier.NORMAL
    val extension = remember(fileName) { extensionOf(fileName) }
    val found = rememberFound(tools, vm.value.text)
    Column(modifier) {
        if (tools.findOpen) FindPanel(tools, found, vm.value, vm::onChange, colors)
        EditorSurface(
            vm.value, vm::onChange, colors, lang, colour, fontSize, wrap, showNumbers, Modifier.weight(1f),
            settings = settings,
            extension = extension,
            found = found,
            foundCurrent = if (found.isEmpty()) -1 else tools.current.coerceIn(0, found.lastIndex),
            reveal = tools.reveal,
            onFocusChange = { tools.editorFocused = it },
        )
        SymbolRow(tools, vm.value, vm::onChange, settings, extension, colors)
        StatusStrip(
            value = vm.value,
            detailed = colour,
            colors = colors,
            lang = lang,
            details = buildList {
                add(if (vm.bom) "UTF-8 BOM" else "UTF-8")
                add(vm.ending.label)
                if (vm.saving) add("Saving…")
            },
        )
    }
}

/** The text area: colours, line numbers, wrapping and keeping the cursor in view. Used by the file editor and the repository editor. */
@Composable
internal fun EditorSurface(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    colors: CodeColors,
    lang: CodeLang,
    colour: Boolean,
    fontSize: Float,
    wrap: Boolean,
    showNumbers: Boolean,
    modifier: Modifier = Modifier,
    settings: EditorSettings = EditorSettings(),
    extension: String = "",
    found: List<IntRange> = emptyList(),
    foundCurrent: Int = -1,
    reveal: Int = 0,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val style = remember(fontSize, colors) { codeTextStyle(fontSize, colors.text) }
    val gutterStyle = remember(fontSize, colors) { codeTextStyle(fontSize, colors.lineNumber).copy(textAlign = TextAlign.End) }
    val transformation = remember(lang, colors, colour, found, foundCurrent) {
        EditorHighlight(lang, colors, if (colour) COLOUR_LIMIT else 0, found, foundCurrent)
    }
    // Typing help (auto-indent, paired brackets, Tab) looks at each change the keyboard makes and may improve it.
    val handleChange: (TextFieldValue) -> Unit = { incoming ->
        val fixed = if (incoming.text == value.text) null else Assist.adjust(
            Typed(value.text, value.selection.start, value.selection.end),
            Typed(incoming.text, incoming.selection.start, incoming.selection.end),
            settings,
            extension,
        )
        onValueChange(if (fixed != null) TextFieldValue(fixed.text, TextRange(fixed.start, fixed.end)) else incoming)
    }
    var handledReveal by remember { mutableIntStateOf(reveal) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    val vPad = 12.dp

    // A number for each line that starts after a real line break; wrapped continuations get none, so numbers stay true.
    val gutter = remember(layout) { gutterOf(layout) }
    val charWidth = with(density) { (fontSize * CODE_CHAR_WIDTH_EM).sp.toDp() }
    val gutterWidth = if (showNumbers) charWidth * gutter.second.toString().length.coerceAtLeast(2) + 24.dp else 0.dp

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(colors.bg)
            .drawBehind {
                if (showNumbers) {
                    val w = gutterWidth.toPx()
                    drawRect(colors.gutter, size = Size(w, size.height))
                    drawLine(colors.border, Offset(w - 0.5f, 0f), Offset(w - 0.5f, size.height), 1.dp.toPx())
                }
            },
    ) {
        val viewport = maxHeight
        val viewportPx = with(density) { maxHeight.toPx() }
        val vPadPx = with(density) { vPad.toPx() }

        // Keep the line you are typing on in view, also when the keyboard opens and the screen gets shorter.
        val textWidthPx = with(density) { (maxWidth - gutterWidth).toPx() }
        LaunchedEffect(layout, value.selection.end, value.text, viewportPx, reveal) {
            // Wait for the frame in which the new text is measured: before it, the scroll range is still the old one
            // and a new last line can't be reached, which left the view one line behind.
            androidx.compose.runtime.withFrameNanos { }
            val l = layout ?: return@LaunchedEffect
            val asked = reveal != handledReveal
            if (!focused && !asked) return@LaunchedEffect
            handledReveal = reveal
            val at = value.selection.end.coerceIn(0, l.layoutInput.text.length)
            val rect = l.getCursorRect(at)
            val top = rect.top + vPadPx
            val bottom = rect.bottom + vPadPx
            val shown = vScroll.value
            if (top < shown) vScroll.scrollTo(top.toInt().coerceAtLeast(0))
            else if (bottom > shown + viewportPx) vScroll.scrollTo(kotlin.math.ceil(bottom - viewportPx).toInt())
            if (!wrap) {
                // Long lines: follow sideways too, keeping a little room around the cursor.
                val pad = with(density) { 12.dp.toPx() }
                val room = with(density) { 32.dp.toPx() }
                val x = rect.left + pad
                if (x - room < hScroll.value) hScroll.scrollTo((x - room).toInt().coerceAtLeast(0))
                else if (x + room > hScroll.value + textWidthPx) hScroll.scrollTo((x + room - textWidthPx).toInt())
            }
        }

        Row(Modifier.fillMaxSize().verticalScroll(vScroll)) {
            if (showNumbers) {
                Text(
                    gutter.first,
                    style = gutterStyle,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.width(gutterWidth).padding(end = 10.dp, top = vPad, bottom = vPad),
                )
            }
            val box = if (wrap) Modifier.weight(1f) else Modifier.weight(1f).horizontalScroll(hScroll)
            val lineBand = settings.highlightLine && focused && value.selection.collapsed
            Box(
                box.drawBehind {
                    val l = layout
                    if (lineBand && l != null && l.layoutInput.text.length >= value.selection.end) {
                        val line = l.getLineForOffset(value.selection.end.coerceIn(0, l.layoutInput.text.length))
                        val top = l.getLineTop(line) + vPad.toPx()
                        drawRect(colors.activeLine, Offset(0f, top), Size(size.width, l.getLineBottom(line) - l.getLineTop(line)))
                    }
                },
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = handleChange,
                    textStyle = style,
                    cursorBrush = SolidColor(colors.cursor),
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    onTextLayout = { layout = it },
                    modifier = (if (wrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 200.dp))
                        .heightIn(min = viewport)
                        .onFocusChanged { focused = it.isFocused; onFocusChange(it.isFocused) },
                    decorationBox = { inner ->
                        Box(Modifier.padding(horizontal = 12.dp, vertical = vPad)) { inner() }
                    },
                )
            }
        }
    }
}

/** Line numbers as one text block, and how many real lines there are. */
private fun gutterOf(layout: TextLayoutResult?): Pair<String, Int> {
    if (layout == null) return "1" to 1
    val text = layout.layoutInput.text.text
    val out = StringBuilder()
    var number = 0
    for (i in 0 until layout.lineCount) {
        if (i > 0) out.append('\n')
        val start = layout.getLineStart(i)
        if (start == 0 || text.getOrNull(start - 1) == '\n') {
            number++
            out.append(number)
        }
    }
    return out.toString() to maxOf(number, 1)
}

/** Colours the text as you type. Same length as the input and nothing added, so every cursor offset maps to itself. */
private class EditorHighlight(
    private val lang: CodeLang,
    private val colors: CodeColors,
    private val limit: Int,
    private val found: List<IntRange>,
    private val current: Int,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val coloured = highlightCode(text.text, lang, colors, limit)
        if (found.isEmpty()) return TransformedText(coloured, OffsetMapping.Identity)
        // Search matches are painted over the colours as a background. Nothing is added or removed, so offsets still map to themselves.
        val withMatches = AnnotatedString.Builder(coloured)
        val length = text.text.length
        for ((i, r) in found.withIndex()) {
            if (r.last >= length) break
            val color = if (i == current) colors.match else colors.match.copy(alpha = colors.match.alpha * 0.5f)
            withMatches.addStyle(SpanStyle(background = color), r.first, r.last + 1)
        }
        return TransformedText(withMatches.toAnnotatedString(), OffsetMapping.Identity)
    }
}

/** The thin strip under the text: line and column, the language, and any [details] such as encoding and line endings. */
@Composable
internal fun StatusStrip(value: TextFieldValue, detailed: Boolean, colors: CodeColors, lang: CodeLang, details: List<String> = emptyList()) {
    val position = remember(value.text, value.selection.end, detailed) {
        if (detailed) lineAndColumn(value.text, value.selection.end) else null
    }
    val parts = buildList {
        add(position?.let { "Ln ${it.first}, Col ${it.second}" } ?: "Large file")
        if (!lang.isPlain) add(lang.label)
        addAll(details)
    }
    StatusBar(parts, colors)
}

/** The thin strip under code: a few facts separated by dots. Used by the editors and the read-only file viewer. */
@Composable
internal fun StatusBar(parts: List<String>, colors: CodeColors, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(colors.chrome).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            parts.joinToString("   ·   "),
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
