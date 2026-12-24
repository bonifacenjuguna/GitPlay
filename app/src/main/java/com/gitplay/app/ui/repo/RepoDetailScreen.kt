@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.gitplay.app.notify.isFinished
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.*

// Ordered by how often people need them.
private enum class RepoTab(val label: String) {
    CODE("Code"), ISSUES("Issues"), PULLS("Pull requests"),
    RELEASES("Releases"), COMMITS("Commits"), ACTIONS("Actions"),
}

@Composable
fun RepoDetailScreen(vm: RepoDetailViewModel, actions: Actions, prefs: com.gitplay.app.data.UserPrefs) {
    val watch = com.gitplay.app.ui.notify.rememberWatchController(prefs)
    watch.gate.Dialogs()
    val info by vm.info.collectAsStateWithLifecycle()
    val starred by vm.starred.collectAsStateWithLifecycle()
    val starDelta by vm.starDelta.collectAsStateWithLifecycle()
    val creating by vm.creating.collectAsStateWithLifecycle()
    val ref by vm.ref.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<com.gitplay.app.ui.report.ReportTarget?>(null) }
    var newIssue by remember { mutableStateOf(false) }
    var newBranch by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf(false) }
    var newRelease by remember { mutableStateOf(false) }
    var runWorkflow by remember { mutableStateOf(false) }
    var confirmFork by remember { mutableStateOf(false) }
    var contribute by remember { mutableStateOf(false) }
    var licenseDialog by remember { mutableStateOf(false) }
    var customLicense by remember { mutableStateOf(false) }
    var showArtifacts by remember { mutableStateOf(false) }
    val download = com.gitplay.app.ui.downloads.rememberDownloader()
    var addMenu by remember { mutableStateOf(false) }
    val watching by vm.watching.collectAsStateWithLifecycle()
    val branchesState by vm.branches.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val branchNames = (branchesState as? UiState.Success)?.data?.map { it.name }.orEmpty()
    val tab = RepoTab.entries[tabIndex]
    val repo = (info as? UiState.Success)?.data
    val bookmarks by prefs.bookmarks.collectAsStateWithLifecycle()
    val fullName = repo?.fullName ?: "${vm.owner}/${vm.name}"
    val webUrl = repo?.htmlUrl?.ifBlank { null } ?: "https://github.com/${vm.owner}/${vm.name}"

    val path by vm.path.collectAsStateWithLifecycle()
    // Inside a folder the header and section pills make way for the files.
    val inFolder = tab == RepoTab.CODE && path.isNotEmpty()
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    var shownPath by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(path) {
        if (path != shownPath) { shownPath = path; list.scrollToItem(0) }
    }
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    androidx.activity.compose.BackHandler(enabled = inFolder) { vm.up() }

    // Workflow runs stay live on every tab: quickly while something is running, slowly otherwise (to notice new ones).
    val runList by vm.runs.state.collectAsStateWithLifecycle()
    val expectingRun by vm.expectingRun.collectAsStateWithLifecycle()
    val activeRuns = runList.items.count { !it.isFinished }
    LaunchedEffect(Unit) { vm.runs.ensureLoaded() }
    com.gitplay.app.ui.components.AutoRefresh(if (activeRuns > 0 || expectingRun) 5 else 30) { vm.refreshRunsLive() }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tab) {
        when (tab) {
            RepoTab.ISSUES -> vm.issues.ensureLoaded()
            RepoTab.PULLS -> vm.pulls.ensureLoaded()
            RepoTab.COMMITS -> vm.commits.ensureLoaded()
            RepoTab.RELEASES -> vm.releases.ensureLoaded()
            RepoTab.ACTIONS -> vm.runs.ensureLoaded()
            else -> Unit
        }
    }

    reportTarget?.let { com.gitplay.app.ui.report.ReportSheet(it) { reportTarget = null } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                // The header already names the repository, so the bar stays empty until it scrolls away.
                title = if (inFolder) path.substringAfterLast('/') else if (scrolled) vm.name else "",
                subtitle = if (inFolder) vm.name else if (scrolled) vm.owner else null,
                onSubtitleClick = if (scrolled && !inFolder) ({ actions.user(vm.owner) }) else null,
                onBack = { if (inFolder) vm.up() else actions.back() },
                actions = {
                    IconButton(onClick = { actions.find(vm.owner, vm.name, ref) }) { Icon(Icons.Default.Search, "Find in repository") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        // Bookmark and Download ZIP are about the whole repository, so they stay out of folders.
                        if (!inFolder) {
                            val saved = bookmarks.any { it.equals(fullName, ignoreCase = true) }
                            DropdownMenuItem(
                                text = { Text(if (saved) "Remove bookmark" else "Bookmark") },
                                leadingIcon = {
                                    Icon(androidx.compose.ui.res.painterResource(if (saved) com.gitplay.app.ui.components.Ic.Bookmark else com.gitplay.app.ui.components.Ic.BookmarkOutline), null)
                                },
                                onClick = {
                                    menu = false
                                    val on = prefs.toggleBookmark(fullName)
                                    android.widget.Toast.makeText(context, if (on) "Bookmarked ${vm.name}" else "Removed ${vm.name} from bookmarks", android.widget.Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                        DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { menu = false; uriHandler.openUri(webUrl) })
                        DropdownMenuItem(text = { Text("Share link") }, onClick = { menu = false; shareText(context, webUrl) })
                        DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; copyText(context, "Repository link", webUrl) })
                        DropdownMenuItem(
                            text = { Text("Copy clone URL") },
                            onClick = { menu = false; copyText(context, "Clone URL", "$webUrl.git") },
                        )
                        if (com.gitplay.app.shortcuts.AppShortcuts.canPin(context)) {
                            DropdownMenuItem(
                                text = { Text("Add to home screen") },
                                onClick = { menu = false; com.gitplay.app.shortcuts.AppShortcuts.pinRepo(context, vm.owner, vm.name) },
                            )
                        }
                        DropdownMenuItem(text = { Text("View ${vm.owner}") }, onClick = { menu = false; actions.user(vm.owner) })
                        if (repo != null && !repo.canWrite && !repo.archived) {
                            DropdownMenuItem(text = { Text("Contribute a change") }, onClick = { menu = false; contribute = true })
                        }
                        if (repo?.canWrite != true) {
                            DropdownMenuItem(
                                text = { Text("Report repository") },
                                onClick = { menu = false; reportTarget = com.gitplay.app.ui.report.ReportTarget("repository", webUrl, vm.owner) },
                            )
                        }
                        if (repo != null) {
                            HorizontalDivider()
                            if (repo.canAdmin) {
                                DropdownMenuItem(text = { Text("Edit name, description, tags & URL") }, onClick = { menu = false; actions.repoSettings(vm.owner, vm.name) })
                            }
                            if (repo.canWrite && !repo.archived) {
                                DropdownMenuItem(text = { Text("Change license") }, onClick = { menu = false; licenseDialog = true })
                                DropdownMenuItem(text = { Text("Build artifacts") }, onClick = { menu = false; showArtifacts = true })
                            }
                            if (watching != null) {
                                DropdownMenuItem(
                                    text = { Text(if (watching == true) "Stop watching" else "Watch this repository") },
                                    onClick = { menu = false; vm.toggleWatch() },
                                )
                            }
                            if (!inFolder) {
                                DropdownMenuItem(
                                    text = { Text("Download ZIP") },
                                    onClick = {
                                        menu = false
                                        download(vm.owner, vm.name, vm.currentRef() ?: repo.defaultBranch)
                                    },
                                )
                            }
                            if (repo.canWrite && !repo.archived) {
                                if (inFolder) {
                                    DropdownMenuItem(text = { Text("Rename folder") }, onClick = { menu = false; renameFolder = true })
                                }
                                DropdownMenuItem(
                                    text = { Text("New file") },
                                    onClick = { menu = false; actions.editor(vm.owner, vm.name, "", vm.currentRef(), "") },
                                )
                                DropdownMenuItem(
                                    text = { Text("Upload files") },
                                    onClick = { menu = false; actions.upload(vm.owner, vm.name, vm.currentRef(), "") },
                                )
                                DropdownMenuItem(text = { Text("New branch") }, onClick = { menu = false; newBranch = true })
                                DropdownMenuItem(
                                    text = { Text("New pull request") },
                                    onClick = { menu = false; actions.newPull(vm.owner, vm.name, vm.currentRef()?.takeIf { it != repo.defaultBranch }) },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            val writable = repo != null && repo.canWrite && !repo.archived
            when {
                tab == RepoTab.ISSUES && repo?.hasIssues != false && repo != null -> ExtendedFloatingActionButton(
                    onClick = { newIssue = true },
                    icon = { Icon(painterResource(Ic.Add), null) },
                    text = { Text("New issue") },
                )
                tab == RepoTab.CODE && writable -> Box {
                    ExtendedFloatingActionButton(
                        onClick = { addMenu = true },
                        icon = { Icon(Icons.Default.Add, null) },
                        text = { Text("Add file") },
                    )
                    DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Create new file") },
                            onClick = { addMenu = false; actions.editor(vm.owner, vm.name, "", vm.currentRef(), vm.path.value) },
                        )
                        DropdownMenuItem(
                            text = { Text("Upload files") },
                            onClick = { addMenu = false; actions.upload(vm.owner, vm.name, vm.currentRef(), vm.path.value) },
                        )
                    }
                }
                tab == RepoTab.PULLS && writable -> ExtendedFloatingActionButton(
                    onClick = { actions.newPull(vm.owner, vm.name, vm.currentRef()?.takeIf { it != repo?.defaultBranch }) },
                    icon = { Icon(painterResource(Ic.Pull), null) },
                    text = { Text("New pull request") },
                )
                tab == RepoTab.PULLS && repo != null && !repo.canWrite && !repo.archived -> ExtendedFloatingActionButton(
                    onClick = { contribute = true },
                    icon = { Icon(painterResource(Ic.Pull), null) },
                    text = { Text("Contribute") },
                )
                tab == RepoTab.RELEASES && writable -> ExtendedFloatingActionButton(
                    onClick = { newRelease = true },
                    icon = { Icon(painterResource(Ic.Tag), null) },
                    text = { Text("New release") },
                )
                tab == RepoTab.ACTIONS && writable -> ExtendedFloatingActionButton(
                    onClick = { runWorkflow = true },
                    icon = { Icon(painterResource(Ic.Play), null) },
                    text = { Text("Run workflow") },
                )
                else -> Unit
            }
        },
    ) { padding ->
        when (val s = info) {
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening repository…")
            is UiState.Error -> ErrorState(s.message, vm::loadInfo, Modifier.padding(padding))
            is UiState.Success -> {
                val r = s.data
                LazyColumn(Modifier.padding(padding), state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (!inFolder) {
                        item(key = "header") { RepoHeader(r, vm, starred, starDelta, actions, onFork = { confirmFork = true }) }
                        if (activeRuns > 0) {
                            item(key = "running") {
                                androidx.compose.material3.AssistChip(
                                    onClick = { tabIndex = RepoTab.ACTIONS.ordinal },
                                    label = { Text(if (activeRuns == 1) "1 workflow running" else "$activeRuns workflows running") },
                                    leadingIcon = { androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp) },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                        stickyHeader(key = "tabs") {
                            PillTabs(RepoTab.entries.map { it.label }, tabIndex) { i ->
                                tabIndex = i
                                if (scrolled) scope.launch { list.scrollToItem(if (activeRuns > 0) 2 else 1) }
                            }
                        }
                    }
                    when (tab) {
                        RepoTab.CODE -> {
                            codeTab(vm, r, actions, onNewBranch = { newBranch = true })
                            readmeTab(vm)
                        }
                        RepoTab.ISSUES -> threadsTab(vm, r, pulls = false, actions = actions)
                        RepoTab.PULLS -> threadsTab(vm, r, pulls = true, actions = actions)
                        RepoTab.COMMITS -> commitsTab(vm, actions)
                        RepoTab.RELEASES -> releasesTab(vm, canWrite = r.canWrite)
                        RepoTab.ACTIONS -> actionsTab(vm, actions, watch, canWrite = r.canWrite && !r.archived)
                    }
                }
            }
        }
    }

    if (newIssue) {
        NewIssueSheet(
            creating = creating,
            onDismiss = { newIssue = false },
            onCreate = { title, body -> vm.createIssue(title, body) { newIssue = false } },
        )
    }
    val current = vm.currentRef() ?: vm.defaultBranch()
    if (newBranch) NewBranchSheet(vm, branchNames, current) { newBranch = false }
    if (renameFolder && inFolder) RenameFolderSheet(vm, path) { renameFolder = false }
    if (newRelease) ReleaseSheet(vm) { newRelease = false }
    if (runWorkflow) RunWorkflowSheet(vm, branchNames, current) { runWorkflow = false }
    if (customLicense) {
        com.gitplay.app.ui.edit.CustomLicensePage(
            initial = "",
            note = "Committed to ${vm.defaultBranch()} as the repository’s license file.",
            confirmLabel = "Commit",
            onDismiss = { customLicense = false },
            onSave = { customLicense = false; vm.setCustomLicense(it) },
        )
    }
    if (showArtifacts) ArtifactsDialog(vm) { showArtifacts = false }
    if (licenseDialog) {
        val currentKey = (info as? UiState.Success)?.data?.license?.key.orEmpty()
        var pick by remember { mutableStateOf(currentKey) }
        AlertDialog(
            onDismissRequest = { licenseDialog = false },
            title = { Text("License") },
            text = {
                Column {
                    Text(
                        "Saved as a LICENSE file on ${vm.defaultBranch()}, using GitHub’s template.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Column(Modifier.heightIn(max = 340.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        com.gitplay.app.ui.edit.LICENSES.forEach { key ->
                            Row(
                                Modifier.fillMaxWidth().clickable { if (key == "custom") { licenseDialog = false; customLicense = true } else pick = key }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = pick == key, onClick = { if (key == "custom") { licenseDialog = false; customLicense = true } else pick = key })
                                Text(
                                    if (key.isEmpty()) "None (remove license file)" else com.gitplay.app.ui.edit.licenseLabel(key),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pick != currentKey && !(pick.isEmpty() && currentKey.isEmpty()),
                    onClick = { licenseDialog = false; vm.changeLicense(pick.ifEmpty { null }) },
                ) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { licenseDialog = false }) { Text("Cancel") } },
        )
    }
    if (contribute) {
        ContributeDialog(vm, onClose = { contribute = false }, onReady = { f -> contribute = false; actions.repo(f.owner.login, f.name) })
    }
    if (confirmFork) {
        AlertDialog(
            onDismissRequest = { confirmFork = false },
            title = { Text("Fork ${vm.owner}/${vm.name}?") },
            text = { Text("This creates your own copy of the repository. It can take a few seconds to appear.") },
            confirmButton = {
                TextButton(onClick = { confirmFork = false; vm.fork { f -> actions.repo(f.owner.login, f.name) } }) { Text("Fork") }
            },
            dismissButton = { TextButton(onClick = { confirmFork = false }) { Text("Cancel") } },
        )
    }
}

// ---------- Header ----------

@Composable
private fun RepoHeader(repo: GhRepo, vm: RepoDetailViewModel, starred: Boolean?, starDelta: Int, actions: Actions, onFork: () -> Unit) {
    val languages by vm.languages.collectAsStateWithLifecycle()
    val contributors by vm.contributors.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    var expanded by rememberSaveable { mutableStateOf(false) }
    var clipped by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The owner's picture opens the owner's profile; the picture itself can be viewed and saved from there.
            Avatar(
                repo.owner.avatarUrl, 44.dp,
                Modifier.clickable { actions.user(repo.owner.login) },
                shape = MaterialTheme.shapes.medium,
                openable = false,
            )
            Column(Modifier.weight(1f)) {
                Text(repo.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        repo.owner.login,
                        Modifier.weight(1f, fill = false).clickable { actions.user(repo.owner.login) },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    VisibilityBadge(repo.isPrivate)
                    if (repo.fork) ForkTag()
                    if (repo.archived) ArchivedTag()
                }
            }
        }
        if (!repo.description.isNullOrBlank()) {
            Column(Modifier.clickable(enabled = clipped || expanded) { expanded = !expanded }) {
                Text(
                    repo.description, style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
                )
                if (clipped || expanded) Text(if (expanded) "Less" else "More", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (repo.topics.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repo.topics.forEach { TopicPill(it) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isStarred = starred == true
            val content: @Composable RowScope.() -> Unit = {
                if (isStarred) Icon(Icons.Default.Star, null, Modifier.size(18.dp))
                else Icon(painterResource(Ic.StarOutline), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isStarred) "Starred" else "Star")
            }
            if (isStarred) {
                FilledTonalButton(onClick = vm::toggleStar, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f), content = content)
            } else {
                Button(onClick = vm::toggleStar, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), enabled = starred != null, modifier = Modifier.weight(1f), content = content)
            }
            val isOwner by vm.isOwner.collectAsStateWithLifecycle()
            if (!isOwner) {
                OutlinedButton(onClick = onFork, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Icon(painterResource(Ic.Fork), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fork", maxLines = 1)
                }
            } else {
                // Your own repository can't be forked, but Star keeps the same size and place as everywhere else.
                Spacer(Modifier.weight(1f))
            }
        }
        IconStatStrip(
            listOf(
                Triple(rememberVectorPainter(Icons.Default.Star), compactCount(repo.stars + starDelta), "Stars"),
                Triple(painterResource(Ic.Fork), compactCount(repo.forks), "Forks"),
                Triple(painterResource(Ic.Issue), compactCount(repo.openIssues), "Open issues"),
                Triple(painterResource(Ic.Eye), compactCount(repo.watchers), "Watching"),
            ),
        )
        (languages as? UiState.Success)?.data?.let { CompactLanguages(it.toList()) }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            repo.license?.name?.let { MetaLine(Ic.Book, it) }
            repo.homepage?.takeIf { it.isNotBlank() }?.let { site ->
                val url = if (site.startsWith("http")) site else "https://$site"
                MetaLine(Ic.Link, site.removePrefix("https://").removeSuffix("/"), MaterialTheme.colorScheme.primary, Modifier.clickable { uriHandler.openUri(url) })
            }
            val updated = relativeTime(repo.lastActivity)
            if (updated.isNotEmpty()) MetaLine(Ic.History, "Updated $updated · ${formatSize(repo.size * 1024)}")
        }
        ContributorsRow(contributors, actions.user)
    }
}

@Composable
private fun MetaLine(icon: Int, text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Code ----------

private fun LazyListScope.codeTab(vm: RepoDetailViewModel, repo: GhRepo, actions: Actions, onNewBranch: () -> Unit) {
    item(key = "code-toolbar") { CodeToolbar(vm, repo, onNewBranch) }
    item(key = "code-list") {
        val contents by vm.contents.collectAsStateWithLifecycle()
        val path by vm.path.collectAsStateWithLifecycle()
        when (val c = contents) {
            UiState.Loading -> SkeletonList(rows = 4)
            is UiState.Error -> ErrorState(c.message, vm::reloadContents)
            is UiState.Success -> Column {
                if (path.isNotEmpty()) FileRow("..", isDir = true, size = null) { vm.up() }
                if (c.data.isEmpty() && path.isEmpty()) {
                    MessageState(painterResource(Ic.Folder), "Empty repository", "There’s nothing here yet.")
                }
                c.data.forEach { item: GhContent ->
                    FileRow(item.name, isDir = item.type == "dir", size = if (item.type == "file") item.size else null) {
                        if (item.type == "dir") vm.open(item.path)
                        else if (item.type == "file") actions.file(vm.owner, vm.name, item.path, vm.currentRef())
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeToolbar(vm: RepoDetailViewModel, repo: GhRepo, onNewBranch: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    val branches by vm.branches.collectAsStateWithLifecycle()
    val ref by vm.ref.collectAsStateWithLifecycle()
    val path by vm.path.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val current = ref ?: repo.defaultBranch

    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            AssistChip(
                onClick = { open = true },
                label = { Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp)) },
                leadingIcon = { Icon(painterResource(Ic.Fork), null, Modifier.size(16.dp)) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                when (val b = branches) {
                    UiState.Loading -> DropdownMenuItem(text = { Text("Loading…") }, onClick = {})
                    is UiState.Error -> DropdownMenuItem(text = { Text("Retry") }, onClick = { vm.loadBranches() })
                    is UiState.Success -> b.data.forEach { branch ->
                        DropdownMenuItem(
                            text = { Text(branch.name) },
                            leadingIcon = { if (branch.name == current) Icon(Icons.Default.Check, null) },
                            onClick = { open = false; vm.selectBranch(branch.name) },
                        )
                    }
                }
                if (repo.canWrite && !repo.archived) {
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("New branch…") }, onClick = { open = false; onNewBranch() })
                    val deletable = (branches as? UiState.Success)?.data?.firstOrNull { it.name == current }?.isProtected == false && current != repo.defaultBranch
                    if (deletable) {
                        DropdownMenuItem(text = { Text("Delete “$current”") }, onClick = { open = false; confirmDelete = true })
                    }
                }
            }
        }
        Mono(if (path.isEmpty()) "/" else "/$path", Modifier.weight(1f))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete branch “$current”?") },
            text = { Text("Commits that only exist on this branch can become hard to recover. Open pull requests from it are closed.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteBranch(current) }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FileRow(name: String, isDir: Boolean, size: Long?, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = ScreenPadding, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FileTypeIcon(name, isDir)
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (size != null) Text(formatSize(size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RowDivider()
    }
}

// ---------- README ----------

private fun LazyListScope.readmeTab(vm: RepoDetailViewModel) {
    item(key = "readme") {
        val readme by vm.readme.collectAsStateWithLifecycle()
        val path by vm.path.collectAsStateWithLifecycle()
        // Like GitHub: the repository README sits under the root file list.
        if (path.isNotEmpty()) return@item
        when (val r = readme) {
            UiState.Loading -> SkeletonList(rows = 3)
            is UiState.Error -> ErrorState(r.message, vm::loadReadme)
            is UiState.Success -> if (r.data == null) {
                MessageState(painterResource(Ic.Book), "No README", "This repository doesn’t have a README yet.")
            } else {
                androidx.compose.foundation.layout.Column {
                androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 12.dp))
                Text("README.md", Modifier.padding(start = ScreenPadding, top = 12.dp), style = MaterialTheme.typography.titleSmall)
                ReadmeWebView(r.data, vm.owner, vm.name, vm.currentRef() ?: "HEAD")
                }
            }
        }
    }
}

// ---------- Issues & pull requests ----------

private fun LazyListScope.threadsTab(vm: RepoDetailViewModel, repo: GhRepo, pulls: Boolean, actions: Actions) {
    item(key = if (pulls) "pulls" else "issues") {
        val open by (if (pulls) vm.pullOpen else vm.issueOpen).collectAsStateWithLifecycle()
        val state by (if (pulls) vm.pulls else vm.issues).state.collectAsStateWithLifecycle()
        val pager = if (pulls) vm.pulls else vm.issues
        Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = open,
                    onClick = { if (pulls) vm.setPullOpen(true) else vm.setIssueOpen(true) },
                    label = { Text("Open") },
                )
                FilterChip(
                    selected = !open,
                    onClick = { if (pulls) vm.setPullOpen(false) else vm.setIssueOpen(false) },
                    label = { Text("Closed") },
                )
                state.total?.let {
                    Text("$it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                !pulls && !repo.hasIssues -> MessageState(painterResource(Ic.Issue), "Issues are off", "The owner has disabled issues for this repository.")
                state.loading || !state.loaded -> SkeletonList(rows = 3, modifier = Modifier.padding(horizontal = 0.dp))
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), pager::refresh)
                state.items.isEmpty() -> MessageState(
                    painterResource(if (pulls) Ic.Pull else Ic.Issue),
                    "Nothing ${if (open) "open" else "closed"}",
                    if (pulls) "No ${if (open) "open" else "closed"} pull requests." else "No ${if (open) "open" else "closed"} issues.",
                )
                else -> {
                    state.items.forEach { issue ->
                        ThreadRow(issue, onClick = { actions.thread(vm.owner, vm.name, issue.number) })
                    }
                    if (state.error != null) {
                        Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = pager::loadMore) { Text("Try again") }
                    } else if (!state.endReached) {
                        LaunchedEffect(state.items.size) { pager.loadMore() }
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewIssueSheet(creating: Boolean, onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New issue", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Title") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                label = { Text("Description (Markdown)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Button(
                onClick = { onCreate(title, body) },
                enabled = title.isNotBlank() && !creating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (creating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create issue")
            }
        }
    }
}

/** Four numbers, each with an icon instead of a word, so nothing is ever cut off. Long-press or TalkBack reads the name. */
@Composable
private fun IconStatStrip(items: List<Triple<androidx.compose.ui.graphics.painter.Painter, String, String>>) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().liquidGlass(shape, 18.dp, rememberAmbient(), depth = 12.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, (icon, value, label) ->
            if (i > 0) Box(Modifier.width(1.dp).height(18.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
            Row(
                Modifier.weight(1f).heightIn(min = 40.dp).semantics(mergeDescendants = true) { contentDescription = "$value $label" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(5.dp))
                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}
