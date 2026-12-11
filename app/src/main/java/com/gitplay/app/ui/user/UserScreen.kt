@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.user

import com.gitplay.app.ui.components.SectionHeader
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.PageState
import com.gitplay.app.ui.UserViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.UserRow
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.monthYear
import com.gitplay.app.ui.components.pagerFooter
import com.gitplay.app.ui.components.shareText

/** Profile of a user or organization: header, stats, repositories and (for people) followers / following. */
@Composable
fun UserScreen(vm: UserViewModel, actions: Actions, myRepos: List<GhRepo>? = null) {
    val userState by vm.user.collectAsStateWithLifecycle()
    val following by vm.following.collectAsStateWithLifecycle()
    val repos by vm.repos.state.collectAsStateWithLifecycle()
    val followers by vm.followers.state.collectAsStateWithLifecycle()
    val followingList by vm.followingList.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }

    var socials by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) { socials = vm.socials() }
    androidx.activity.compose.BackHandler(enabled = tab != 0) { tab = 0 }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tab) {
        when (tab) {
            1 -> vm.followers.ensureLoaded()
            2 -> vm.followingList.ensureLoaded()
        }
    }

    // On your own profile, show exactly what the Repos tab shows (public + private repos GitPlay can see),
    // instead of GitHub's public-only count, so the numbers agree everywhere.
    val mine = remember(myRepos, vm.login, vm.isMe) {
        if (vm.isMe) myRepos?.filter { it.owner.login.equals(vm.login, ignoreCase = true) }?.sortedByDescending { it.lastActivity ?: "" } else null
    }
    val user = (userState as? UiState.Success)?.data
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                title = user?.name ?: vm.login,
                subtitle = if (user?.name != null) "@${vm.login}" else null,
                onBack = actions.back,
                actions = {
                    if (user != null && vm.isMe) {
                        IconButton(onClick = actions.editProfile) {
                            Icon(androidx.compose.material.icons.Icons.Default.Edit, "Edit profile")
                        }
                    }
                    if (user != null) {
                        IconButton(onClick = { shareText(context, "https://github.com/${user.login}") }) {
                            Icon(painterResource(Ic.Link), "Share profile")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (val s = userState) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> {
                val u = s.data
                val tabs = if (u.isOrg) listOf("Repositories") else listOf("Repositories", "Followers", "Following")
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item { ProfileHeader(u, vm.isMe, following, vm::toggleFollow) }
                    item { SocialRow(u.twitter, socials) }
                    item {
                        StatStrip(
                            buildList {
                                add(compactCount(mine?.size ?: u.publicRepos) to "Repos")
                                add(compactCount(u.followers) to "Followers")
                                if (!u.isOrg) add(compactCount(u.following) to "Following")
                            },
                            Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp),
                            selected = tab,
                            onSelect = { if (!u.isOrg) tab = it },
                        )
                    }
                    item { SectionHeader(tabs[tab.coerceAtMost(tabs.lastIndex)]) }
                    when (if (u.isOrg) 0 else tab) {
                        0 -> if (mine != null) {
                            if (mine.isEmpty()) {
                                item { MessageState(painterResource(Ic.Book), "No repositories yet", "Repositories you share with GitPlay show up here.") }
                            }
                            items(mine, key = { "r${it.id}" }) { repo ->
                                RepoCard(
                                    repo,
                                    onClick = { actions.repo(repo.owner.login, repo.name) },
                                    modifier = Modifier.padding(horizontal = ScreenPadding),
                                )
                            }
                        } else {
                            if (repos.items.isEmpty()) {
                                item { ListStatus(repos, "No public repositories", vm.repos::refresh) }
                            }
                            items(repos.items, key = { "r${it.id}" }) { repo ->
                                RepoCard(
                                    repo,
                                    onClick = { actions.repo(repo.owner.login, repo.name) },
                                    modifier = Modifier.padding(horizontal = ScreenPadding),
                                )
                            }
                            pagerFooter(repos, vm.repos::loadMore, vm.repos::loadMore)
                        }
                        1 -> peopleList(followers, "No followers yet", vm.followers::refresh, vm.followers::loadMore, actions)
                        else -> peopleList(followingList, "Not following anyone yet", vm.followingList::refresh, vm.followingList::loadMore, actions)
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.peopleList(
    state: PageState<GhUser>,
    emptyText: String,
    refresh: () -> Unit,
    more: () -> Unit,
    actions: Actions,
) {
    if (state.items.isEmpty()) item { ListStatus(state, emptyText, refresh) }
    items(state.items, key = { "u${it.id}" }) { person ->
        UserRow(person, onClick = { actions.user(person.login) }, modifier = Modifier.padding(horizontal = ScreenPadding))
    }
    pagerFooter(state, more, more)
}

@Composable
private fun ListStatus(state: PageState<*>, emptyText: String, retry: () -> Unit) {
    when {
        state.loading || !state.loaded -> SkeletonList(rows = 3)
        state.error != null -> ErrorState(state.error, retry)
        else -> MessageState(painterResource(Ic.People), emptyText, "Nothing to show here yet.")
    }
}

@Composable
private fun ProfileHeader(user: GhUser, isMe: Boolean, following: Boolean?, onToggleFollow: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(user.avatarUrl, 84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(user.name ?: user.login, style = MaterialTheme.typography.headlineSmall)
                Text("@${user.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        user.about?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            user.company?.takeIf { it.isNotBlank() }?.let { InfoLine(Ic.Org, it) }
            user.location?.takeIf { it.isNotBlank() }?.let { InfoLine(Ic.Explore, it) }
            user.blog?.takeIf { it.isNotBlank() }?.let { blog ->
                val url = if (blog.startsWith("http")) blog else "https://$blog"
                InfoLine(Ic.Link, blog, MaterialTheme.colorScheme.primary, Modifier.clickable { uriHandler.openUri(url) })
            }
            monthYear(user.createdAt)?.let { InfoLine(Ic.History, "Joined $it") }
        }
        if (!isMe && !user.isOrg) {
            if (following == true) {
                OutlinedButton(onClick = onToggleFollow, modifier = Modifier.fillMaxWidth()) { Text("Following") }
            } else {
                Button(onClick = onToggleFollow, enabled = following != null, modifier = Modifier.fillMaxWidth()) { Text("Follow") }
            }
        }
    }
}

@Composable
private fun InfoLine(
    icon: Int,
    text: String,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
