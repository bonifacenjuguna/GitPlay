@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.ExploreViewModel
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.ReposState
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.EmptyRepositories
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.LanguageBar
import com.gitplay.app.ui.components.RepoTile
import com.gitplay.app.ui.components.SectionLabel
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.repoRows
import com.gitplay.app.ui.components.stubRepo
import java.time.LocalTime

@Composable
fun HomeScreen(
    vm: MainViewModel,
    explore: ExploreViewModel,
    onOpenRepo: (owner: String, name: String) -> Unit,
) {
    val user by vm.user.collectAsStateWithLifecycle()
    val repos by vm.repos.collectAsStateWithLifecycle()
    val favorites by vm.prefs.favorites.collectAsStateWithLifecycle()
    val recents by vm.prefs.recents.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0) { tab = 0 }

    val open: (GhRepo) -> Unit = { onOpenRepo(it.owner.login, it.name) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(rememberVectorPainter(Icons.Default.Home), null) },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(painterResource(R.drawable.ic_book), null) },
                    label = { Text("Repos") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(rememberVectorPainter(Icons.Default.Search), null) },
                    label = { Text("Explore") },
                )
                NavigationBarItem(
                    selected = tab == 3, onClick = { tab = 3 },
                    icon = { Icon(rememberVectorPainter(Icons.Default.Person), null) },
                    label = { Text("Profile") },
                )
            }
        },
    ) { padding ->
        when (tab) {
            0 -> DashboardScreen(
                user = user,
                repos = repos,
                favorites = favorites,
                recents = recents,
                padding = padding,
                onRefresh = vm::refresh,
                onOpenRepo = open,
                onToggleFavorite = { vm.toggleFavorite(it.fullName) },
                onSeeAll = { tab = 1 },
                onProfile = { tab = 3 },
                onExplore = { tab = 2 },
            )
            1 -> LibraryScreen(vm, favorites, padding, open)
            2 -> ExploreScreen(explore, favorites, padding, open) { vm.toggleFavorite(it.fullName) }
            else -> ProfileScreen(vm, user, repos.refreshing, padding)
        }
    }
}

private fun greeting(): String {
    val hour = LocalTime.now().hour
    return when {
        hour < 5 -> "Still up"
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
private fun DashboardScreen(
    user: UiState<GhUser>,
    repos: ReposState,
    favorites: List<String>,
    recents: List<String>,
    padding: PaddingValues,
    onRefresh: () -> Unit,
    onOpenRepo: (GhRepo) -> Unit,
    onToggleFavorite: (GhRepo) -> Unit,
    onSeeAll: () -> Unit,
    onProfile: () -> Unit,
    onExplore: () -> Unit,
) {
    val list = repos.repos
    // Resolve stored names against the loaded list; fall back to a stub for public repos found via Explore.
    fun resolve(fullName: String): GhRepo =
        list.firstOrNull { it.fullName.equals(fullName, ignoreCase = true) } ?: stubRepo(fullName)

    GitPullToRefresh(repos.refreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "header") { Header(user, onProfile) }

            when {
                repos.loading -> item(key = "loading") { SkeletonList() }
                repos.error != null && list.isEmpty() -> item(key = "error") { ErrorState(repos.error, onRefresh) }
                list.isEmpty() -> item(key = "empty") { EmptyRepositories() }
                else -> {
                    item(key = "overview") { Overview(list) }

                    if (recents.isNotEmpty()) {
                        item(key = "recent-label") { SectionLabel("Jump back in") }
                        item(key = "recent-row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recents, key = { it }) { name ->
                                    val repo = resolve(name)
                                    RepoTile(repo, onClick = { onOpenRepo(repo) })
                                }
                            }
                        }
                    }

                    if (favorites.isNotEmpty()) {
                        item(key = "fav-label") { SectionLabel("Favorites") }
                        repoRows(favorites.take(4).map(::resolve), favorites, "fav", onOpenRepo, onToggleFavorite)
                    } else {
                        item(key = "fav-tip") { FavoritesTip(onExplore) }
                    }

                    item(key = "updated-label") {
                        SectionLabel("Recently updated") {
                            TextButton(onClick = onSeeAll) { Text("See all") }
                        }
                    }
                    repoRows(list.take(5), favorites, "upd", onOpenRepo, onToggleFavorite)
                }
            }
        }
    }
}

@Composable
private fun Header(user: UiState<GhUser>, onProfile: () -> Unit) {
    val data = (user as? UiState.Success)?.data
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                data?.let { (it.name ?: it.login).substringBefore(' ') } ?: "Welcome",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
            )
        }
        if (data != null) {
            Avatar(data.avatarUrl, 44.dp, Modifier.clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onProfile))
        }
    }
}

@Composable
private fun Overview(list: List<GhRepo>) {
    val privateCount = list.count { it.isPrivate }
    val stars = list.sumOf { it.stars }
    val languages = list.mapNotNull { it.language }
        .groupingBy { it }.eachCount()
        .map { (language, count) -> language to count.toLong() }

    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            StatStrip(
                listOf(
                    "${list.size}" to "Repos",
                    "$privateCount" to "Private",
                    compactCount(stars) to "Stars",
                    "${languages.size}" to "Languages",
                )
            )
            if (languages.isNotEmpty()) LanguageBar(languages)
        }
    }
}

@Composable
private fun FavoritesTip(onExplore: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Keep the good ones close", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                "Tap the heart on any repository to pin it here, including public ones you find in Explore.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            TextButton(onClick = onExplore) { Text("Browse Explore") }
        }
    }
}
