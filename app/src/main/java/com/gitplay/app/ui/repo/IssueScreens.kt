@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhPullFile
import com.gitplay.app.ui.IssueDetailViewModel
import com.gitplay.app.ui.ItemFilter
import com.gitplay.app.ui.PagedState
import com.gitplay.app.ui.PullDetailViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.RowDivider
import com.gitplay.app.ui.components.SectionLabel
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.theme.MonoFont

// ---------- Status colours & small pieces ----------

private val OpenColor = Color(0xFF1F9D55)
private val PurpleColor = Color(0xFF8957E5)
private val RedColor = Color(0xFFD1453B)
private val GrayColor = Color(0xFF7A8581)

private fun issueStatus(i: GhIssue): Pair<String, Color> = when {
    i.state == "open" -> "Open" to OpenColor
    i.stateReason == "not_planned" -> "Closed" to GrayColor
    else -> "Closed" to PurpleColor
}

private fun pullStatus(p: GhPull): Pair<String, Color> = when {
    p.isMerged -> "Merged" to PurpleColor
    p.state == "open" && p.draft -> "Draft" to GrayColor
    p.state == "open" -> "Open" to OpenColor
    else -> "Closed" to RedColor
}

@Composable
private fun StatusBadge(label: String, color: Color) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

private fun parseLabelColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor("#" + hex.trimStart('#'))) }.getOrDefault(GrayColor)

@Composable
private fun LabelPill(label: GhLabel) {
    val bg = parseLabelColor(label.color)
    Text(
        label.name,
        style = MaterialTheme.typography.labelSmall,
        color = if (bg.luminance() > 0.55f) Color.Black else Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun Labels(labels: List<GhLabel>) {
    if (labels.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { LabelPill(it) }
    }
}

private fun meta(number: Int, createdAt: String?, author: String?, comments: Int): String {
    val time = relativeTime(createdAt)
    return listOfNotNull(
        "#$number",
        time.takeIf { it.isNotEmpty() }?.let { "opened $it" },
        author?.takeIf { it.isNotBlank() }?.let { "by $it" },
        comments.takeIf { it > 0 }?.let { if (it == 1) "1 comment" else "$it comments" },
    ).joinToString("  ·  ")
}

// ---------- Lists inside the repository screen ----------

@Composable
private fun FilterRow(filter: ItemFilter, onFilter: (ItemFilter) -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ItemFilter.entries.forEach { f ->
            FilterChip(selected = filter == f, onClick = { onFilter(f) }, label = { Text(f.label) })
        }
    }
}

private fun <T> LazyListScope.pagedItems(
    state: PagedState<T>,
    keyPrefix: String,
    emptyTitle: String,
    emptyMessage: String,
    key: (T) -> Any,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    row: @Composable (T) -> Unit,
) {
    when {
        state.loading || (!state.loaded && state.items.isEmpty()) -> item(key = "$keyPrefix-loading") { SkeletonList() }
        state.error != null && state.items.isEmpty() -> item(key = "$keyPrefix-error") { ErrorState(state.error, onRetry) }
        state.items.isEmpty() -> item(key = "$keyPrefix-empty") {
            MessageState(
                icon = painterResource(R.drawable.ic_file),
                title = emptyTitle,
                message = emptyMessage,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        else -> {
            items(state.items, key = { "$keyPrefix-${key(it)}" }) { item ->
                Column {
                    row(item)
                    RowDivider()
                }
            }
            item(key = "$keyPrefix-more") {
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

internal fun LazyListScope.issuesSection(
    state: PagedState<GhIssue>,
    filter: ItemFilter,
    onFilter: (ItemFilter) -> Unit,
    onOpen: (Int) -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
) {
    item(key = "issues-filter") { FilterRow(filter, onFilter) }
    pagedItems(
        state = state,
        keyPrefix = "issue",
        emptyTitle = "No ${filter.label.lowercase()} issues",
        emptyMessage = if (filter == ItemFilter.OPEN) "Nothing needs attention here." else "No issues have been closed yet.",
        key = { it.number },
        onRetry = onRetry,
        onMore = onMore,
    ) { issue -> IssueRow(issue) { onOpen(issue.number) } }
}

internal fun LazyListScope.pullsSection(
    state: PagedState<GhPull>,
    filter: ItemFilter,
    onFilter: (ItemFilter) -> Unit,
    onOpen: (Int) -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
) {
    item(key = "pulls-filter") { FilterRow(filter, onFilter) }
    pagedItems(
        state = state,
        keyPrefix = "pull",
        emptyTitle = "No ${filter.label.lowercase()} pull requests",
        emptyMessage = if (filter == ItemFilter.OPEN) "There’s nothing waiting for review." else "No pull requests have been closed yet.",
        key = { it.number },
        onRetry = onRetry,
        onMore = onMore,
    ) { pull -> PullRow(pull) { onOpen(pull.number) } }
}

@Composable
private fun IssueRow(issue: GhIssue, onClick: () -> Unit) {
    val (_, color) = issueStatus(issue)
    ItemRow(R.drawable.ic_issue, issue.title, color, issue.labels, meta(issue.number, issue.createdAt, issue.user?.login, issue.comments), null, onClick)
}

@Composable
private fun PullRow(pull: GhPull, onClick: () -> Unit) {
    val (_, color) = pullStatus(pull)
    val branches = if (pull.head != null && pull.base != null) "${pull.head.ref} → ${pull.base.ref}" else null
    ItemRow(R.drawable.ic_pull, pull.title, color, pull.labels, meta(pull.number, pull.createdAt, pull.user?.login, 0), branches, onClick)
}

@Composable
private fun ItemRow(icon: Int, title: String, color: Color, labels: List<GhLabel>, meta: String, branches: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.padding(top = 1.dp).size(20.dp), tint = color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Labels(labels.take(5))
            Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (branches != null) {
                Text(
                    branches,
                    fontFamily = MonoFont,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------- Conversation (shared by issues and pull requests) ----------

private fun LazyListScope.conversationSection(
    body: String?,
    comments: UiState<List<GhComment>>,
    onRetry: () -> Unit,
) {
    item(key = "body") {
        if (body.isNullOrBlank()) {
            Text(
                "No description provided.",
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
        } else {
            MarkdownText(body, Modifier.padding(20.dp))
        }
    }
    item(key = "conversation-label") {
        val count = (comments as? UiState.Success)?.data?.size
        SectionLabel(if (count == null) "Conversation" else "Conversation  ·  $count")
    }
    when (comments) {
        UiState.Loading -> item(key = "comments-loading") { SkeletonList(rows = 3) }
        is UiState.Error -> item(key = "comments-error") { ErrorState(comments.message, onRetry) }
        is UiState.Success -> {
            if (comments.data.isEmpty()) {
                item(key = "comments-none") {
                    Text(
                        "No comments yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            } else {
                items(comments.data, key = { "comment-${it.id}" }) { c -> CommentItem(c) }
            }
        }
    }
}

@Composable
private fun CommentItem(comment: GhComment) {
    Column {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(comment.user?.avatarUrl.orEmpty(), 28.dp)
                Text(comment.user?.login ?: "ghost", style = MaterialTheme.typography.labelLarge)
                val time = relativeTime(comment.createdAt)
                if (time.isNotEmpty()) {
                    Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            MarkdownText(comment.body)
        }
        RowDivider()
    }
}

@Composable
private fun DetailMenu(webUrl: String) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { open = false; uriHandler.openUri(webUrl) })
        DropdownMenuItem(text = { Text("Share link") }, onClick = { open = false; shareText(context, webUrl) })
        DropdownMenuItem(text = { Text("Copy link") }, onClick = { open = false; copyText(context, "Link", webUrl) })
    }
}

@Composable
private fun DetailHeader(
    title: String,
    status: Pair<String, Color>,
    meta: String,
    labels: List<GhLabel>,
    extra: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusBadge(status.first, status.second)
            Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
        Labels(labels)
        extra()
    }
}

// ---------- Issue detail ----------

@Composable
fun IssueDetailScreen(vm: IssueDetailViewModel, onBack: () -> Unit) {
    val info by vm.info.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Issue #${vm.number}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { DetailMenu(vm.webUrl) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            when (val i = info) {
                UiState.Loading -> item(key = "loading") { SkeletonList(rows = 3) }
                is UiState.Error -> item(key = "error") { ErrorState(i.message, vm::load) }
                is UiState.Success -> {
                    val issue = i.data
                    item(key = "header") {
                        DetailHeader(
                            title = issue.title,
                            status = issueStatus(issue),
                            meta = meta(issue.number, issue.createdAt, issue.user?.login, 0),
                            labels = issue.labels,
                        )
                    }
                    item(key = "divider") { RowDivider() }
                    conversationSection(issue.body, comments, vm::loadComments)
                }
            }
        }
    }
}

// ---------- Pull request detail ----------

@Composable
fun PullDetailScreen(vm: PullDetailViewModel, onBack: () -> Unit) {
    val info by vm.info.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(tab) { if (tab == 1) vm.ensureFiles() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pull request #${vm.number}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { DetailMenu(vm.webUrl) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            when (val i = info) {
                UiState.Loading -> item(key = "loading") { SkeletonList(rows = 3) }
                is UiState.Error -> item(key = "error") { ErrorState(i.message, vm::load) }
                is UiState.Success -> {
                    val pull = i.data
                    item(key = "header") {
                        DetailHeader(
                            title = pull.title,
                            status = pullStatus(pull),
                            meta = meta(pull.number, pull.createdAt, pull.user?.login, 0),
                            labels = pull.labels,
                        ) {
                            if (pull.head != null && pull.base != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Mono(pull.head.ref, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f, fill = false))
                                    Mono("  →  ")
                                    Mono(pull.base.ref, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f, fill = false))
                                }
                            }
                            StatStrip(
                                listOf(
                                    "+${pull.additions}" to "Added",
                                    "−${pull.deletions}" to "Removed",
                                    "${pull.changedFiles}" to "Files",
                                    "${pull.commits}" to "Commits",
                                ),
                                Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    stickyHeader(key = "tabs") {
                        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                            listOf("Conversation", "Files changed").forEachIndexed { index, label ->
                                Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
                            }
                        }
                    }
                    if (tab == 0) {
                        conversationSection(pull.body, comments, vm::loadComments)
                    } else {
                        filesChangedSection(files, pull.changedFiles, expanded, vm::loadFiles) { uriHandler.openUri(pull.htmlUrl.ifBlank { vm.webUrl }) }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.filesChangedSection(
    state: UiState<List<GhPullFile>>,
    totalFiles: Int,
    expanded: MutableMap<String, Boolean>,
    onRetry: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    when (state) {
        UiState.Loading -> item(key = "files-loading") { SkeletonList(rows = 4) }
        is UiState.Error -> item(key = "files-error") { ErrorState(state.message, onRetry) }
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                item(key = "files-none") {
                    Text("No file changes.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
                }
            } else {
                items(state.data, key = { "file-${it.filename}" }) { f ->
                    FileDiffItem(f, expanded[f.filename] == true, { expanded[f.filename] = expanded[f.filename] != true }, onOpenWeb)
                }
                if (totalFiles > state.data.size) {
                    item(key = "files-more") {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Showing the first ${state.data.size} of $totalFiles files.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onOpenWeb) { Text("View all on GitHub") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileDiffItem(file: GhPullFile, expanded: Boolean, onToggle: () -> Unit, onOpenWeb: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(file.filename.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(file.filename.substringBeforeLast('/', "").ifEmpty { null }, file.status).joinToString("  ·  "),
                    fontFamily = MonoFont,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text("+${file.additions}", fontFamily = MonoFont, style = MaterialTheme.typography.labelMedium, color = OpenColor)
            Spacer(Modifier.width(8.dp))
            Text("−${file.deletions}", fontFamily = MonoFont, style = MaterialTheme.typography.labelMedium, color = RedColor)
        }
        if (expanded) {
            if (file.patch == null) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        "No diff to show. The file is binary, renamed without changes, or too large.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onOpenWeb) { Text("Open on GitHub") }
                }
            } else {
                DiffView(file.patch)
            }
        }
        RowDivider()
    }
}

private const val DIFF_LINE_LIMIT = 500
private const val DIFF_FONT = 11.5f

@Composable
private fun DiffView(patch: String) {
    val all = remember(patch) { patch.replace("\t", "    ").split('\n') }
    val lines = if (all.size > DIFF_LINE_LIMIT) all.take(DIFF_LINE_LIMIT) else all
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val charWidth = with(density) { (DIFF_FONT * 0.6f).sp.toDp() }
    val longest = lines.maxOfOrNull { it.length } ?: 0
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val width = maxOf(screen, charWidth * longest.coerceAtMost(300) + 32.dp)

    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            lines.forEach { line ->
                val bg = when {
                    line.startsWith("+") -> OpenColor.copy(alpha = 0.16f)
                    line.startsWith("-") -> RedColor.copy(alpha = 0.16f)
                    line.startsWith("@@") -> colors.primaryContainer.copy(alpha = 0.45f)
                    else -> Color.Transparent
                }
                Text(
                    if (line.isEmpty()) " " else line,
                    fontFamily = MonoFont,
                    fontSize = DIFF_FONT.sp,
                    lineHeight = 17.sp,
                    softWrap = false,
                    color = if (line.startsWith("@@")) colors.onPrimaryContainer else colors.onSurface,
                    modifier = Modifier.width(width).background(bg).padding(horizontal = 12.dp),
                )
            }
        }
        if (all.size > DIFF_LINE_LIMIT) {
            Text(
                "Diff shortened to the first $DIFF_LINE_LIMIT lines.",
                style = MaterialTheme.typography.labelMedium,
                color = colors.tertiary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}
