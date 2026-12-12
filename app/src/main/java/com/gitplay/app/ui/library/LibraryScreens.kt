@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.library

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.LibrarySort
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.SavedReposViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.matchesQuery
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.stubRepo
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import kotlinx.coroutines.launch

private enum class Shelf { BOOKMARKS, RECENT }

/** Narrow the list by what the repository is. Needs the details, so it only counts repositories that have loaded. */
private enum class ShelfFilter(val label: String) {
    ALL("All"), PINNED("Pinned"), PRIVATE("Private"), PUBLIC("Public"), FORKS("Forks"), ARCHIVED("Archived")
}

/** Repositories you saved for later. They live on this device (per account), separate from GitHub stars. */
@Composable
fun BookmarksScreen(vm: SavedReposViewModel, prefs: UserPrefs, actions: Actions) {
    val names by prefs.bookmarks.collectAsStateWithLifecycle()
    val sort by prefs.bookmarkSort.collectAsStateWithLifecycle()
    ShelfScreen(
        shelf = Shelf.BOOKMARKS,
        title = "Bookmarks",
        names = names,
        sort = sort,
        onSort = prefs::setBookmarkSort,
        vm = vm,
        prefs = prefs,
        actions = actions,
        emptyIcon = painterResource(Ic.BookmarkOutline),
        emptyTitle = "Nothing saved yet",
        emptyMessage = "Open a repository, tap ⋮ and choose Bookmark. It will wait for you here, even offline from GitHub’s stars.",
        clearLabel = "Remove all bookmarks",
        clearTitle = "Remove all bookmarks?",
        clearText = "Your repositories on GitHub are not touched. Only this list is emptied.",
        onClear = prefs::clearBookmarks,
        onRemove = prefs::removeBookmarks,
        onRestore = prefs::setBookmarks,
    )
}

/** Repositories you opened lately, newest first. */
@Composable
fun RecentScreen(vm: SavedReposViewModel, prefs: UserPrefs, actions: Actions) {
    val names by prefs.recents.collectAsStateWithLifecycle()
    val sort by prefs.recentSort.collectAsStateWithLifecycle()
    ShelfScreen(
        shelf = Shelf.RECENT,
        title = "Recent",
        names = names,
        sort = sort,
        onSort = prefs::setRecentSort,
        vm = vm,
        prefs = prefs,
        actions = actions,
        emptyIcon = painterResource(Ic.History),
        emptyTitle = "No history yet",
        emptyMessage = "Repositories you open will show up here so you can jump back in.",
        clearLabel = "Clear history",
        clearTitle = "Clear recent history?",
        clearText = "This only forgets what you opened on this device.",
        onClear = prefs::clearRecents,
        onRemove = prefs::removeRecents,
        onRestore = prefs::setRecents,
    )
}

private fun sortLabel(shelf: Shelf, sort: LibrarySort): String = when {
    sort == LibrarySort.SAVED && shelf == Shelf.RECENT -> "Last opened"
    sort == LibrarySort.SAVED -> "Newest saved"
    else -> sort.label
}

@Composable
private fun ShelfScreen(
    shelf: Shelf,
    title: String,
    names: List<String>,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    vm: SavedReposViewModel,
    prefs: UserPrefs,
    actions: Actions,
    emptyIcon: Painter,
    emptyTitle: String,
    emptyMessage: String,
    clearLabel: String,
    clearTitle: String,
    clearText: String,
    onClear: () -> Unit,
    onRemove: (Collection<String>) -> Unit,
    onRestore: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val loaded by vm.repos.collectAsStateWithLifecycle()
    val pinned by prefs.pinned.collectAsStateWithLifecycle()
    val tracking by prefs.trackRecents.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selection = rememberSelection()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ShelfFilter.ALL) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }

    val visible = remember(names, loaded, query, sort, filter, pinned) {
        val base = names.filter { n ->
            val repo = loaded[n.lowercase()]
            matchesQuery(n + " " + (repo?.description ?: ""), query) && when (filter) {
                ShelfFilter.ALL -> true
                ShelfFilter.PINNED -> n.lowercase() in pinned
                ShelfFilter.PRIVATE -> repo?.isPrivate == true
                ShelfFilter.PUBLIC -> repo != null && !repo.isPrivate
                ShelfFilter.FORKS -> repo?.fork == true
                ShelfFilter.ARCHIVED -> repo?.archived == true
            }
        }
        when (sort) {
            LibrarySort.SAVED -> base
            LibrarySort.NAME -> base.sortedBy { it.substringAfter('/').lowercase() }
            LibrarySort.OWNER -> base.sortedWith(compareBy({ it.substringBefore('/').lowercase() }, { it.substringAfter('/').lowercase() }))
            LibrarySort.STARS -> base.sortedByDescending { loaded[it.lowercase()]?.stars ?: -1 }
            LibrarySort.ACTIVE -> base.sortedByDescending { loaded[it.lowercase()]?.lastActivity ?: "" }
        }
    }
    val privateCount = remember(names, loaded) { names.count { loaded[it.lowercase()]?.isPrivate == true } }
    val picked = visible.filter { selection.has(it.lowercase()) }
    LaunchedEffect(names) { selection.retain(names.map { it.lowercase() }) }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun say(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = if (undo != null) "Undo" else null)
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    /** Takes [gone] off the list and offers to put the whole list back exactly as it was. */
    fun removeWithUndo(gone: List<String>) {
        val before = names
        onRemove(gone)
        selection.clear()
        val what = if (gone.size == 1) gone.first().substringAfter('/') else plural(gone.size, "repository", "repositories")
        say(if (shelf == Shelf.BOOKMARKS) "Removed $what from bookmarks" else "Removed $what from recent") { onRestore(before) }
    }

    fun share(list: List<String>) {
        val text = list.joinToString("\n") { "https://github.com/$it" }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, "Share repositories").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(clearTitle) },
            text = { Text(clearText) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    val before = names
                    onClear()
                    say(if (shelf == Shelf.BOOKMARKS) "Removed all bookmarks" else "History cleared") { onRestore(before) }
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    if (settings) {
        ShelfSettings(
            shelf = shelf,
            sort = sort,
            onSort = onSort,
            tracking = tracking,
            onTracking = prefs::setTrackRecents,
            count = names.size,
            privateCount = privateCount,
            clearLabel = clearLabel,
            onClear = { settings = false; confirmClear = true },
            onDismiss = { settings = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allPinned = picked.isNotEmpty() && picked.all { it.lowercase() in pinned }
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = {
                        if (selection.count == visible.size) selection.clear() else selection.selectAll(visible.map { it.lowercase() })
                    },
                    allSelected = selection.count == visible.size,
                ) {
                    if (shelf == Shelf.BOOKMARKS) {
                        IconButton(onClick = {
                            prefs.setPinnedAll(picked, pin = !allPinned)
                            say(if (allPinned) "Unpinned ${plural(picked.size, "repository", "repositories")}" else "Pinned ${plural(picked.size, "repository", "repositories")}")
                            selection.clear()
                        }) { Icon(painterResource(Ic.Pin), if (allPinned) "Unpin" else "Pin") }
                    } else {
                        IconButton(onClick = {
                            val added = prefs.addBookmarks(picked)
                            say(if (added == 0) "Already bookmarked" else "Bookmarked ${plural(added, "repository", "repositories")}")
                            selection.clear()
                        }) { Icon(painterResource(Ic.Bookmark), "Bookmark") }
                    }
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { removeWithUndo(picked) }) { Icon(Icons.Default.Delete, "Remove") }
                }
            } else {
                BackTopBar(
                    title, actions.back,
                    subtitle = when {
                        names.isEmpty() -> if (shelf == Shelf.BOOKMARKS) "Saved on this device" else "Where you were"
                        privateCount > 0 -> "${plural(names.size, "repository", "repositories")} · $privateCount private"
                        else -> plural(names.size, "repository", "repositories")
                    },
                    actions = {
                        if (names.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                LibrarySort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(sortLabel(shelf, s)) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; onSort(s) },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (names.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Select") },
                                    leadingIcon = { Icon(painterResource(Ic.SelectAll), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; visible.firstOrNull()?.let { selection.start(it.lowercase()) } },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = { Icon(painterResource(Ic.Filter), null, Modifier.size(20.dp)) },
                                onClick = { menu = false; settings = true },
                            )
                            if (names.isNotEmpty()) {
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text(clearLabel) }, onClick = { menu = false; confirmClear = true })
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (names.size > 6) SearchField(query, { query = it }, "Filter")
            if (names.size >= 5) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShelfFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
            }
            if (shelf == Shelf.RECENT && !tracking) {
                Text(
                    "History is paused. New repositories you open are not added.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
                )
            }
            GitPullToRefresh(isRefreshing = false, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                if (names.isEmpty()) {
                    MessageState(emptyIcon, emptyTitle, emptyMessage, Modifier.align(Alignment.Center))
                } else if (visible.isEmpty()) {
                    MessageState(
                        painterResource(Ic.Filter), "Nothing matches",
                        "No repository fits this filter yet. Details load as you scroll, so try All.",
                        Modifier.align(Alignment.Center),
                        actionLabel = "Show all",
                        onAction = { filter = ShelfFilter.ALL; query = "" },
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(visible, key = { it.lowercase() }) { full ->
                            val key = full.lowercase()
                            val repo = loaded[key]
                            // Rows ask for their details as they scroll into view; until they arrive the name is enough.
                            LaunchedEffect(full, repo == null) { if (repo == null) vm.request(full) }
                            val shown = repo ?: stubRepo(full)
                            RepoCard(
                                shown,
                                onClick = {
                                    if (selection.active) selection.toggle(key) else actions.repo(shown.owner.login, shown.name)
                                },
                                showOwner = true,
                                pinned = key in pinned,
                                selecting = selection.active,
                                selected = selection.has(key),
                                // Hold to select. Nothing is removed until you choose Remove.
                                onLongClick = { if (selection.active) selection.toggle(key) else selection.start(key) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfSettings(
    shelf: Shelf,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    tracking: Boolean,
    onTracking: (Boolean) -> Unit,
    count: Int,
    privateCount: Int,
    clearLabel: String,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                if (shelf == Shelf.BOOKMARKS) "Bookmark settings" else "Recent settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
            )
            Text(
                "${plural(count, "repository", "repositories")}" + if (privateCount > 0) " · $privateCount private" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ScreenPadding),
            )
            SettingsGroup(title = "Order") {
                row {
                    ChoiceBlock(description = "Stars and activity need each repository’s details, which load as you scroll.") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LibrarySort.entries.forEach { s ->
                                FilterChip(selected = s == sort, onClick = { onSort(s) }, label = { Text(sortLabel(shelf, s)) })
                            }
                        }
                    }
                }
            }
            if (shelf == Shelf.RECENT) {
                SettingsGroup(title = "History") {
                    row {
                        SwitchSetting(
                            "Remember repositories I open",
                            if (tracking) "On · opening a repository adds it here" else "Off · history is paused",
                            tracking,
                            onChange = onTracking,
                        )
                    }
                }
            }
            SettingsGroup(footer = "Only this list on this device changes. Nothing is touched on GitHub.") {
                row {
                    SettingRow(
                        title = clearLabel,
                        titleColor = MaterialTheme.colorScheme.error,
                        enabled = count > 0,
                        onClick = onClear,
                    )
                }
            }
        }
    }
}
