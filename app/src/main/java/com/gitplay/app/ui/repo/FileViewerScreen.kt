@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import com.gitplay.app.data.toUserMessage
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.gitplay.app.data.findLines
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.FileViewModel
import com.gitplay.app.ui.code.CODE_CHAR_WIDTH_EM
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.codeTextStyle
import com.gitplay.app.ui.code.highlightCode
import com.gitplay.app.ui.code.normalizeCode
import com.gitplay.app.ui.code.rememberCodeColors
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.files.AnyFileViewer
import com.gitplay.app.ui.theme.MonoFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MARKDOWN_EXTENSIONS = setOf("md", "markdown", "mdx")

@Composable
fun FileViewerScreen(vm: FileViewModel, prefs: UserPrefs, actions: Actions, startLine: Int = 0, startQuery: String = "") {
    val state by vm.state.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val lineNumbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    val history by vm.history.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareScope = androidx.compose.runtime.rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val downloadFile = com.gitplay.app.ui.downloads.rememberFileDownloader()

    var menu by remember { mutableStateOf(false) }
    var finding by rememberSaveable { mutableStateOf(startQuery.isNotEmpty()) }
    var query by rememberSaveable { mutableStateOf(startQuery) }
    /** The line that was jumped to or tapped (1-based, 0 = none). It stays marked. */
    var markedLine by rememberSaveable { mutableIntStateOf(startLine) }
    /** -1 until the person moves: then the match on the line they arrived at is the current one. */
    var matchIndex by rememberSaveable { mutableIntStateOf(-1) }
    /** What was last scrolled to, so coming back to this screen keeps the reader's place. */
    var scrolledTo by rememberSaveable { mutableStateOf("") }
    var goToLine by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(renderMd && startLine == 0) }
    var copyingToStudio by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var fileChange by remember { mutableStateOf<FileChange?>(null) }
    var restoreSha by remember { mutableStateOf<String?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var blaming by remember { mutableStateOf(false) }
    val working by vm.working.collectAsStateWithLifecycle()
    FileChangeDialogs(vm, fileChange, onClose = { fileChange = null }, onMoved = actions.back)
    var deleteMessage by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val deleting by vm.deleting.collectAsStateWithLifecycle()
    // Editing and deleting only appear on repositories you can change.
    val canWrite by vm.canWrite.collectAsStateWithLifecycle()

    val fileName = vm.path.substringAfterLast('/')
    val folder = vm.path.substringBeforeLast('/', "")
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val isMarkdown = ext in MARKDOWN_EXTENSIONS
    val data = (state as? UiState.Success)?.data
    val text = data?.text
    val showingCode = text != null && !(isMarkdown && preview)

    val matchLines = remember(text, query, finding) {
        if (text == null || !finding) emptyList() else findLines(text, query).map { it.number - 1 }
    }
    val current = if (matchIndex in matchLines.indices) matchIndex
    else matchLines.indexOfFirst { it >= startLine - 1 }.coerceAtLeast(0)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (folder.isNotEmpty()) {
                                Text(
                                    folder,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFont,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = { IconButton(onClick = actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                    actions = {
                        if (text != null && canWrite) {
                            IconButton(onClick = { actions.editor(vm.repoOwner, vm.repoName, vm.path, vm.refName, "") }) {
                                Icon(Icons.Default.Edit, "Edit file")
                            }
                        }
                        if (showingCode) {
                            IconButton(onClick = { finding = !finding; if (!finding) { query = ""; scrolledTo = "" } }) {
                                Icon(Icons.Default.Search, "Find in file")
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (isMarkdown && text != null) {
                                DropdownMenuItem(
                                    text = { Text(if (preview) "View source" else "View rendered") },
                                    onClick = { menu = false; preview = !preview },
                                )
                            }
                            if (showingCode) {
                                DropdownMenuItem(
                                    text = { Text("Wrap long lines") },
                                    leadingIcon = { if (wrap) Icon(Icons.Default.Check, null) },
                                    onClick = { prefs.setWrapLines(!wrap); menu = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Line numbers") },
                                    leadingIcon = { if (lineNumbers) Icon(Icons.Default.Check, null) },
                                    onClick = { prefs.setLineNumbers(!lineNumbers); menu = false },
                                )
                                DropdownMenuItem(text = { Text("Go to line…") }, onClick = { menu = false; goToLine = true })
                            }
                            if (text != null) {
                                DropdownMenuItem(
                                    text = { Text("Open in Studio") },
                                    onClick = {
                                        menu = false
                                        scope.launch {
                                            copyingToStudio = true
                                            val uri = com.gitplay.app.ui.editor.importForEditing(context, fileName, text)
                                            copyingToStudio = false
                                            if (uri != null) actions.textEditor(uri)
                                            else android.widget.Toast.makeText(context, "Couldn’t copy the file", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                                if (canWrite) {
                                    DropdownMenuItem(
                                        text = { Text("Edit file") },
                                        onClick = { menu = false; actions.editor(vm.repoOwner, vm.repoName, vm.path, vm.refName, "") },
                                    )
                                }
                            }
                            if (canWrite) {
                                DropdownMenuItem(text = { Text("Replace file") }, onClick = { menu = false; fileChange = FileChange.REPLACE })
                                DropdownMenuItem(text = { Text("Rename or move") }, onClick = { menu = false; fileChange = FileChange.RENAME })
                                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; fileChange = FileChange.DUPLICATE })
                                DropdownMenuItem(
                                    text = { Text("Delete file") },
                                    onClick = { menu = false; deleteMessage = ""; deleteError = null; confirmDelete = true },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("File history") },
                                onClick = { menu = false; showHistory = true; vm.history.ensureLoaded() },
                            )
                            if (text != null) {
                                DropdownMenuItem(text = { Text("Blame") }, onClick = { menu = false; blaming = true })
                            }
                            if (text != null) {
                                DropdownMenuItem(
                                    text = { Text("Copy contents") },
                                    onClick = { menu = false; copyText(context, fileName, text) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Download file") },
                                onClick = { menu = false; downloadFile(vm.repoOwner, vm.repoName, vm.path, vm.refName) },
                            )
                            DropdownMenuItem(
                                text = { Text("Share file") },
                                onClick = {
                                    menu = false
                                    shareScope.launch {
                                        vm.bytes().fold(
                                            onSuccess = { com.gitplay.app.ui.components.shareBytes(context, vm.path, it) },
                                            onFailure = { android.widget.Toast.makeText(context, it.toUserMessage(), android.widget.Toast.LENGTH_SHORT).show() },
                                        )
                                    }
                                },
                            )
                            DropdownMenuItem(text = { Text("Copy path") }, onClick = { menu = false; copyText(context, "File path", vm.path) })
                            DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; vm.load(); vm.history.refresh() })
                            DropdownMenuItem(text = { Text("Share link") }, onClick = { menu = false; shareText(context, vm.webUrl) })
                            DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { menu = false; uriHandler.openUri(vm.webUrl) })
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Find bar
            if (finding && showingCode) {
                FindBar(
                    query = query,
                    onQuery = { query = it; matchIndex = 0 },
                    matchCount = matchLines.size,
                    matchIndex = current,
                    onPrev = { if (matchLines.isNotEmpty()) matchIndex = (current - 1 + matchLines.size) % matchLines.size },
                    onNext = { if (matchLines.isNotEmpty()) matchIndex = (current + 1) % matchLines.size },
                    onClose = { finding = false; query = ""; scrolledTo = "" },
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val s = state) {
                    UiState.Loading -> LoadingState(label = "Opening $fileName…", detail = "Fetching it from GitHub")
                    is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(top = 64.dp))
                    is UiState.Success -> {
                        val file = s.data
                        when {
                            file.image != null -> ImageViewer(file.image, fileName, file.sizeBytes) {
                                AnyFileViewer(fileName, file.image)
                            }
                            file.tooLarge -> MessageState(
                                icon = painterResource(Ic.File),
                                title = "Too large to open here",
                                message = "This file is ${formatSize(file.sizeBytes)}. Use Download file in the menu to get it.",
                                modifier = Modifier.padding(top = 64.dp),
                                actionLabel = "Download",
                                onAction = { downloadFile(vm.repoOwner, vm.repoName, vm.path, vm.refName) },
                            )
                            file.text == null -> AnyFileViewer(fileName, file.raw ?: ByteArray(0))
                            isMarkdown && preview -> Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
                            ) {
                                MarkdownText(file.text, rawBase = vm.rawBase)
                            }
                            else -> CodeView(
                                raw = file.text,
                                fileName = fileName,
                                wrap = wrap,
                                truncated = file.truncated,
                                lineNumbers = lineNumbers,
                                fontSize = fontSize,
                                query = if (finding) query else "",
                                matchLines = matchLines,
                                currentLine = matchLines.getOrNull(current),
                                listState = listState,
                                scrolledTo = scrolledTo,
                                onScrolled = { scrolledTo = it },
                                markedLine = markedLine,
                                onLineTap = { line ->
                                    markedLine = line
                                    copyText(context, "Line link", "${vm.webUrl}${if (isMarkdown) "?plain=1" else ""}#L$line")
                                },
                            )
                        }
                    }
                }
            }
            if (text != null && showingCode) {
                val colors = rememberCodeColors()
                val lang = remember(fileName) { CodeLangs.of(fileName) }
                val size = data?.sizeBytes ?: 0L
                val lines = remember(text) { text.count { it == '\n' } + 1 }
                com.gitplay.app.ui.editor.StatusBar(
                    buildList {
                        add(if (markedLine > 0) "Ln $markedLine" else "$lines lines")
                        if (!lang.isPlain) add(lang.label)
                        if (markedLine > 0) add("$lines lines")
                        if (size > 0) add(android.text.format.Formatter.formatShortFileSize(context, size))
                        add("Read only")
                    },
                    colors,
                    Modifier.navigationBarsPadding(),
                )
            }
        }
    }

    if (goToLine && text != null) {
        GoToLineDialog(
            lineCount = text.count { it == '\n' } + 1,
            onDismiss = { goToLine = false },
            onGo = { line ->
                goToLine = false
                markedLine = line
                scope.launch { listState.scrollToItem((line - 1).coerceAtLeast(0)) }
            },
        )
    }

    if (copyingToStudio) com.gitplay.app.ui.components.BusyDialog("Copying to Studio…")
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Delete $fileName?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This commits the deletion to ${vm.refName ?: "the default branch"}.")
                    OutlinedTextField(
                        deleteMessage, { deleteMessage = it }, label = { Text("Commit message") },
                        placeholder = { Text("Delete ${vm.path}") }, modifier = Modifier.fillMaxWidth(),
                    )
                    deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = { vm.delete(deleteMessage, onDone = { confirmDelete = false; actions.back() }, onError = { deleteError = it }) },
                ) { Text(if (deleting) "Deleting…" else "Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text("Cancel") } },
        )
    }

    restoreSha?.let { sha ->
        AlertDialog(
            onDismissRequest = { if (!working) restoreSha = null },
            title = { Text("Restore ${sha.take(7)}?") },
            text = {
                Column {
                    Text("$fileName goes back to how it was in that commit, as a new commit. History is kept, and the current version goes to Trash.")
                    restoreError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !working, onClick = {
                    vm.restore(
                        sha,
                        onDone = {
                            restoreSha = null
                            android.widget.Toast.makeText(context, "Version restored", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        onError = { restoreError = it },
                    )
                }) { Text(if (working) "Restoring…" else "Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreSha = null }, enabled = !working) { Text("Cancel") } },
        )
    }

    if (blaming) {
        val content = (state as? UiState.Success)?.data?.text
        if (content != null) {
            BlamePage(vm, content, onDismiss = { blaming = false }) { sha -> blaming = false; actions.commit(vm.repoOwner, vm.repoName, sha) }
        }
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Text("History of $fileName", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp))
            CommitList(
                state = history,
                onMore = vm.history::loadMore,
                onRetry = vm.history::refresh,
                onOpen = { sha -> showHistory = false; actions.commit(vm.repoOwner, vm.repoName, sha) },
                modifier = Modifier.heightIn(max = 520.dp),
                onRestore = if (canWrite) ({ sha -> showHistory = false; restoreError = null; restoreSha = sha }) else null,
            )
        }
    }
}

@Composable
private fun FindBar(
    query: String,
    onQuery: (String) -> Unit,
    matchCount: Int,
    matchIndex: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text("Find in file") },
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext() }),
        )
        Text(
            if (query.isBlank()) "" else if (matchCount == 0) "0" else "${matchIndex + 1}/$matchCount",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(onClick = onPrev) { Icon(Icons.Default.KeyboardArrowUp, "Previous match") }
        IconButton(onClick = onNext) { Icon(Icons.Default.KeyboardArrowDown, "Next match") }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close search") }
    }
}

@Composable
private fun GoToLineDialog(lineCount: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var value by remember { mutableStateOf("") }
    val line = value.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to line") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.filter(Char::isDigit).take(7) },
                singleLine = true,
                label = { Text("1 – $lineCount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { line?.let { onGo(it.coerceIn(1, lineCount)) } }),
            )
        },
        confirmButton = {
            TextButton(enabled = line != null, onClick = { onGo((line ?: 1).coerceIn(1, lineCount)) }) { Text("Go") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ImageViewer(bytes: ByteArray, name: String, size: Long, unreadable: @Composable () -> Unit) {
    var failed by remember(bytes) { mutableStateOf(false) }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, bytes) {
        value = withContext(Dispatchers.Default) {
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
        // Some formats depend on the Android version; show the content another way instead of waiting forever.
        failed = value == null
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    if (failed) {
        unreadable()
        return
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image == null) {
            LoadingState()
        } else {
            Image(
                bitmap = image,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            Text(
                "${image.width} × ${image.height} · ${formatSize(size)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            )
        }
    }
}

@Composable
private fun CodeView(
    raw: String,
    fileName: String,
    wrap: Boolean,
    truncated: Boolean,
    lineNumbers: Boolean,
    fontSize: Float,
    query: String,
    matchLines: List<Int>,
    currentLine: Int?,
    listState: LazyListState,
    scrolledTo: String,
    onScrolled: (String) -> Unit,
    markedLine: Int,
    onLineTap: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val code = rememberCodeColors()
    val lang = remember(fileName) { CodeLangs.of(fileName) }

    // Normalise once so highlight offsets match the lines we draw.
    val text = remember(raw) { normalizeCode(raw) }
    val lineRanges = remember(text) { computeLineRanges(text) }
    val sizeLabel = remember(raw) { formatSize(raw.toByteArray().size.toLong()) }

    // Files up to ~40k characters are coloured before the first frame; larger ones are coloured off the main thread.
    val quick = remember(text, lang, code) { if (text.length <= 40_000) highlightCode(text, lang, code) else null }
    val slow by produceState<AnnotatedString?>(null, text, lang, code) {
        value = if (text.length <= 40_000) null else withContext(Dispatchers.Default) { highlightCode(text, lang, code) }
    }
    val highlighted = quick ?: slow

    val matchSet = remember(matchLines) { matchLines.toHashSet() }

    val density = LocalDensity.current
    val codeStyle = remember(fontSize, code) { codeTextStyle(fontSize, code.text) }
    val numberStyle = remember(fontSize, code) { codeTextStyle(fontSize, code.lineNumber).copy(textAlign = TextAlign.End) }
    val charWidth = with(density) { (fontSize * CODE_CHAR_WIDTH_EM).sp.toDp() }
    val digits = lineRanges.size.toString().length.coerceAtLeast(2)
    val gutter = if (lineNumbers) charWidth * digits + 28.dp else 6.dp
    val longest = remember(lineRanges) { lineRanges.maxOfOrNull { it.last - it.first } ?: 0 }
    val contentWidth = gutter + charWidth * longest.coerceAtMost(600) + 40.dp
    val matchBg = code.match
    val currentBg = code.activeLine
    val accent = colors.primary

    // Bring the current match into view, down and (for long lines) sideways. Only when it changes.
    val hScroll = rememberScrollState()
    LaunchedEffect(currentLine, query, wrap) {
        val line = currentLine ?: return@LaunchedEffect
        val target = "$line|$wrap|$query"
        if (target == scrolledTo) return@LaunchedEffect
        listState.scrollToItem((line - 2).coerceAtLeast(0))
        val range = lineRanges.getOrNull(line)
        if (!wrap && range != null) {
            val column = text.substring(range.first, range.last).indexOf(query, ignoreCase = true)
            if (column >= 0) hScroll.scrollTo(with(density) { (charWidth * (column - 12).coerceAtLeast(0)).roundToPx() })
        }
        onScrolled(target)
    }

    Column(Modifier.fillMaxSize().background(code.bg)) {
        // A status strip, like an editor's: language, size, and a note when the file was cut short.
        Row(
            Modifier.fillMaxWidth().background(code.chrome).padding(horizontal = 16.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildList {
                    if (!lang.isPlain) add(lang.label)
                    add("${lineRanges.size} lines")
                    add(sizeLabel)
                }.joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = code.muted,
            )
            if (truncated) {
                Text(
                    "First 100k characters",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (code.dark) Color(0xFFE0AF68) else Color(0xFF9A6700),
                )
            }
        }
        HorizontalDivider(color = code.border)

        val listModifier = if (wrap) Modifier.fillMaxSize() else Modifier.width(contentWidth).fillMaxHeight()
        val scrollModifier = if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(hScroll)

        // The gutter strip and its rule belong to the viewport, not to the scrolling content. The line numbers
        // themselves are pinned over it (below) so they stay put while long lines scroll sideways.
        val stripModifier = if (lineNumbers) {
            Modifier.fillMaxSize().drawWithContent {
                val w = gutter.toPx()
                drawRect(code.gutter, Offset.Zero, Size(w, size.height))
                drawContent()
                drawLine(code.border, Offset(w - 0.5f, 0f), Offset(w - 0.5f, size.height), 1.dp.toPx())
            }
        } else Modifier.fillMaxSize()

        Box(stripModifier) {
            Box(scrollModifier) {
                SelectionContainer {
                    LazyColumn(listModifier, state = listState) {
                        itemsIndexed(lineRanges) { index, range ->
                            val base = highlighted?.subSequence(range.first, range.last)
                                ?: AnnotatedString(text.substring(range.first, range.last))
                            val line = if (query.isNotBlank() && index in matchSet) {
                                buildAnnotatedString {
                                    append(base)
                                    var from = 0
                                    val plain = base.text
                                    while (true) {
                                        val at = plain.indexOf(query, from, ignoreCase = true)
                                        if (at < 0) break
                                        addStyle(SpanStyle(background = matchBg), at, at + query.length)
                                        from = at + query.length
                                    }
                                }
                            } else base
                            val number = index + 1
                            val marked = number == markedLine
                            val active = marked || index == currentLine
                            Row(
                                (if (wrap) Modifier.fillMaxWidth() else Modifier.width(contentWidth))
                                    .background(if (active) currentBg else Color.Transparent)
                            ) {
                                if (lineNumbers) {
                                    DisableSelection {
                                        Text(
                                            number.toString(),
                                            style = if (active) numberStyle.copy(color = code.lineNumberActive) else numberStyle,
                                            modifier = Modifier
                                                .then(if (wrap) Modifier else Modifier.offset { IntOffset(hScroll.value, 0) }.zIndex(1f))
                                                .width(gutter)
                                                .background(
                                                    when {
                                                        wrap -> Color.Transparent
                                                        active -> currentBg.compositeOver(code.gutter)
                                                        else -> code.gutter
                                                    }
                                                )
                                                .drawBehind {
                                                    if (marked) drawRect(accent, Offset.Zero, Size(2.dp.toPx(), size.height))
                                                }
                                                .clickable { onLineTap(number) }
                                                .padding(end = 14.dp),
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.width(gutter))
                                }
                                Text(
                                    line,
                                    style = codeStyle,
                                    softWrap = wrap,
                                    overflow = TextOverflow.Clip,
                                    modifier = if (wrap) Modifier.weight(1f).padding(start = 12.dp, end = 16.dp) else Modifier.padding(start = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Start (inclusive) and end (exclusive) offsets of every line, without the newline character. */
private fun computeLineRanges(text: String): List<IntRange> {
    val ranges = ArrayList<IntRange>()
    var start = 0
    while (true) {
        val newline = text.indexOf('\n', start)
        if (newline < 0) {
            ranges += start..text.length
            break
        }
        ranges += start..newline
        start = newline + 1
    }
    return ranges
}
