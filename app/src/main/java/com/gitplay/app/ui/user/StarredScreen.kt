@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.user

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.LibrarySort
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.OrgsViewModel
import com.gitplay.app.ui.StarredViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.UserRow
import com.gitplay.app.ui.components.matchesQuery
import com.gitplay.app.ui.components.pagerFooter
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import kotlinx.coroutines.launch

/** What kind of repository to keep in the list. Needs nothing but the repository itself. */
private enum class StarKind(val label: String) { ALL("All"), PRIVATE("Private"), FORKS("Forks"), ARCHIVED("Archived") }

private fun starSortLabel(sort: LibrarySort): String = if (sort == LibrarySort.SAVED) "Recently starred" else sort.label

private fun matchesKind(repo: GhRepo, kind: StarKind): Boolean = when (kind) {
    StarKind.ALL -> true
    StarKind.PRIVATE -> repo.isPrivate
    StarKind.FORKS -> repo.fork
    StarKind.ARCHIVED -> repo.archived
}

private fun orderStars(list: List<GhRepo>, sort: LibrarySort): List<GhRepo> = when (sort) {
    LibrarySort.SAVED -> list
    LibrarySort.NAME -> list.sortedBy { it.name.lowercase() }
    LibrarySort.OWNER -> list.sortedWith(compareBy({ it.owner.login.lowercase() }, { it.name.lowercase() }))
    LibrarySort.STARS -> list.sortedByDescending { it.stars }
    LibrarySort.ACTIVE -> list.sortedByDescending { it.lastActivity ?: "" }
}

/** Repositories starred on GitHub. Hold one to select, then bookmark, share or unstar several at once. */
@Composable
fun StarredScreen(vm: StarredViewModel, prefs: UserPrefs, actions: Actions) {
    val context = LocalContext.current
    val state by vm.repos.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sort by prefs.starredSort.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selection = rememberSelection()
    var kind by rememberSaveable { mutableStateOf(StarKind.ALL) }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var confirmUnstar by remember { mutableStateOf<List<GhRepo>?>(null) }

    val languages = remember(state.items) {
        state.items.mapNotNull { it.language }.groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.take(6).map { it.key }
    }
    val archivedCount = remember(state.items) { state.items.count { it.archived } }
    val visible = remember(state.items, query, kind, language, sort) {
        orderStars(
            state.items.filter {
                matchesQuery(it.fullName + " " + (it.description ?: ""), query) && matchesKind(it, kind) &&
                    (language == null || it.language == language)
            },
            sort,
        )
    }
    val picked = visible.filter { selection.has(it.id.toString()) }
    LaunchedEffect(state.items) { selection.retain(state.items.map { it.id.toString() }) }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun say(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = if (undo != null) "Undo" else null)
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    LaunchedEffect(Unit) { vm.messages.collect { say(it) } }

    fun share(list: List<GhRepo>) {
        val text = list.joinToString("\n") { "https://github.com/${it.fullName}" }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, "Share repositories").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun unstar(list: List<GhRepo>) {
        if (list.isEmpty()) return
        val gone = list.toList()
        val before = vm.unstar(gone)
        selection.clear()
        say(if (gone.size == 1) "Unstarred ${gone.first().name}" else "Unstarred ${plural(gone.size, "repository", "repositories")}") {
            vm.restar(gone, before)
        }
    }

    /** One star is easy to undo; a handful deserves a yes first. */
    fun askUnstar(list: List<GhRepo>) {
        if (list.size >= 5) confirmUnstar = list else unstar(list)
    }

    confirmUnstar?.let { doomed ->
        AlertDialog(
            onDismissRequest = { confirmUnstar = null },
            title = { Text("Unstar ${plural(doomed.size, "repository", "repositories")}?") },
            text = { Text("They leave your starred list on GitHub too. You can undo this right after.") },
            confirmButton = { TextButton(onClick = { confirmUnstar = null; unstar(doomed) }) { Text("Unstar") } },
            dismissButton = { TextButton(onClick = { confirmUnstar = null }) { Text("Cancel") } },
        )
    }

    if (settings) {
        StarredSettings(
            sort = sort,
            onSort = prefs::setStarredSort,
            loaded = state.items.size,
            moreToLoad = !state.endReached,
            archivedCount = archivedCount,
            onLoadAll = { settings = false; vm.loadAll() },
            onShareAll = { settings = false; share(state.items) },
            onUnstarArchived = { settings = false; val old = state.items.filter { it.archived }; if (old.isNotEmpty()) confirmUnstar = old },
            onDismiss = { settings = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allSelected = selection.count == visible.size
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (allSelected) selection.clear() else selection.selectAll(visible.map { it.id.toString() }) },
                    allSelected = allSelected,
                ) {
                    IconButton(onClick = {
                        val added = prefs.addBookmarks(picked.map { it.fullName })
                        say(if (added == 0) "Already bookmarked" else "Bookmarked ${plural(added, "repository", "repositories")}")
                        selection.clear()
                    }) { Icon(painterResource(Ic.Bookmark), "Bookmark") }
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { askUnstar(picked) }) { Icon(painterResource(Ic.StarOutline), "Unstar") }
                }
            } else {
                BackTopBar(
                    "Starred", actions.back,
                    subtitle = if (state.items.isEmpty()) "Synced with GitHub"
                    else (if (state.endReached) plural(state.items.size, "repository", "repositories") else "${state.items.size}+ repositories") + " · Synced",
                    actions = {
                        if (state.items.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                LibrarySort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(starSortLabel(s)) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; prefs.setStarredSort(s) },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (visible.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Select") },
                                    leadingIcon = { Icon(painterResource(Ic.SelectAll), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; visible.firstOrNull()?.let { selection.start(it.id.toString()) } },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = { Icon(painterResource(Ic.Filter), null, Modifier.size(20.dp)) },
                                onClick = { menu = false; settings = true },
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            SearchField(query, vm::setQuery, "Filter starred repositories")
            if (state.items.size >= 5) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StarKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                    languages.forEach { lang ->
                        FilterChip(selected = language == lang, onClick = { language = if (language == lang) null else lang }, label = { Text(lang) })
                    }
                }
            }
            GitPullToRefresh(isRefreshing = state.refreshing, onRefresh = vm.repos::reload, modifier = Modifier.weight(1f)) {
                when {
                    state.loading || !state.loaded -> SkeletonList()
                    state.error != null && state.items.isEmpty() ->
                        ErrorState(state.error.orEmpty(), vm.repos::refresh, Modifier.align(Alignment.Center))
                    state.items.isEmpty() -> MessageState(
                        icon = rememberVectorPainter(Icons.Default.Star),
                        title = "No stars yet",
                        message = "Open any repository and tap the star to keep it here.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                    visible.isEmpty() && !state.endReached -> LazyColumn {
                        pagerFooter(state, vm.repos::loadMore, vm.repos::loadMore)
                    }
                    visible.isEmpty() -> MessageState(
                        painterResource(Ic.Filter), "Nothing matches", "No starred repository fits this filter.",
                        Modifier.align(Alignment.Center),
                        actionLabel = "Show all",
                        onAction = { kind = StarKind.ALL; language = null; vm.setQuery("") },
                    )
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 10.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(visible, key = { it.id }) { repo ->
                            val key = repo.id.toString()
                            RepoCard(
                                repo,
                                onClick = { if (selection.active) selection.toggle(key) else actions.repo(repo.owner.login, repo.name) },
                                showOwner = true,
                                selecting = selection.active,
                                selected = selection.has(key),
                                // Hold to select. Nothing is unstarred until you choose it.
                                onLongClick = { if (selection.active) selection.toggle(key) else selection.start(key) },
                            )
                        }
                        pagerFooter(state, vm.repos::loadMore, vm.repos::loadMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun StarredSettings(
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    loaded: Int,
    moreToLoad: Boolean,
    archivedCount: Int,
    onLoadAll: () -> Unit,
    onShareAll: () -> Unit,
    onUnstarArchived: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                "Starred settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
            )
            SettingsGroup(title = "Order") {
                row {
                    ChoiceBlock {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LibrarySort.entries.forEach { s ->
                                FilterChip(selected = s == sort, onClick = { onSort(s) }, label = { Text(starSortLabel(s)) })
                            }
                        }
                    }
                }
            }
            SettingsGroup(title = "List") {
                if (moreToLoad) {
                    row {
                        SettingRow(
                            title = "Load every starred repository",
                            subtitle = "$loaded loaded so far",
                            onClick = onLoadAll,
                        )
                    }
                }
                row {
                    SettingRow(title = "Share links to $loaded loaded", onClick = onShareAll)
                }
                row {
                    SettingRow(
                        title = "Unstar archived repositories",
                        subtitle = if (archivedCount == 0) "None in the loaded list" else plural(archivedCount, "archived repository", "archived repositories"),
                        titleColor = MaterialTheme.colorScheme.error,
                        enabled = archivedCount > 0,
                        onClick = onUnstarArchived,
                    )
                }
            }
        }
    }
}

/** Organizations the signed-in user belongs to. */
@Composable
fun OrgsScreen(vm: OrgsViewModel, actions: Actions) {
    val state by vm.orgs.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Organizations", actions.back) },
    ) { padding ->
        when (val s = state) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> if (s.data.isEmpty()) {
                MessageState(
                    icon = painterResource(Ic.Org),
                    title = "No organizations",
                    message = "Organizations you belong to will appear here.",
                    modifier = Modifier.padding(padding),
                )
            } else {
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    items(s.data, key = { it.id }) { org ->
                        UserRow(org.copy(type = "Organization"), onClick = { actions.user(org.login) })
                    }
                }
            }
        }
    }
}
