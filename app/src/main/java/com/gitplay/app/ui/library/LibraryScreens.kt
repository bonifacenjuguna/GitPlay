@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.gitplay.app.ui.components.matchesQuery
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.stubRepo
import kotlinx.coroutines.launch

/** Repositories you saved for later. They live on this device (per account), separate from GitHub stars. */
@Composable
fun BookmarksScreen(vm: SavedReposViewModel, prefs: UserPrefs, actions: Actions) {
    val names by prefs.bookmarks.collectAsStateWithLifecycle()
    SavedReposScreen(
        title = "Bookmarks",
        subtitle = if (names.isEmpty()) "Saved on this device" else "${plural(names.size, "repository", "repositories")} · long-press to remove",
        names = names,
        vm = vm,
        actions = actions,
        emptyIcon = painterResource(Ic.BookmarkOutline),
        emptyTitle = "Nothing saved yet",
        emptyMessage = "Open a repository, tap ⋮ and choose Bookmark. It will wait for you here, even offline from GitHub’s stars.",
        removedMessage = { "Removed $it from bookmarks" },
        onRemove = { prefs.toggleBookmark(it) },
        onRestore = { prefs.toggleBookmark(it) },
        clearLabel = "Remove all bookmarks",
        clearTitle = "Remove all bookmarks?",
        clearText = "Your repositories on GitHub are not touched. Only this list is emptied.",
        onClear = prefs::clearBookmarks,
    )
}

/** Repositories you opened lately, newest first. */
@Composable
fun RecentScreen(vm: SavedReposViewModel, prefs: UserPrefs, actions: Actions) {
    val names by prefs.recents.collectAsStateWithLifecycle()
    SavedReposScreen(
        title = "Recent",
        subtitle = if (names.isEmpty()) "Where you were" else "Last ${plural(names.size, "repository", "repositories")} you opened",
        names = names,
        vm = vm,
        actions = actions,
        emptyIcon = painterResource(Ic.History),
        emptyTitle = "No history yet",
        emptyMessage = "Repositories you open will show up here so you can jump back in.",
        removedMessage = { "Removed $it from recent" },
        onRemove = { prefs.forgetRecent(it) },
        onRestore = { prefs.markViewed(it) },
        clearLabel = "Clear history",
        clearTitle = "Clear recent history?",
        clearText = "This only forgets what you opened on this device.",
        onClear = prefs::clearRecents,
    )
}

@Composable
private fun SavedReposScreen(
    title: String,
    subtitle: String,
    names: List<String>,
    vm: SavedReposViewModel,
    actions: Actions,
    emptyIcon: Painter,
    emptyTitle: String,
    emptyMessage: String,
    removedMessage: (String) -> String,
    onRemove: (String) -> Unit,
    onRestore: (String) -> Unit,
    clearLabel: String,
    clearTitle: String,
    clearText: String,
    onClear: () -> Unit,
) {
    val loaded by vm.repos.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val visible = remember(names, loaded, query) {
        names.filter { n -> matchesQuery(n + " " + (loaded[n.lowercase()]?.description ?: ""), query) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(clearTitle) },
            text = { Text(clearText) },
            confirmButton = { TextButton(onClick = { confirmClear = false; onClear() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                title, actions.back, subtitle = subtitle,
                actions = {
                    if (names.isNotEmpty()) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(clearLabel) }, onClick = { menu = false; confirmClear = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (names.size > 6) SearchField(query, { query = it }, "Filter")
            GitPullToRefresh(isRefreshing = false, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                if (names.isEmpty()) {
                    MessageState(emptyIcon, emptyTitle, emptyMessage, Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(visible, key = { it.lowercase() }) { full ->
                            val repo = loaded[full.lowercase()]
                            // Rows ask for their details as they scroll into view; until they arrive the name is enough.
                            LaunchedEffect(full, repo == null) { if (repo == null) vm.request(full) }
                            val shown = repo ?: stubRepo(full)
                            RepoCard(
                                shown,
                                onClick = { actions.repo(shown.owner.login, shown.name) },
                                showOwner = true,
                                onLongClick = {
                                    onRemove(full)
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val result = snackbar.showSnackbar(removedMessage(shown.name), actionLabel = "Undo")
                                        if (result == SnackbarResult.ActionPerformed) onRestore(full)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
