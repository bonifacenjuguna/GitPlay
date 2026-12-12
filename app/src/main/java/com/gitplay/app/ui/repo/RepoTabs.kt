@file:OptIn(ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.PageState
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.StatusColors
import com.gitplay.app.notify.isFinished
import com.gitplay.app.ui.notify.WatchController

/** Footer used by the tabs that render inside the repository's single LazyColumn. */
@Composable
private fun InlineFooter(state: PageState<*>, onMore: () -> Unit) {
    if (state.items.isEmpty()) return
    if (state.error != null) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onMore) { Text("Try again") }
        }
    } else if (!state.endReached) {
        LaunchedEffect(state.items.size) { onMore() }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        }
    }
}

// ---------- Commits ----------

fun LazyListScope.commitsTab(vm: RepoDetailViewModel, actions: Actions) {
    item(key = "commits") {
        val state by vm.commits.state.collectAsStateWithLifecycle()
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp)) {
            when {
                state.loading || !state.loaded -> SkeletonList(rows = 4)
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.commits::refresh)
                state.items.isEmpty() -> MessageState(painterResource(Ic.History), "No commits", "This branch has no commits yet.")
                else -> {
                    state.items.forEach { c -> CommitRow(c, onClick = { actions.commit(vm.owner, vm.name, c.sha) }) }
                    InlineFooter(state, vm.commits::loadMore)
                }
            }
        }
    }
}

// ---------- Releases ----------

fun LazyListScope.releasesTab(vm: RepoDetailViewModel, canWrite: Boolean = false) {
    item(key = "releases") {
        val state by vm.releases.state.collectAsStateWithLifecycle()
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp)) {
            when {
                state.loading || !state.loaded -> SkeletonList(rows = 3, modifier = Modifier.padding(horizontal = 0.dp))
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.releases::refresh)
                state.items.isEmpty() -> MessageState(painterResource(Ic.Tag), "No releases", "This repository hasn’t published a release.")
                else -> {
                    state.items.forEach { r ->
                        ReleaseCard(
                            r, "https://raw.githubusercontent.com/${vm.owner}/${vm.name}/HEAD/",
                            onDelete = if (canWrite) ({ vm.deleteRelease(r) }) else null,
                            owner = vm.owner, repo = vm.name,
                        )
                    }
                    InlineFooter(state, vm.releases::loadMore)
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: GhRelease, rawBase: String, onDelete: (() -> Unit)? = null, owner: String, repo: String) {
    var confirmDelete by remember(release.id) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    var expanded by remember(release.id) { mutableStateOf(false) }
    val body = release.body.orEmpty().trim()
    val long = body.length > 500
    Surface(shape = androidx.compose.ui.graphics.RectangleShape, color = Color.Transparent, modifier = Modifier.fillMaxWidth().rowRule()) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(Ic.Tag), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    release.name?.takeIf { it.isNotBlank() } ?: release.tagName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (release.prerelease) Tag("PRE-RELEASE")
                if (release.draft) Tag("DRAFT")
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Mono(release.tagName)
                Text(
                    relativeTime(release.publishedAt ?: release.createdAt) + (release.author?.login?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (body.isNotEmpty()) {
                MarkdownText(if (long && !expanded) body.take(500).trimEnd() + "…" else body, rawBase = rawBase)
                if (long) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show more") }
            }
            if (release.assets.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                release.assets.forEach { asset ->
                    Row(
                        Modifier.fillMaxWidth().clickable { uriHandler.openUri(asset.url) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(painterResource(Ic.Download), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(asset.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatSize(asset.size)} · ${compactCount(asset.downloadCount)} downloads",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (onDelete != null) DeleteAssetButton(owner, repo, asset)
                    }
                }
            }
            // onDelete is only passed to people who can write to the repository.
            if (onDelete != null) ReleaseUploadSection(owner, repo, release)
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this release?") },
            text = { Text("The release and its notes are removed. The git tag stays.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

// ---------- Actions ----------

fun LazyListScope.actionsTab(vm: RepoDetailViewModel, actions: Actions, watch: WatchController) {
    item(key = "runs") {
        val state by vm.runs.state.collectAsStateWithLifecycle()
        val watched by watch.prefs.watchedRuns.collectAsStateWithLifecycle()
        val repoToggles by watch.prefs.notifyRepos.collectAsStateWithLifecycle()
        val masterOn by watch.prefs.notificationsEnabled.collectAsStateWithLifecycle()
        val watchedIds = remember(watched) { watched.mapTo(HashSet()) { it.runId } }
        val scope by watch.prefs.repoScope.collectAsStateWithLifecycle()
        val muted by watch.prefs.mutedRepos.collectAsStateWithLifecycle()
        // Recomputed whenever the toggles, the scope or the mute list change.
        val repoOn = remember(repoToggles, scope, muted) { watch.prefs.notifiesRepo(vm.owner, vm.name) }
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp)) {
            NotifyRepoRow(
                on = repoOn && masterOn,
                masterOn = masterOn,
                onChange = { on -> watch.setRepo(vm.owner, vm.name, on, state.items) },
            )
            when {
                state.loading || !state.loaded -> SkeletonList(rows = 4, modifier = Modifier.padding(horizontal = 0.dp))
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.runs::refresh)
                state.items.isEmpty() -> MessageState(painterResource(Ic.Play), "No workflow runs", "GitHub Actions hasn’t run in this repository.")
                else -> {
                    state.items.forEach { run ->
                        RunRow(
                            run = run,
                            watched = run.id in watchedIds,
                            masterOn = masterOn,
                            onToggleWatch = { watch.toggleRun(vm.owner, vm.name, run) },
                            onOpen = { actions.run(vm.owner, vm.name, run.id) },
                        )
                    }
                    InlineFooter(state, vm.runs::loadMore)
                }
            }
        }
    }
}

/** "Notify me for this repo": one flat row above the first run, same ruled style as the rows below it. */
@Composable
private fun NotifyRepoRow(on: Boolean, masterOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowRule()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (on) Ic.BellFilled else Ic.BellOutline),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Notify me for this repo", style = MaterialTheme.typography.titleSmall)
            Text(
                when {
                    !masterOn -> "Workflow notifications are off in Settings"
                    on -> "Every new run is watched automatically"
                    else -> "Get a notification when any run here finishes"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

internal fun runColor(run: GhRun): Color = when {
    run.status != "completed" -> StatusColors.Pending
    run.conclusion == "success" -> StatusColors.Open
    run.conclusion == "failure" || run.conclusion == "timed_out" || run.conclusion == "startup_failure" -> StatusColors.Closed
    else -> StatusColors.Draft
}

internal fun runLabel(run: GhRun): String = when {
    run.status == "in_progress" -> "Running"
    run.status != "completed" -> "Queued"
    else -> (run.conclusion ?: "done").replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun RunRow(
    run: GhRun,
    watched: Boolean,
    masterOn: Boolean,
    onToggleWatch: () -> Unit,
    onOpen: () -> Unit,
) {
    val color = runColor(run)
    val unfinished = !run.isFinished
    Surface(
        onClick = onOpen,
        shape = androidx.compose.ui.graphics.RectangleShape,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().rowRule(),
    ) {
        // The bell is 48dp tall, so rows that carry one need a little less padding to keep the list's rhythm.
        Row(
            Modifier.padding(vertical = if (unfinished) 10.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Ic.Play), null, Modifier.size(22.dp), tint = color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    run.displayTitle?.takeIf { it.isNotBlank() } ?: run.name.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        if (unfinished) runLabel(run) else null, // the bell takes the status label's place, so say it here
                        run.name?.let { "$it #${run.runNumber}" },
                        run.headBranch,
                        run.event.ifBlank { null },
                        relativeTime(run.createdAt).ifBlank { null },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (unfinished) {
                IconButton(onClick = onToggleWatch) { // IconButton is a 48dp target
                    Icon(
                        painterResource(if (watched) Ic.BellFilled else Ic.BellOutline),
                        contentDescription = if (watched) "Stop watching" else "Watch this run",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.alpha(if (masterOn) 1f else 0.5f),
                    )
                }
            } else {
                Text(runLabel(run), style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}
