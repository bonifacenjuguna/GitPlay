@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.RepoFilter
import com.gitplay.app.ui.RepoSort
import com.gitplay.app.ui.applyLibrary
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.EmptyRepositories
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenTitle
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.repoRows

@Composable
fun LibraryScreen(
    vm: MainViewModel,
    favorites: List<String>,
    padding: PaddingValues,
    onOpenRepo: (GhRepo) -> Unit,
) {
    val state by vm.repos.collectAsStateWithLifecycle()
    val filters by vm.library.collectAsStateWithLifecycle()
    var sortMenu by remember { mutableStateOf(false) }

    GitPullToRefresh(state.refreshing, vm::refresh, Modifier.padding(padding).fillMaxSize()) {
        when {
            state.loading -> Column(Modifier.fillMaxSize()) {
                ScreenTitle("Repositories")
                SkeletonList()
            }
            state.repos.isEmpty() -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ScreenTitle("Repositories")
                if (state.error != null) ErrorState(state.error!!, vm::refresh) else EmptyRepositories()
            }
            else -> {
                val visible = remember(state.repos, filters) { state.repos.applyLibrary(filters) }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item(key = "title") { ScreenTitle("Repositories", "${state.repos.size} you can access") }
                    item(key = "search") {
                        SearchField(filters.query, vm::setQuery, "Search by name, topic or language")
                    }
                    item(key = "chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(RepoFilter.entries.toList(), key = { it.name }) { f ->
                                FilterChip(
                                    selected = filters.filter == f,
                                    onClick = { vm.setFilter(f) },
                                    label = { Text(f.label) },
                                )
                            }
                        }
                    }
                    item(key = "sort") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (visible.size == 1) "1 repository" else "${visible.size} repositories",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                TextButton(onClick = { sortMenu = true }) {
                                    Text(filters.sort.label)
                                    Icon(Icons.Default.ArrowDropDown, null)
                                }
                                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                    RepoSort.entries.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text(s.label) },
                                            onClick = { vm.setSort(s); sortMenu = false },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (state.error != null) {
                        item(key = "error") {
                            Text(
                                state.error!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (visible.isEmpty()) {
                        item(key = "none") {
                            MessageState(
                                icon = painterResource(R.drawable.ic_book),
                                title = "Nothing matches",
                                message = "Try a different search or filter.",
                                modifier = Modifier.padding(top = 24.dp),
                                actionLabel = "Clear filters",
                                onAction = { vm.setQuery(""); vm.setFilter(RepoFilter.ALL) },
                            )
                        }
                    } else {
                        repoRows(visible, favorites, "lib", onOpenRepo, onToggleFavorite = { vm.toggleFavorite(it.fullName) })
                    }
                }
            }
        }
    }
}
