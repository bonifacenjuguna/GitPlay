@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.ProjectOwnerGroup
import com.gitplay.app.data.ProjectSummary
import com.gitplay.app.data.SignInKind
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.ProjectsUi
import com.gitplay.app.ui.ProjectsViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.InfoChip
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.components.rememberAmbient
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gitplay.app.data.ProjectSort
import com.gitplay.app.data.ProjectState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.countProjects
import com.gitplay.app.data.filterProjects
import com.gitplay.app.data.orderProjects
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import kotlinx.coroutines.launch


/** One block of the list: an owner's projects, or the whole list when it is not grouped by owner. */
private class Section(val group: ProjectOwnerGroup?, val projects: List<ProjectSummary>)

/** Every project you can reach: your own first, then one section per organization. Hold a board to select it. */
@Composable
fun ProjectsScreen(vm: ProjectsViewModel, prefs: UserPrefs, actions: Actions, onSignInAgain: () -> Unit = {}) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val pinnedIds by prefs.pinnedProjects.collectAsStateWithLifecycle()
    val sort by prefs.projectSort.collectAsStateWithLifecycle()
    val byOwner by prefs.projectsByOwner.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val selection = rememberSelection()
    var query by rememberSaveable { mutableStateOf("") }
    var state by rememberSaveable { mutableStateOf(ProjectState.OPEN) }
    var privateOnly by rememberSaveable { mutableStateOf(false) }
    var pinnedOnly by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<List<ProjectSummary>?>(null) }
    val overview = ui.overview
    val login = overview?.login.orEmpty()
    // What GitHub reported beats the token's look: no permission list at all means a GitHub App sign-in.
    val kind = when {
        ui.probed && ui.scopes != null -> SignInKind.OAUTH
        ui.probed -> SignInKind.GITHUB_APP
        else -> vm.signIn
    }

    val pinnedSet = remember(pinnedIds) { pinnedIds.toSet() }
    val everything = remember(overview) { overview?.groups?.flatMap { it.projects }.orEmpty() }
    val counts = remember(overview) { overview?.let(::countProjects) }
    val sections = remember(overview, query, state, privateOnly, pinnedOnly, sort, byOwner, pinnedSet) {
        if (overview == null) emptyList<Section>()
        else if (byOwner) {
            overview.groups.map { g ->
                Section(g, orderProjects(filterProjects(g.projects, state, query, privateOnly, pinnedOnly, pinnedSet), sort, pinnedSet))
            }.filter { it.projects.isNotEmpty() }
        } else {
            val flat = orderProjects(filterProjects(everything, state, query, privateOnly, pinnedOnly, pinnedSet), sort, pinnedSet)
            if (flat.isEmpty()) emptyList<Section>() else listOf(Section(null, flat))
        }
    }
    val visible = remember(sections) { sections.flatMap { it.projects } }
    val picked = everything.filter { selection.has(it.id) }
    LaunchedEffect(everything) { selection.retain(everything.map { it.id }) }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun say(message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = actionLabel)
            if (result == SnackbarResult.ActionPerformed) action?.invoke()
        }
    }
    LaunchedEffect(Unit) { vm.messages.collect { say(it) } }

    fun share(list: List<ProjectSummary>) {
        val text = list.map { it.url }.filter { it.isNotBlank() }.joinToString("\n")
        if (text.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, "Share projects").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    confirmDelete?.let { doomed ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (doomed.size == 1) "Delete this project?" else "Delete ${doomed.size} projects?") },
            text = {
                Text(
                    (if (doomed.size == 1) "“${doomed.first().title}” will be deleted from GitHub" else "These boards will be deleted from GitHub") +
                        ". Issues and pull requests stay where they are, but notes that only live on a board are lost. " +
                        "This can’t be undone. Closing a project keeps it.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    selection.clear()
                    vm.delete(doomed.map { it.id })
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }

    if (settings) {
        ProjectsSettings(
            sort = sort,
            onSort = prefs::setProjectSort,
            byOwner = byOwner,
            onByOwner = prefs::setProjectsByOwner,
            pinnedCount = pinnedIds.size,
            onUnpinAll = { prefs.setProjectsPinned(pinnedIds, pin = false); pinnedOnly = false },
            onDismiss = { settings = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allSelected = selection.count == visible.size
                val allPinned = picked.isNotEmpty() && picked.all { it.id in pinnedSet }
                val allClosed = picked.isNotEmpty() && picked.all { it.closed }
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (allSelected) selection.clear() else selection.selectAll(visible.map { it.id }) },
                    allSelected = allSelected,
                ) {
                    IconButton(onClick = {
                        prefs.setProjectsPinned(picked.map { it.id }, pin = !allPinned)
                        say(if (allPinned) "Unpinned ${plural(picked.size, "project")}" else "Pinned ${plural(picked.size, "project")}")
                        selection.clear()
                    }) { Icon(painterResource(Ic.Pin), if (allPinned) "Unpin" else "Pin") }
                    IconButton(onClick = {
                        // Closing leaves already closed boards alone; reopening only happens when every pick is closed.
                        val closing = !allClosed
                        val targets = picked.filter { it.closed != closing }.map { it.id }
                        vm.setClosed(targets, closed = closing)
                        selection.clear()
                        say(
                            (if (closing) "Closed " else "Reopened ") + plural(targets.size, "project"),
                            "Undo",
                        ) { vm.setClosed(targets, closed = !closing) }
                    }) {
                        if (allClosed) Icon(Icons.Default.Refresh, "Reopen") else Icon(painterResource(Ic.CheckCircle), "Close")
                    }
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { confirmDelete = picked }) { Icon(Icons.Default.Delete, "Delete") }
                }
            } else {
                BackTopBar(
                    "Projects", onBack = actions.back,
                    subtitle = counts?.takeIf { it.open + it.closed > 0 }?.let {
                        if (it.closed == 0) "${it.open} open" else "${it.open} open · ${it.closed} closed"
                    } ?: (vm.owner?.let { "In $it" } ?: "Boards for planning work"),
                    actions = {
                        if (visible.isNotEmpty() || everything.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                ProjectSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; prefs.setProjectSort(s) },
                                    )
                                }
                            }
                        }
                        if (overview != null) IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "New project") }
                        if (everything.isNotEmpty()) {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Select") },
                                    leadingIcon = { Icon(painterResource(Ic.SelectAll), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; visible.firstOrNull()?.let { selection.start(it.id) } },
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(painterResource(Ic.Filter), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; settings = true },
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        GitPullToRefresh(isRefreshing = ui.refreshing, onRefresh = vm::refresh, modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                ui.loading -> SkeletonList(rows = 4)
                ui.denied && overview == null -> AccessCard(
                    ui = ui,
                    kind = kind,
                    onSignInAgain = onSignInAgain,
                    onOpenGitHub = {
                        uriHandler.openUri(
                            if (kind == SignInKind.GITHUB_APP) "https://github.com/settings/installations"
                            else "https://github.com/settings/connections/applications",
                        )
                    },
                )
                ui.error != null && overview == null -> ErrorState(ui.error.orEmpty(), vm::load)
                overview == null -> Unit
                overview.total == 0 -> Column(Modifier.fillMaxSize()) {
                    MessageState(
                        painterResource(Ic.Project), "No projects here yet",
                        if (overview.needsAccess) "GitHub is hiding some projects from this sign-in. See what’s needed below."
                        else "Create your first board to start planning work.",
                        actionLabel = "New project",
                        onAction = { creating = true },
                    )
                    if (overview.needsAccess) NeedsAccessNote(kind, Modifier.padding(horizontal = ScreenPadding))
                }
                else -> {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                        item { SearchField(query, { query = it }, "Search projects") }
                        item {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ProjectState.entries.forEach { f ->
                                    FilterChip(selected = state == f, onClick = { state = f }, label = { Text(f.label) })
                                }
                                if (pinnedIds.isNotEmpty()) {
                                    FilterChip(selected = pinnedOnly, onClick = { pinnedOnly = !pinnedOnly }, label = { Text("Pinned") })
                                }
                                if (everything.any { !it.isPublic }) {
                                    FilterChip(selected = privateOnly, onClick = { privateOnly = !privateOnly }, label = { Text("Private") })
                                }
                            }
                        }
                        if (sections.isEmpty()) {
                            item {
                                MessageState(
                                    painterResource(Ic.Filter), "Nothing matches", "No board fits this filter.",
                                    Modifier.fillMaxWidth().padding(top = 40.dp),
                                    actionLabel = "Show all",
                                    onAction = { state = ProjectState.ALL; privateOnly = false; pinnedOnly = false; query = "" },
                                )
                            }
                        }
                        sections.forEach { section ->
                            section.group?.let { group -> item(key = "h-${group.login}") { OwnerHeader(group) } }
                            items(section.projects, key = { it.id }) { project ->
                                ProjectCard(
                                    project = project,
                                    pinned = project.id in pinnedSet,
                                    showOwner = section.group == null,
                                    selecting = selection.active,
                                    selected = selection.has(project.id),
                                    onClick = { if (selection.active) selection.toggle(project.id) else actions.project(project.id) },
                                    onLongClick = { if (selection.active) selection.toggle(project.id) else selection.start(project.id) },
                                )
                            }
                        }
                        if (overview.needsAccess) item { NeedsAccessNote(kind, Modifier.padding(horizontal = ScreenPadding, vertical = 16.dp)) }
                    }
                }
            }
        }
    }

    if (creating) {
        NewProjectSheet(vm = vm, onDismiss = { creating = false }, onCreated = { id -> creating = false; actions.project(id) })
    }
}

@Composable
private fun OwnerHeader(group: ProjectOwnerGroup) {
    Row(
        Modifier.fillMaxWidth().padding(start = ScreenPadding, end = ScreenPadding, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(group.avatarUrl, 24.dp, openable = false)
        Text(group.login, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (group.isOrg) Tag("ORG")
    }
}

/** Soft colours for the tile, picked from the project number so every board keeps its own look. */
private val Tiles = listOf(
    Color(0xFF0969DA) to Color(0xFF54AEFF),
    Color(0xFF8250DF) to Color(0xFFC297FF),
    Color(0xFF1F883D) to Color(0xFF6FDD8B),
    Color(0xFFBC4C00) to Color(0xFFFFA657),
    Color(0xFFBF3989) to Color(0xFFFF80C8),
    Color(0xFF0E7C86) to Color(0xFF56D4DD),
)

@Composable
private fun ProjectCard(
    project: ProjectSummary,
    pinned: Boolean,
    showOwner: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(22.dp)
    val (tile, _) = Tiles[Math.floorMod(project.number, Tiles.size)]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 5.dp)
            .liquidGlass(shape, 22.dp, rememberAmbient(), depth = 14.dp)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() },
            )
            .then(if (selected) Modifier.background(scheme.primary.copy(alpha = 0.12f)) else Modifier)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (selecting) SelectMark(selected, Modifier.align(Alignment.CenterVertically))
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(if (project.closed) scheme.outline else tile),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(Ic.Project), null, Modifier.size(24.dp), tint = Color.White) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    project.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (pinned) Icon(painterResource(Ic.Pin), "Pinned", Modifier.size(14.dp), tint = scheme.primary)
                if (project.closed) Tag("Closed")
            }
            project.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showOwner) InfoChip(Ic.Org, project.ownerLogin)
                InfoChip(Ic.Issue, plural(project.itemCount, "item"))
                if (!project.isPublic) InfoChip(Ic.Lock, "Private")
                project.updatedAt?.let { InfoChip(Ic.History, relativeTime(it)) }
            }
        }
    }
}

@Composable
private fun ProjectsSettings(
    sort: ProjectSort,
    onSort: (ProjectSort) -> Unit,
    byOwner: Boolean,
    onByOwner: (Boolean) -> Unit,
    pinnedCount: Int,
    onUnpinAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Project settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
            )
            SettingsGroup(title = "Order") {
                row {
                    ChoiceBlock {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProjectSort.entries.forEach { s ->
                                FilterChip(selected = s == sort, onClick = { onSort(s) }, label = { Text(s.label) })
                            }
                        }
                    }
                }
            }
            SettingsGroup(title = "List") {
                row {
                    SwitchSetting(
                        "Group by owner",
                        if (byOwner) "On · you first, then each organization" else "Off · one list for every board",
                        byOwner,
                        onChange = onByOwner,
                    )
                }
                row {
                    SettingRow(
                        title = "Unpin all",
                        subtitle = if (pinnedCount == 0) "Nothing pinned" else plural(pinnedCount, "pinned project"),
                        enabled = pinnedCount > 0,
                        onClick = onUnpinAll,
                    )
                }
            }
        }
    }
}

/** Why a project may be missing, worded for the kind of sign-in this device actually has. */
@Composable
private fun NeedsAccessNote(kind: SignInKind, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().liquidGlass(shape, 20.dp, rememberAmbient(), depth = 12.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Some projects may be hidden", style = MaterialTheme.typography.titleSmall)
        Text(
            when (kind) {
                SignInKind.GITHUB_APP ->
                    "You’re signed in through a GitHub App. GitHub doesn’t let those open projects on a personal account. " +
                        "Organization projects show up once the app has Organization → Projects access."
                SignInKind.OAUTH ->
                    "This sign-in is missing the “project” permission. Sign out, sign in again and approve it."
                SignInKind.UNKNOWN ->
                    "Personal projects need a sign-in that includes the “project” permission (an OAuth sign-in). " +
                        "A GitHub App can only see organization projects, and only when the app has Organization → Projects access."
            },
            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
        )
    }
}

/** Why Projects can't open, in plain steps: what is wrong, what to tap, and (below) what GitHub actually reported. */
@Composable
private fun AccessCard(ui: ProjectsUi, kind: SignInKind, onOpenGitHub: () -> Unit, onSignInAgain: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scopeList = remember(ui.scopes) { ui.scopes.orEmpty().split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() } }
    val hasProject = scopeList.any { it.equals("project", true) }
    val missingProject = kind == SignInKind.OAUTH && !hasProject

    val title: String
    val message: String
    val githubLabel: String
    when {
        kind == SignInKind.GITHUB_APP -> {
            title = "Personal projects can’t be opened here"
            message = "This sign-in comes from a GitHub App, and GitHub never lets those read projects on a personal account. " +
                "Sign in again with the OAuth App to fix it."
            githubLabel = "Open app permissions"
        }
        missingProject -> {
            title = "One permission is missing"
            message = "This sign-in doesn’t include “project”, so GitHub hides your boards. Sign in again and approve it on the GitHub screen."
            githubLabel = "Review permissions on GitHub"
        }
        kind == SignInKind.OAUTH -> {
            title = "GitHub still said no"
            message = "The “project” permission is there, so something else is blocking it. Usually an organization restricts OAuth apps: " +
                "its owner has to approve GitPlay in the organization’s third-party access settings."
            githubLabel = "Review app access on GitHub"
        }
        else -> {
            title = "Projects need one more permission"
            message = "GitHub only shares projects with sign-ins that include the “project” permission. Sign in again to grant it."
            githubLabel = "Review permissions on GitHub"
        }
    }
    val canSignInAgain = missingProject || kind != SignInKind.OAUTH
    val heroShape = RoundedCornerShape(28.dp)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. What is wrong, and the one thing to tap.
        Column(
            Modifier.fillMaxWidth().liquidGlass(heroShape, 28.dp, rememberAmbient(), depth = 14.dp).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(scheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(Ic.Project), null, Modifier.size(28.dp), tint = scheme.onSurface) }
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.size(4.dp))
            if (canSignInAgain) {
                Button(onClick = onSignInAgain, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Sign in again") }
                OutlinedButton(onClick = onOpenGitHub, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(githubLabel) }
            } else {
                Button(onClick = onOpenGitHub, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(githubLabel) }
            }
        }

        // 2. What this sign-in can do, with the missing one called out.
        if (ui.probed) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainer).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(Ic.Shield), null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                    Text("This sign-in", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Tag(if (kind == SignInKind.GITHUB_APP) "GitHub App" else "OAuth App")
                }
                if (kind == SignInKind.GITHUB_APP) {
                    Text("GitHub reports no permission list for it.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        scopeList.forEach { PermissionPill(it, ok = true) }
                        if (!hasProject) PermissionPill("project", ok = false)
                    }
                }
            }
        }

        // 3. GitHub's own words, tucked away until wanted.
        ui.detail?.let { detail ->
            var open by rememberSaveable { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainer)
                    .clickable { open = !open }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("What GitHub said", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(if (open) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
                if (open) Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.size(24.dp))
    }
}

/** One permission: neutral when the sign-in has it, red with a minus when it is missing. */
@Composable
private fun PermissionPill(name: String, ok: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Text(
        if (ok) name else "$name · missing",
        style = MaterialTheme.typography.labelLarge,
        color = if (ok) scheme.onSurface else scheme.onErrorContainer,
        modifier = Modifier.clip(CircleShape)
            .background(if (ok) scheme.surfaceContainerHighest else scheme.errorContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
