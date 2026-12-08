@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.repo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.FileViewModel
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.LanguageDot
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.VisibilityBadge
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.relativeTime

@Composable
fun RepoDetailScreen(vm: RepoDetailViewModel, onBack: () -> Unit, onOpenFile: (String) -> Unit) {
    val info by vm.info.collectAsStateWithLifecycle()
    val path by vm.path.collectAsStateWithLifecycle()
    val contents by vm.contents.collectAsStateWithLifecycle()
    val readme by vm.readme.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = tab == 0 && path.isNotEmpty()) { vm.up() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { InfoCard(info, vm::loadInfo) }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Files", "README").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = tab == i,
                            onClick = { tab = i },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            label = { Text(label) },
                        )
                    }
                }
            }
            if (tab == 0) {
                filesSection(path, contents, vm::up, vm::open, onOpenFile, vm::reloadContents)
            } else {
                readmeSection(readme, vm::loadReadme)
            }
        }
    }
}

@Composable
private fun InfoCard(info: UiState<GhRepo>, onRetry: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        when (info) {
            UiState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator(Modifier.size(40.dp))
            }
            is UiState.Error -> Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(info.message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text("Retry") }
            }
            is UiState.Success -> {
                val r = info.data
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(r.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        VisibilityBadge(r.isPrivate)
                    }
                    if (!r.description.isNullOrBlank()) {
                        Text(r.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.language?.let { LanguageDot(it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(rememberVectorPainter(Icons.Default.Star), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(" ${r.stars}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${r.forks} forks", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${r.openIssues} issues", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        buildString {
                            append("Branch: ${r.defaultBranch}")
                            r.license?.name?.let { append("  |  $it") }
                            val t = relativeTime(r.updatedAt)
                            if (t.isNotEmpty()) append("  |  Updated $t")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (r.topics.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            r.topics.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                        }
                    }
                    if (r.htmlUrl.isNotBlank()) {
                        OutlinedButton(onClick = { uriHandler.openUri(r.htmlUrl) }) { Text("Open on GitHub") }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.filesSection(
    path: String,
    state: UiState<List<GhContent>>,
    onUp: () -> Unit,
    onOpenDir: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onRetry: () -> Unit,
) {
    item {
        Text(
            if (path.isEmpty()) "/" else "/ " + path.replace("/", " / "),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
    if (path.isNotEmpty()) item("up") { FileRow(R.drawable.ic_folder, "..", null, onUp) }
    when (state) {
        UiState.Loading -> item("loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
        is UiState.Error -> item("error") { ErrorState(state.message, onRetry) }
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                item("empty") {
                    Text("This folder is empty.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                }
            } else {
                items(state.data, key = { it.path }) { c ->
                    val isDir = c.type == "dir"
                    FileRow(
                        icon = if (isDir) R.drawable.ic_folder else R.drawable.ic_file,
                        name = c.name,
                        size = if (isDir) null else formatSize(c.size),
                        onClick = { if (isDir) onOpenDir(c.path) else onOpenFile(c.path) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileRow(icon: Int, name: String, size: String?, onClick: () -> Unit) {
    val isFolder = icon == R.drawable.ic_folder
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Icon(
                    painterResource(icon), null,
                    tint = if (isFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingContent = size?.let { s ->
                @Composable { Text(s, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            },
        )
    }
}

private fun LazyListScope.readmeSection(state: UiState<String?>, onRetry: () -> Unit) {
    when (state) {
        UiState.Loading -> item("readme-loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
        is UiState.Error -> item("readme-error") { ErrorState(state.message, onRetry) }
        is UiState.Success -> {
            val text = state.data
            if (text == null) {
                item("readme-none") {
                    MessageState(
                        icon = painterResource(R.drawable.ic_file),
                        title = "No README",
                        message = "This repository doesn’t have a README file.",
                    )
                }
            } else {
                item("readme") {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) { MarkdownText(text, Modifier.padding(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun FileViewerScreen(vm: FileViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.path.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                is UiState.Error -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    ErrorState(s.message, vm::load, Modifier.padding(top = 64.dp))
                }
                is UiState.Success -> {
                    val text = s.data.text
                    if (text == null) {
                        MessageState(
                            icon = painterResource(R.drawable.ic_file),
                            title = "Can’t preview this file",
                            message = "Binary files can’t be displayed in GitPlay yet.",
                            modifier = Modifier.padding(top = 64.dp),
                        )
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            if (s.data.truncated) {
                                Text(
                                    "Showing the first 100,000 characters.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            SelectionContainer {
                                Text(
                                    text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    softWrap = false,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
