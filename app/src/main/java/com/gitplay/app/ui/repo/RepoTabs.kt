@file:OptIn(ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.PageState
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.StatusColors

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
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

fun LazyListScope.releasesTab(vm: RepoDetailViewModel) {
    item(key = "releases") {
        val state by vm.releases.state.collectAsStateWithLifecycle()
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                state.loading || !state.loaded -> SkeletonList(rows = 3)
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.releases::refresh)
                state.items.isEmpty() -> MessageState(painterResource(Ic.Tag), "No releases", "This repository hasn’t published a release.")
                else -> {
                    state.items.forEach { r -> ReleaseCard(r, "https://raw.githubusercontent.com/${vm.owner}/${vm.name}/HEAD/") }
                    InlineFooter(state, vm.releases::loadMore)
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: GhRelease, rawBase: String) {
    val uriHandler = LocalUriHandler.current
    var expanded by remember(release.id) { mutableStateOf(false) }
    val body = release.body.orEmpty().trim()
    val long = body.length > 500
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    }
                }
            }
        }
    }
}

// ---------- Actions ----------

fun LazyListScope.actionsTab(vm: RepoDetailViewModel) {
    item(key = "runs") {
        val state by vm.runs.state.collectAsStateWithLifecycle()
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                state.loading || !state.loaded -> SkeletonList(rows = 4)
                state.error != null && state.items.isEmpty() -> ErrorState(state.error.orEmpty(), vm.runs::refresh)
                state.items.isEmpty() -> MessageState(painterResource(Ic.Play), "No workflow runs", "GitHub Actions hasn’t run in this repository.")
                else -> {
                    state.items.forEach { run -> RunRow(run) }
                    InlineFooter(state, vm.runs::loadMore)
                }
            }
        }
    }
}

private fun runColor(run: GhRun): Color = when {
    run.status != "completed" -> StatusColors.Pending
    run.conclusion == "success" -> StatusColors.Open
    run.conclusion == "failure" || run.conclusion == "timed_out" || run.conclusion == "startup_failure" -> StatusColors.Closed
    else -> StatusColors.Draft
}

private fun runLabel(run: GhRun): String = when {
    run.status == "in_progress" -> "Running"
    run.status != "completed" -> "Queued"
    else -> (run.conclusion ?: "done").replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun RunRow(run: GhRun) {
    val uriHandler = LocalUriHandler.current
    val color = runColor(run)
    Surface(
        onClick = { if (run.htmlUrl.isNotBlank()) uriHandler.openUri(run.htmlUrl) },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
            Text(runLabel(run), style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}
