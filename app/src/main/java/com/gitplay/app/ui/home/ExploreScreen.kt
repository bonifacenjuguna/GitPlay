@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.ExploreKind
import com.gitplay.app.ui.ExploreSort
import com.gitplay.app.ui.ExploreViewModel
import com.gitplay.app.ui.TrendingPeriod
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MenuTopBar
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SectionHeader
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.UserRow
import com.gitplay.app.ui.components.pagerFooter

private val QuickLanguages = listOf("Kotlin", "Java", "Python", "JavaScript", "TypeScript", "Go", "Rust", "C++", "Swift", "C#")

/** Search all of GitHub, or browse what's trending when the search box is empty. */
@Composable
fun ExploreScreen(vm: ExploreViewModel, actions: Actions, onMenu: (() -> Unit)?) {
    val state by vm.state.collectAsStateWithLifecycle()
    val repos by vm.repos.state.collectAsStateWithLifecycle()
    val users by vm.users.state.collectAsStateWithLifecycle()
    val history by vm.prefs.searches.collectAsStateWithLifecycle()
    val searching = state.query.isNotBlank()

    // Arriving from Home's search bar: put the cursor in the field and bring up the keyboard.
    val wantFocus by vm.focusSearch.collectAsStateWithLifecycle()
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(wantFocus) {
        if (wantFocus) {
            kotlinx.coroutines.delay(250) // let the tab transition finish so the field is on screen
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
            vm.consumeSearchFocus()
        }
    }

    Column(Modifier.fillMaxSize()) {
        MenuTopBar(title = "Explore", onMenu = onMenu)
        SearchField(
            state.query,
            vm::setQuery,
            "Search GitHub",
            modifier = Modifier.focusRequester(focusRequester),
            onSearch = vm::submit,
        )
        state.scope?.let { login ->
            // The search is limited to the organization you are in; the ✕ widens it to all of GitHub.
            androidx.compose.material3.AssistChip(
                onClick = vm::clearScope,
                label = { Text("In $login") },
                trailingIcon = { Icon(Icons.Default.Close, "Search all of GitHub instead", Modifier.size(16.dp)) },
                modifier = Modifier.padding(horizontal = ScreenPadding),
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 40.dp) {
        // People can't be searched inside one organization, so that segment is hidden while scoped.
        val kinds = if (state.scope != null) ExploreKind.entries.filter { it != ExploreKind.USERS } else ExploreKind.entries.toList()
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 4.dp)) {
            kinds.forEachIndexed { index, kind ->
                SegmentedButton(
                    selected = state.kind == kind,
                    onClick = { vm.setKind(kind) },
                    shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                    label = { Text(kind.label) },
                )
            }
        }
        if (state.kind == ExploreKind.REPOS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(QuickLanguages) { lang ->
                    FilterChip(
                        selected = state.language == lang,
                        onClick = { vm.setLanguage(if (state.language == lang) null else lang) },
                        label = { Text(lang) },
                    )
                }
            }
        }

        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.kind == ExploreKind.REPOS) {
                when {
                    repos.loading || (!repos.loaded && repos.error == null) -> SkeletonList()
                    repos.error != null && repos.items.isEmpty() ->
                        ErrorState(repos.error.orEmpty(), vm::retry, Modifier.align(Alignment.Center))
                    repos.items.isEmpty() -> MessageState(
                        icon = painterResource(Ic.Explore),
                        title = "No repositories found",
                        message = "Try different keywords or remove the language filter.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = navBarClearance()),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        header(vm, state.query, state.period, state.sort, repos.total, history, state.scope != null)
                        items(repos.items, key = { it.id }) { repo ->
                            RepoCard(repo, onClick = { actions.repo(repo.owner.login, repo.name) }, showOwner = true)
                        }
                        pagerFooter(repos, onMore = vm.repos::loadMore, onRetry = vm.repos::loadMore)
                    }
                }
            } else {
                when {
                    !searching -> MessageState(
                        icon = painterResource(Ic.People),
                        title = "Find people",
                        message = "Search for developers and organizations by name or username.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                    users.loading || (!users.loaded && users.error == null) -> SkeletonList()
                    users.error != null && users.items.isEmpty() ->
                        ErrorState(users.error.orEmpty(), vm::retry, Modifier.align(Alignment.Center))
                    users.items.isEmpty() -> MessageState(
                        icon = painterResource(Ic.People),
                        title = "No people found",
                        message = "Check the spelling or try a username.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> LazyColumn(
                        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = navBarClearance()),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(users.items, key = { it.id }) { user -> UserRow(user, onClick = { actions.user(user.login) }) }
                        pagerFooter(users, onMore = vm.users::loadMore, onRetry = vm.users::loadMore)
                    }
                }
            }
        }
    }
}

/** Trending header (with period picker) or the result count + sort picker, plus recent searches. */
private fun LazyListScope.header(
    vm: ExploreViewModel,
    query: String,
    period: TrendingPeriod,
    sort: ExploreSort,
    total: Int?,
    history: List<String>,
    scoped: Boolean,
) {
    // Inside an organization there is no Trending: an empty search lists that organization's repositories.
    val trending = query.isBlank() && !scoped
    if (trending && history.isNotEmpty()) {
        item(key = "history") {
            Column(Modifier.padding(bottom = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Recent searches", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { vm.prefs.clearSearches() }) { Text("Clear") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    history.forEach { q ->
                        InputChip(
                            selected = false,
                            onClick = { vm.useSearch(q) },
                            label = { Text(q) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close, "Remove",
                                    Modifier.size(16.dp).clickable { vm.prefs.forgetSearch(q) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
    item(key = "heading") {
        var open by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (trending) "Trending" else "${total ?: 0} results",
                style = MaterialTheme.typography.titleMedium,
            )
            Box {
                TextButton(onClick = { open = true }) {
                    Text(if (trending) period.label else sort.label)
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    if (trending) {
                        TrendingPeriod.entries.forEach { p ->
                            DropdownMenuItem(text = { Text(p.label) }, onClick = { vm.setPeriod(p); open = false })
                        }
                    } else {
                        ExploreSort.entries.forEach { s ->
                            DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSort(s); open = false })
                        }
                    }
                }
            }
        }
    }
}
