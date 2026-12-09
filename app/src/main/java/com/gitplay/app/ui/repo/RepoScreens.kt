@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
)

package com.gitplay.app.ui.repo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.CommitsState
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.FavoriteButton
import com.gitplay.app.ui.components.LanguageBar
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoAvatar
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.RowDivider
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.TopicPill
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.theme.MonoFont

@Composable
fun RepoDetailScreen(
    vm: RepoDetailViewModel,
    onBack: () -> Unit,
    onOpenFile: (path: String, ref: String?) -> Unit,
    onOpenIssue: (Int) -> Unit,
    onOpenPull: (Int) -> Unit,
) {
    val info by vm.info.collectAsStateWithLifecycle()
    val ref by vm.ref.collectAsStateWithLifecycle()
    val path by vm.path.collectAsStateWithLifecycle()
    val contents by vm.contents.collectAsStateWithLifecycle()
    val readme by vm.readme.collectAsStateWithLifecycle()
    val branches by vm.branches.collectAsStateWithLifecycle()
    val languages by vm.languages.collectAsStateWithLifecycle()
    val commits by vm.commits.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val issues by vm.issues.collectAsStateWithLifecycle()
    val issueFilter by vm.issueFilter.collectAsStateWithLifecycle()
    val pulls by vm.pulls.collectAsStateWithLifecycle()
    val pullFilter by vm.pullFilter.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showBranches by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    val repo = (info as? UiState.Success)?.data
    val shownRef = ref ?: repo?.defaultBranch
    val isFavorite = favorites.any { it.equals(repo?.fullName ?: "${vm.owner}/${vm.name}", ignoreCase = true) }
    val webUrl = repo?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://github.com/${vm.owner}/${vm.name}"

    BackHandler(enabled = tab == 0 && path.isNotEmpty()) { vm.up() }
    LaunchedEffect(tab) {
        when (tab) {
            2 -> vm.ensureCommits()
            3 -> vm.ensureIssues()
            4 -> vm.ensurePulls()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(vm.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    FavoriteButton(isFavorite, vm::toggleFavorite)
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { menu = false; uriHandler.openUri(webUrl) })
                        DropdownMenuItem(text = { Text("Share link") }, onClick = { menu = false; shareText(context, webUrl) })
                        DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; copyText(context, "Repository link", webUrl) })
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "header") { RepoHeader(info, languages, vm::loadInfo) }

            stickyHeader(key = "tabs") {
                PrimaryScrollableTabRow(
                    selectedTabIndex = tab,
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = 12.dp,
                ) {
                    listOf("Files", "README", "Commits", "Issues", "Pull requests").forEachIndexed { index, label ->
                        Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
                    }
                }
            }

            when (tab) {
                0 -> {
                    item(key = "controls") {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = { showBranches = true },
                                enabled = shownRef != null,
                                label = { Text(shownRef ?: "…", fontFamily = MonoFont) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_branch), null, Modifier.size(18.dp)) },
                                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                            )
                            Breadcrumbs(path, vm::open)
                        }
                    }
                    filesSection(
                        state = contents,
                        path = path,
                        onUp = vm::up,
                        onOpenDir = vm::open,
                        onOpenFile = { onOpenFile(it, ref) },
                        onRetry = vm::reloadContents,
                    )
                }
                1 -> readmeSection(readme, vm::loadReadme)
                2 -> commitsSection(
                    state = commits,
                    onOpenCommit = { url -> if (url.isNotBlank()) uriHandler.openUri(url) },
                    onRetry = vm::reloadCommits,
                    onMore = vm::loadMoreCommits,
                )
                3 -> issuesSection(
                    state = issues,
                    filter = issueFilter,
                    onFilter = vm::setIssueFilter,
                    onOpen = onOpenIssue,
                    onRetry = vm::reloadIssues,
                    onMore = vm::moreIssues,
                )
                else -> pullsSection(
                    state = pulls,
                    filter = pullFilter,
                    onFilter = vm::setPullFilter,
                    onOpen = onOpenPull,
                    onRetry = vm::reloadPulls,
                    onMore = vm::morePulls,
                )
            }
        }
    }

    if (showBranches) {
        BranchSheet(
            branches = branches,
            current = shownRef,
            defaultBranch = repo?.defaultBranch,
            onSelect = { vm.selectBranch(it); showBranches = false; tab = 0 },
            onRetry = vm::loadBranches,
            onDismiss = { showBranches = false },
        )
    }
}

// ---------- Header ----------

@Composable
private fun RepoHeader(info: UiState<GhRepo>, languages: UiState<Map<String, Long>>, onRetry: () -> Unit) {
    when (info) {
        UiState.Loading -> SkeletonList(rows = 2)
        is UiState.Error -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(info.message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry) { Text("Retry") }
        }
        is UiState.Success -> {
            val r = info.data
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(r.owner.avatarUrl, 24.dp)
                    Text(r.owner.login, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.isPrivate) Tag("PRIVATE")
                    if (r.archived) Tag("ARCHIVED")
                    if (r.fork) Tag("FORK")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RepoAvatar(r.name, r.language, size = 56.dp)
                    Text(r.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                }
                if (!r.description.isNullOrBlank()) {
                    Text(r.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (r.topics.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        r.topics.forEach { TopicPill(it) }
                    }
                }
                StatStrip(
                    listOf(
                        compactCount(r.stars) to "Stars",
                        compactCount(r.forks) to "Forks",
                        compactCount(r.openIssues) to "Issues",
                    ),
                    Modifier.padding(vertical = 6.dp),
                )
                (languages as? UiState.Success)?.data?.takeIf { it.isNotEmpty() }?.let { LanguageBar(it.toList()) }
                val meta = listOfNotNull(
                    r.license?.name,
                    relativeTime(r.updatedAt).takeIf { it.isNotEmpty() }?.let { "Updated $it" },
                ).joinToString("  ·  ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------- Files ----------

@Composable
private fun Breadcrumbs(path: String, onOpen: (String) -> Unit) {
    val parts = if (path.isEmpty()) emptyList() else path.split('/')
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        Crumb("root", active = parts.isEmpty()) { onOpen("") }
        parts.forEachIndexed { index, part ->
            Mono("  /  ")
            Crumb(part, active = index == parts.lastIndex) { onOpen(parts.take(index + 1).joinToString("/")) }
        }
    }
}

@Composable
private fun Crumb(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        fontFamily = MonoFont,
        style = MaterialTheme.typography.labelLarge,
        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(enabled = !active, onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

private fun LazyListScope.filesSection(
    state: UiState<List<GhContent>>,
    path: String,
    onUp: () -> Unit,
    onOpenDir: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onRetry: () -> Unit,
) {
    if (path.isNotEmpty()) {
        item(key = "up") { FileRow(folder = true, name = "..", size = null, onClick = onUp) }
    }
    when (state) {
        UiState.Loading -> item(key = "files-loading") { SkeletonList(rows = 5) }
        is UiState.Error -> item(key = "files-error") { ErrorState(state.message, onRetry) }
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                item(key = "files-empty") {
                    Text(
                        "This folder is empty.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                items(state.data, key = { it.path }) { c ->
                    val isDir = c.type == "dir"
                    FileRow(
                        folder = isDir,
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
private fun FileRow(folder: Boolean, name: String, size: String?, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(if (folder) R.drawable.ic_folder else R.drawable.ic_file),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (folder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (size != null) {
                Spacer(Modifier.width(12.dp))
                Mono(size)
            }
        }
        RowDivider()
    }
}

// ---------- README ----------

private fun LazyListScope.readmeSection(state: UiState<String?>, onRetry: () -> Unit) {
    when (state) {
        UiState.Loading -> item(key = "readme-loading") { SkeletonList(rows = 4) }
        is UiState.Error -> item(key = "readme-error") { ErrorState(state.message, onRetry) }
        is UiState.Success -> {
            val text = state.data
            if (text == null) {
                item(key = "readme-none") {
                    MessageState(
                        icon = painterResource(R.drawable.ic_file),
                        title = "No README",
                        message = "This repository doesn’t have a README file.",
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            } else {
                item(key = "readme") { MarkdownText(text, Modifier.padding(20.dp)) }
            }
        }
    }
}

// ---------- Commits ----------

private fun LazyListScope.commitsSection(
    state: CommitsState,
    onOpenCommit: (String) -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
) {
    when {
        state.loading || (!state.loaded && state.items.isEmpty()) -> item(key = "commits-loading") { SkeletonList() }
        state.error != null && state.items.isEmpty() -> item(key = "commits-error") { ErrorState(state.error, onRetry) }
        state.items.isEmpty() -> item(key = "commits-empty") {
            MessageState(
                icon = painterResource(R.drawable.ic_file),
                title = "No commits yet",
                message = "This branch doesn’t have any commits.",
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        else -> {
            items(state.items, key = { it.sha }) { c -> CommitRow(c) { onOpenCommit(c.htmlUrl) } }
            item(key = "commits-more") {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (state.error != null) {
                        Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!state.endReached) {
                        TextButton(onClick = onMore, enabled = !state.loadingMore) {
                            Text(if (state.loadingMore) "Loading…" else "Load more")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommitRow(commit: GhCommit, onClick: () -> Unit) {
    val author = commit.author?.login?.takeIf { it.isNotBlank() } ?: commit.commit.author?.name ?: "Unknown"
    val time = relativeTime(commit.commit.author?.date)
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painterResource(R.drawable.ic_commit),
                contentDescription = null,
                modifier = Modifier.padding(top = 2.dp, end = 14.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    commit.commit.message.lineSequence().first(),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (time.isEmpty()) author else "$author  ·  $time",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Mono(commit.sha.take(7))
        }
        RowDivider()
    }
}

// ---------- Branch picker ----------

@Composable
private fun BranchSheet(
    branches: UiState<List<GhBranch>>,
    current: String?,
    defaultBranch: String?,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Text(
            "Switch branch",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        when (branches) {
            UiState.Loading -> SkeletonList(rows = 3)
            is UiState.Error -> ErrorState(branches.message, onRetry)
            is UiState.Success -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(branches.data, key = { it.name }) { b ->
                    ListItem(
                        headlineContent = { Text(b.name, fontFamily = MonoFont) },
                        supportingContent = if (b.name == defaultBranch) {
                            @Composable { Text("Default branch") }
                        } else null,
                        trailingContent = if (b.name == current) {
                            @Composable { Icon(Icons.Default.Check, "Selected", tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onSelect(b.name) },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
