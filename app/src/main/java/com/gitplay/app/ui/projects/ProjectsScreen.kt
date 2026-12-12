@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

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

private enum class StateFilter(val label: String) { OPEN("Open"), CLOSED("Closed"), ALL("All") }

/** Every project you can reach: your own first, then one section per organization. */
@Composable
fun ProjectsScreen(vm: ProjectsViewModel, actions: Actions, onSignInAgain: () -> Unit = {}) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(StateFilter.OPEN) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val overview = ui.overview
    val login = overview?.login.orEmpty()
    // What GitHub reported beats the token's look: no permission list at all means a GitHub App sign-in.
    val kind = when {
        ui.probed && ui.scopes != null -> SignInKind.OAUTH
        ui.probed -> SignInKind.GITHUB_APP
        else -> vm.signIn
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                "Projects", onBack = actions.back,
                subtitle = overview?.takeIf { it.total > 0 }?.let { plural(it.total, "project") } ?: "Boards for planning work",
                actions = {
                    if (overview != null) IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "New project") }
                },
            )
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
                    val q = query.trim()
                    val groups = remember(overview, q, filter) {
                        overview.groups.map { g ->
                            g.copy(projects = g.projects.filter { p ->
                                (filter == StateFilter.ALL || (filter == StateFilter.OPEN) == !p.closed) &&
                                    (q.isEmpty() || p.title.contains(q, true) || (p.description?.contains(q, true) == true))
                            })
                        }.filter { it.projects.isNotEmpty() }
                    }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                        item { SearchField(query, { query = it }, "Search projects") }
                        item {
                            Row(
                                Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StateFilter.entries.forEach { f ->
                                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                                }
                            }
                        }
                        if (groups.isEmpty()) {
                            item {
                                Text(
                                    "Nothing matches.", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(ScreenPadding),
                                )
                            }
                        }
                        groups.forEach { group ->
                            item(key = "h-${group.login}") { OwnerHeader(group) }
                            items(group.projects, key = { it.id }) { project ->
                                ProjectCard(project) { actions.project(project.id) }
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
private fun ProjectCard(project: ProjectSummary, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val (tile, _) = Tiles[Math.floorMod(project.number, Tiles.size)]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 5.dp)
            .liquidGlass(shape, 22.dp, rememberAmbient(), depth = 14.dp)
            .clip(shape).clickable(onClick = onClick).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(tile),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(Ic.Project), null, Modifier.size(24.dp), tint = Color.White) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    project.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (project.closed) Tag("Closed")
            }
            project.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                InfoChip(Ic.Issue, plural(project.itemCount, "item"))
                if (!project.isPublic) InfoChip(Ic.Pin, "Private")
                project.updatedAt?.let { InfoChip(Ic.History, relativeTime(it)) }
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
