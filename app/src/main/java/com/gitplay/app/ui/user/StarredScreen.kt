@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.user

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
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
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.UserRow
import com.gitplay.app.ui.components.matchesQuery
import com.gitplay.app.ui.components.pagerFooter
import androidx.compose.ui.res.painterResource

/** Repositories starred on GitHub. Starring itself happens on the repository screen. */
@Composable
fun StarredScreen(vm: StarredViewModel, actions: Actions) {
    val state by vm.repos.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val visible = remember(state.items, query) {
        state.items.filter { matchesQuery(it.fullName + " " + (it.description ?: ""), query) }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Starred", actions.back, subtitle = "Synced with GitHub") },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            SearchField(query, vm::setQuery, "Filter starred repositories")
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
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 10.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(visible, key = { it.id }) { repo ->
                            RepoCard(repo, onClick = { actions.repo(repo.owner.login, repo.name) }, showOwner = true)
                        }
                        pagerFooter(state, vm.repos::loadMore, vm.repos::loadMore)
                    }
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
