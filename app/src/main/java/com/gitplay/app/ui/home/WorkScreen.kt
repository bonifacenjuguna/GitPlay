@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.WorkKind
import com.gitplay.app.ui.WorkRole
import com.gitplay.app.ui.WorkViewModel
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MenuTopBar
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.ThreadRow
import com.gitplay.app.ui.components.pagerFooter

/** Opens an issue or pull request found through search (which only carries a repository URL). */
fun openThread(actions: Actions, issue: GhIssue, fallbackOwner: String? = null, fallbackName: String? = null) {
    val parts = issue.repoFullName?.split('/')
    val owner = parts?.getOrNull(0) ?: fallbackOwner
    val name = parts?.getOrNull(1) ?: fallbackName
    if (owner != null && name != null) actions.thread(owner, name, issue.number)
}

/** The signed-in user's issues and pull requests across every repository. */
@Composable
fun WorkScreen(vm: WorkViewModel, actions: Actions, onMenu: (() -> Unit)?) {
    val filters by vm.filters.collectAsStateWithLifecycle()
    val state by vm.items.state.collectAsStateWithLifecycle()
    val studio by vm.studio.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }
    val scopeOrg = (filters.scope as? com.gitplay.app.data.Space.Org)?.login

    Column(Modifier.fillMaxSize()) {
        MenuTopBar(title = "Work", onMenu = onMenu)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 40.dp) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) {
            val segments = WorkKind.entries.size + 1
            WorkKind.entries.forEachIndexed { index, kind ->
                SegmentedButton(
                    selected = !studio && filters.kind == kind,
                    onClick = { vm.showStudio(false); vm.setKind(kind) },
                    shape = SegmentedButtonDefaults.itemShape(index, segments),
                    label = { Text(kind.label, maxLines = 1) },
                )
            }
            SegmentedButton(
                selected = studio,
                onClick = { vm.showStudio(true) },
                shape = SegmentedButtonDefaults.itemShape(WorkKind.entries.size, segments),
                label = { Text("Studio", maxLines = 1) },
            )
        }
        }
        if (studio) {
            com.gitplay.app.ui.editor.StudioPane(actions, Modifier.weight(1f).fillMaxWidth())
            return@Column
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 40.dp) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val roles = WorkRole.entries.filter { it != WorkRole.REVIEW || filters.kind == WorkKind.PULLS }
            items(roles) { role ->
                FilterChip(selected = filters.role == role, onClick = { vm.setRole(role) }, label = { Text(role.label) })
            }
            item {
                FilterChip(selected = filters.open, onClick = { vm.setOpen(true) }, label = { Text("Open") })
            }
            item {
                FilterChip(selected = !filters.open, onClick = { vm.setOpen(false) }, label = { Text("Closed") })
            }
        }
        }
        GitPullToRefresh(isRefreshing = state.refreshing, onRefresh = vm.items::reload, modifier = Modifier.weight(1f)) {
            when {
                state.loading || (!state.loaded && state.error == null) -> SkeletonList()
                state.error != null && state.items.isEmpty() ->
                    ErrorState(state.error.orEmpty(), vm.items::refresh, Modifier.align(Alignment.Center))
                state.items.isEmpty() -> MessageState(
                    icon = painterResource(if (filters.kind == WorkKind.ISSUES) Ic.Issue else Ic.Pull),
                    title = if (scopeOrg != null) "Nothing here in $scopeOrg" else "All clear",
                    message = "No ${if (filters.open) "open" else "closed"} ${filters.kind.label.lowercase()} match “${filters.role.label}”" +
                        (if (scopeOrg != null) " in $scopeOrg." else "."),
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = navBarClearance()),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    state.total?.let { total ->
                        item(key = "count") {
                            Text(
                                "$total ${filters.kind.label.lowercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    items(state.items, key = { it.id }) { issue ->
                        Box(Modifier.animateItem()) { ThreadRow(issue, onClick = { openThread(actions, issue) }, showRepo = true) }
                    }
                    pagerFooter(state, onMore = vm.items::loadMore, onRetry = vm.items::loadMore)
                }
            }
        }
    }
}
