@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.FileViewModel
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.Highlighter
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.theme.MonoFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FONT_SIZE = 12.5f
private const val LINE_HEIGHT = 19f

@Composable
fun FileViewerScreen(vm: FileViewModel, prefs: UserPrefs, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var menu by remember { mutableStateOf(false) }

    val fileName = vm.path.substringAfterLast('/')
    val folder = vm.path.substringBeforeLast('/', "")
    val text = (state as? UiState.Success)?.data?.text

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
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
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Wrap long lines") },
                            leadingIcon = { if (wrap) Icon(Icons.Default.Check, null) },
                            onClick = { prefs.setWrapLines(!wrap); menu = false },
                        )
                        if (text != null) {
                            DropdownMenuItem(
                                text = { Text("Copy file contents") },
                                onClick = { menu = false; copyText(context, fileName, text) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Copy link") },
                            onClick = { menu = false; copyText(context, "File link", vm.webUrl) },
                        )
                        DropdownMenuItem(
                            text = { Text("Share link") },
                            onClick = { menu = false; shareText(context, vm.webUrl) },
                        )
                        DropdownMenuItem(
                            text = { Text("Open on GitHub") },
                            onClick = { menu = false; uriHandler.openUri(vm.webUrl) },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                UiState.Loading -> SkeletonList(rows = 8)
                is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(top = 64.dp))
                is UiState.Success -> {
                    val content = s.data.text
                    if (content == null) {
                        MessageState(
                            icon = painterResource(R.drawable.ic_file),
                            title = "Can’t preview this file",
                            message = "Binary files can’t be displayed in GitPlay yet. You can still open it on GitHub.",
                            modifier = Modifier.padding(top = 64.dp),
                            actionLabel = "Open on GitHub",
                            onAction = { uriHandler.openUri(vm.webUrl) },
                        )
                    } else {
                        CodeView(content, fileName, wrap, s.data.truncated)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeView(raw: String, fileName: String, wrap: Boolean, truncated: Boolean) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val palette = if (dark) Highlighter.DarkPalette else Highlighter.LightPalette

    // Normalise once so highlight offsets match the lines we draw.
    val text = remember(raw) { raw.replace("\r", "").replace("\t", "    ") }
    val lineRanges = remember(text) { computeLineRanges(text) }
    val sizeLabel = remember(raw) { formatSize(raw.toByteArray().size.toLong()) }

    val highlighted by produceState<AnnotatedString?>(null, text, fileName, dark) {
        value = withContext(Dispatchers.Default) { Highlighter.highlight(text, fileName, palette) }
    }

    val density = LocalDensity.current
    val charWidth = with(density) { (FONT_SIZE * 0.6f).sp.toDp() }
    val digits = lineRanges.size.toString().length
    val gutter = charWidth * digits + 28.dp
    val longest = remember(lineRanges) { lineRanges.maxOfOrNull { it.last - it.first } ?: 0 }
    val contentWidth = gutter + charWidth * longest.coerceAtMost(600) + 32.dp

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${lineRanges.size} lines  ·  $sizeLabel",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            if (truncated) {
                Text("First 100k characters", style = MaterialTheme.typography.labelMedium, color = colors.tertiary)
            }
        }

        val listModifier = if (wrap) Modifier.fillMaxSize() else Modifier.width(maxOf(contentWidth, 0.dp)).fillMaxHeight()
        val scrollModifier = if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(rememberScrollState())

        Box(Modifier.fillMaxSize().background(colors.surfaceContainerLow)) {
            Box(scrollModifier) {
                SelectionContainer {
                    LazyColumn(listModifier) {
                        itemsIndexed(lineRanges) { index, range ->
                            val line = highlighted?.subSequence(range.first, range.last)
                                ?: AnnotatedString(text.substring(range.first, range.last))
                            Row(if (wrap) Modifier.fillMaxWidth() else Modifier.width(contentWidth)) {
                                DisableSelection {
                                    Text(
                                        (index + 1).toString(),
                                        fontFamily = MonoFont,
                                        fontSize = FONT_SIZE.sp,
                                        lineHeight = LINE_HEIGHT.sp,
                                        color = colors.outline,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(gutter).padding(end = 12.dp),
                                    )
                                }
                                Text(
                                    line,
                                    fontFamily = MonoFont,
                                    fontSize = FONT_SIZE.sp,
                                    lineHeight = LINE_HEIGHT.sp,
                                    color = colors.onSurface,
                                    softWrap = wrap,
                                    overflow = TextOverflow.Clip,
                                    modifier = if (wrap) Modifier.weight(1f).padding(end = 16.dp) else Modifier,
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
