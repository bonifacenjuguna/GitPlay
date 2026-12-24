@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.RepoFilter
import com.gitplay.app.ui.RepoSort
import com.gitplay.app.ui.applyLibrary
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.components.AccessBanner
import com.gitplay.app.ui.components.EmptyRepositories
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MenuTopBar
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SkeletonList

private val ChipButtonPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)

/** All repositories the GitHub App can see, with search, type filter, language filter and sorting. */
@Composable
fun ReposScreen(vm: MainViewModel, actions: Actions, onMenu: (() -> Unit)?, onManageAccess: () -> Unit) {
    // The repositories of the current Space: all of yours in Personal, one organization's in an organization.
    val state by vm.spaceRepos.collectAsStateWithLifecycle()
    val space by vm.spaces.current.collectAsStateWithLifecycle()
    val orgName = (space as? com.gitplay.app.data.Space.Org)?.let { vm.spaces.displayLogin(it.login) }
    val access by vm.access.collectAsStateWithLifecycle()
    val filters by vm.library.collectAsStateWithLifecycle()
    val pinned by vm.prefs.pinned.collectAsStateWithLifecycle()
    val visible = remember(state.repos, filters, pinned) { state.repos.applyLibrary(filters, pinned) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var toTop by remember { mutableStateOf(false) }
    // After a pull the list goes to the very top, where anything newly updated now is.
    androidx.compose.runtime.LaunchedEffect(toTop, state.refreshing, visible.firstOrNull()?.id) {
        if (toTop && !state.refreshing) {
            listState.scrollToItem(0)
            toTop = false
        }
    }
    // A quiet refresh while you are already at the top keeps you there, so new rows don't arrive out of sight.
    val firstId = visible.firstOrNull()?.id
    var lastFirst by remember { mutableStateOf(firstId) }
    if (firstId != lastFirst) {
        lastFirst = firstId
        androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) listState.requestScrollToItem(0)
        }
    }
    var quickRepo by remember { mutableStateOf<com.gitplay.app.data.model.GhRepo?>(null) }
    val watch = com.gitplay.app.ui.notify.rememberWatchController(vm.prefs)
    watch.gate.Dialogs()
    val languages = remember(state.repos) {
        state.repos.mapNotNull { it.language }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        MenuTopBar(
            title = "Repositories",
            onMenu = onMenu,
        )
        SearchField(filters.query, vm::setQuery, "Search name, topic or description")
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 40.dp) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(RepoFilter.entries.toList()) { f ->
                FilterChip(selected = filters.filter == f, onClick = { vm.setFilter(f) }, label = { Text(f.label) })
            }
        }
        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
        val approveContext = androidx.compose.ui.platform.LocalContext.current
        AccessBanner(
            access = access,
            onManage = onManageAccess,
            onApprove = { vm.beginApproval(approveContext) { uriHandler.openUri(it) } },
            modifier = Modifier.padding(horizontal = ScreenPadding).padding(bottom = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val total = state.repos.size
            Text(
                (if (orgName != null) "$orgName · " else "") +
                    (if (visible.size == total) "$total ${if (total == 1) "repo" else "repos"}" else "${visible.size} of $total") +
                    (if (state.truncated) " · first 1,000" else ""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (languages.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { open = true }, contentPadding = ChipButtonPadding) {
                        Text(
                            filters.language ?: "Any language",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp),
                        )
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(text = { Text("Any language") }, onClick = { vm.setLanguage(null); open = false })
                        languages.forEach { lang ->
                            DropdownMenuItem(text = { Text(lang) }, onClick = { vm.setLanguage(lang); open = false })
                        }
                    }
                }
            }
            var sortOpen by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { sortOpen = true }, contentPadding = ChipButtonPadding) {
                    Text(
                        when (filters.sort) {
                            RepoSort.UPDATED -> "Updated"
                            RepoSort.NAME -> "Name"
                            RepoSort.STARS -> "Stars"
                        },
                        maxLines = 1,
                    )
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    RepoSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSort(s); sortOpen = false })
                    }
                }
            }
        }
        }
        GitPullToRefresh(isRefreshing = state.refreshing, onRefresh = { toTop = true; vm.refresh() }, modifier = Modifier.weight(1f)) {
            when {
                state.loading -> SkeletonList()
                state.error != null && state.repos.isEmpty() ->
                    ErrorState(state.error.orEmpty(), vm::refresh, Modifier.align(Alignment.Center))
                state.repos.isEmpty() && orgName != null ->
                    Text(
                        "No repositories you can see in $orgName yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                state.repos.isEmpty() -> EmptyRepositories(Modifier.align(Alignment.Center), onManageAccess, access)
                visible.isEmpty() -> MessageState(
                    icon = painterResource(Ic.Filter),
                    title = "Nothing matches",
                    message = "Try a different search or clear the filters.",
                    modifier = Modifier.align(Alignment.Center),
                    actionLabel = "Clear filters",
                    onAction = vm::clearFilters,
                )
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = navBarClearance()),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    items(visible, key = { it.id }) { repo ->
                        Box(Modifier.animateItem()) {
                            RepoCard(
                                repo,
                                onClick = { actions.repo(repo.owner.login, repo.name) },
                                onLongClick = { quickRepo = repo },
                                pinned = repo.fullName.lowercase() in pinned,
                            )
                        }
                    }
                }
            }
        }
    }
    // New repository: a floating button above the nav bar, within thumb reach.
    androidx.compose.material3.FloatingActionButton(
        onClick = actions.newRepo,
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = ScreenPadding, bottom = navBarClearance()),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) { Icon(painterResource(Ic.Add), "New repository") }
    }
    quickRepo?.let { r ->
        RepoQuickSheet(repo = r, vm = vm, actions = actions, watch = watch, onDismiss = { quickRepo = null })
    }
}
