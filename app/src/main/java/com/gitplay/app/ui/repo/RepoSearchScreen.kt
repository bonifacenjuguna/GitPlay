@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.CodeScope
import com.gitplay.app.ui.RepoSearchMode
import com.gitplay.app.ui.RepoSearchViewModel
import com.gitplay.app.ui.components.*

private const val MAX_FILE_RESULTS = 200

/** Jump to any file by name, or search inside the code of one repository. */
@Composable
fun RepoSearchScreen(vm: RepoSearchViewModel, owner: String, name: String, ref: String?, actions: Actions) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val scope by vm.scope.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val paths by vm.paths.collectAsStateWithLifecycle()
    val code by vm.code.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Find in repository", actions.back, subtitle = "$owner/$name") },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchField(
                query,
                vm::setQuery,
                if (mode == RepoSearchMode.FILES) "File name, e.g. main kt" else "Search code",
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp)) {
                RepoSearchMode.entries.forEachIndexed { index, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { vm.setMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(index, RepoSearchMode.entries.size),
                        label = { Text(m.label) },
                    )
                }
            }
            if (mode == RepoSearchMode.CODE) {
                Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodeScope.entries.forEach { s ->
                        FilterChip(selected = scope == s, onClick = { vm.setScope(s) }, label = { Text(s.label) })
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (mode == RepoSearchMode.FILES) {
                    when (val p = paths) {
                        UiState.Loading -> SkeletonList()
                        is UiState.Error -> ErrorState(p.message, vm::loadPaths, Modifier.align(Alignment.Center))
                        is UiState.Success -> {
                            val results = remember(p.data, query) { p.data.filter { matchesQuery(it, query) }.take(MAX_FILE_RESULTS) }
                            if (results.isEmpty()) {
                                MessageState(painterResource(Ic.File), "No matching files", "Try fewer or different words.", Modifier.align(Alignment.Center))
                            } else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                                item {
                                    Text(
                                        if (query.isBlank()) "${p.data.size} files" else "${results.size} matches",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
                                    )
                                }
                                items(results, key = { it }) { path ->
                                    PathRow(path) { actions.file(owner, name, path, ref) }
                                }
                            }
                        }
                    }
                } else {
                    when {
                        query.isBlank() -> MessageState(
                            painterResource(Ic.Code), "Search the code",
                            "Find text inside files. GitHub limits code search to 10 requests a minute.",
                            Modifier.align(Alignment.Center),
                        )
                        code.loading || !code.loaded -> SkeletonList()
                        code.error != null && code.items.isEmpty() ->
                            ErrorState(code.error.orEmpty(), vm.code::refresh, Modifier.align(Alignment.Center))
                        code.items.isEmpty() -> MessageState(
                            painterResource(Ic.Code), "No matches",
                            "GitHub only indexes the default branch of a repository.",
                            Modifier.align(Alignment.Center),
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            code.total?.let { total ->
                                item { Text("$total results", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            items(code.items, key = { it.path }) { hit ->
                                Surface(
                                    onClick = { actions.file(owner, name, hit.path, null) },
                                    shape = androidx.compose.ui.graphics.RectangleShape,
                                    color = androidx.compose.ui.graphics.Color.Transparent,
                                    modifier = Modifier.fillMaxWidth().rowRule(),
                                ) {
                                    Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(hit.name, style = MaterialTheme.typography.titleSmall)
                                        Mono(hit.path)
                                        hit.textMatches.firstOrNull()?.fragment?.takeIf { it.isNotBlank() }?.let { fragment ->
                                            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                                Text(
                                                    fragment.trim(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontFamily = com.gitplay.app.ui.theme.MonoFont,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(10.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            pagerFooter(code, vm.code::loadMore, vm.code::loadMore)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PathRow(path: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = ScreenPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(Ic.File), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(path.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val folder = path.substringBeforeLast('/', "")
            if (folder.isNotEmpty()) Mono(folder, Modifier.fillMaxWidth())
        }
    }
}
