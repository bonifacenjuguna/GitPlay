@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.user

import com.gitplay.app.ui.report.BlockList
import com.gitplay.app.ui.components.SectionHeader
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
fun UserScreen(
    vm: UserViewModel,
    actions: Actions,
    myRepos: List<GhRepo>? = null,
    onSignOut: (() -> Unit)? = null,
    accounts: List<com.gitplay.app.data.Account> = emptyList(),
    activeLogin: String? = null,
    onSwitchAccount: ((String) -> Unit)? = null,
    onAddAccount: (() -> Unit)? = null,
) {
    val userState by vm.user.collectAsStateWithLifecycle()
    val following by vm.following.collectAsStateWithLifecycle()
    val followerDelta by vm.followerDelta.collectAsStateWithLifecycle()
    val repos by vm.repos.state.collectAsStateWithLifecycle()
    val followers by vm.followers.state.collectAsStateWithLifecycle()
    val followingList by vm.followingList.state.collectAsStateWithLifecycle()
    val followsMe by vm.followsMe.collectAsStateWithLifecycle()
    val myFollowing by vm.myFollowing.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val blockUriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var accountMenu by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var reportMenu by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<com.gitplay.app.ui.report.ReportTarget?>(null) }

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
    reportTarget?.let { com.gitplay.app.ui.report.ReportSheet(it) { reportTarget = null } }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out?") },
            text = { Text(if (accounts.size > 1) "Other accounts stay signed in. Recent repositories and search history on this device will be cleared." else "Recent repositories and search history on this device will be cleared too.") },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; onSignOut?.invoke() }) { Text("Log out") }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                title = user?.name ?: vm.login,
                subtitle = if (user?.name != null) "@${vm.login}" else null,
                onBack = actions.back,
                actions = {
                    if (user != null && user.isOrg) {
                        IconButton(onClick = { actions.orgManage(vm.login) }) {
                            Icon(painterResource(Ic.People), "Manage organization")
                        }
                    }
                    if (user != null && !vm.isMe) {
                        Box {
                            IconButton(onClick = { reportMenu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = reportMenu, onDismissRequest = { reportMenu = false }) {
                                val context = LocalContext.current
                                BlockList.load(context)
                                DropdownMenuItem(
                                    text = { Text(if (BlockList.isBlocked(vm.login)) "Unblock user" else "Block user") },
                                    onClick = {
                                        reportMenu = false
                                        scope.launch {
                                            val r = BlockList.toggleOnGitHub(context, vm.login)
                                            snackbar.showSnackbar(
                                                r.error?.let { (if (r.nowBlocked) "Hidden here, but not blocked on GitHub. " else "Unblocked here, but still blocked on GitHub. ") + it }
                                                    ?: if (r.nowBlocked) "Blocked @${vm.login} on GitHub" else "Unblocked @${vm.login} on GitHub",
                                                actionLabel = if (r.needsApproval) "Approve" else null,
                                            ).let { res ->
                                                if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                                    BlockList.remote?.approve(context) { url -> blockUriHandler.openUri(url) }
                                                }
                                            }
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Report user") },
                                    onClick = { reportMenu = false; reportTarget = com.gitplay.app.ui.report.ReportTarget("user", user.htmlUrl.ifBlank { "https://github.com/${vm.login}" }, vm.login) },
                                )
                            }
                        }
                    }
                    if (user != null && vm.isMe) {
                        IconButton(onClick = actions.editProfile) {
                            Icon(androidx.compose.material.icons.Icons.Default.Edit, "Edit profile")
                        }
                        if (onSignOut != null) {
                            Box {
                                AccountSwitcherButton(user.avatarUrl, onClick = { accountMenu = true })
                                DropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Avatar(user.avatarUrl, 32.dp, openable = false)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(user.name ?: user.login, style = MaterialTheme.typography.titleSmall)
                                            Text("@${user.login}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                    accounts.filterNot { it.login.equals(activeLogin, ignoreCase = true) }.forEach { other ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(other.name ?: other.login, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                                    Text("@${other.login}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            },
                                            leadingIcon = { Avatar(other.avatarUrl, 28.dp, openable = false) },
                                            onClick = { accountMenu = false; onSwitchAccount?.invoke(other.login) },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Add account") },
                                        leadingIcon = { Icon(Icons.Default.Add, null) },
                                        onClick = { accountMenu = false; onAddAccount?.invoke() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Log out", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.ExitToApp, null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = {
                                            accountMenu = false
                                            confirmLogout = true
                                        },
                                    )
                                }
                            }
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
                    item { ProfileHeader(u, vm.isMe, following, followsMe, vm::toggleFollow, onShare = { shareText(context, "https://github.com/${u.login}") }) }
                    item { SocialRow(u.twitter, socials) }
                    item {
                        StatStrip(
                            buildList {
                                add(compactCount(mine?.size ?: u.publicRepos) to "Repos")
                                val followerCount = (u.followers + followerDelta).coerceAtLeast(0)
                                add(compactCount(followerCount) to if (followerCount == 1) "Follower" else "Followers")
                                if (!u.isOrg) add(compactCount(u.following) to "Following")
                            },
                            Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp),
                            selected = tab,
                            onSelect = { if (!u.isOrg) tab = it },
                            compact = true,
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
                        1 -> peopleList(followers, "No followers yet", vm.followers::refresh, vm.followers::loadMore, actions, myFollowing, vm::followBack)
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
    mine: Set<String>? = null,
    onFollowBack: (String) -> Unit = {},
) {
    if (state.items.isEmpty()) item { ListStatus(state, emptyText, refresh) }
    items(state.items, key = { "u${it.id}" }) { person ->
        Row(Modifier.padding(horizontal = ScreenPadding), verticalAlignment = Alignment.CenterVertically) {
            UserRow(person, onClick = { actions.user(person.login) }, modifier = Modifier.weight(1f))
            if (mine != null && person.type != "Organization" && person.login.lowercase() !in mine) {
                TextButton(onClick = { onFollowBack(person.login) }) { Text("Follow back") }
            }
        }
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
private fun ProfileHeader(user: GhUser, isMe: Boolean, following: Boolean?, followsMe: Boolean, onToggleFollow: () -> Unit, onShare: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(user.avatarUrl, 84.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(user.name ?: user.login, style = MaterialTheme.typography.headlineSmall)
                Text("@${user.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (followsMe) Text("Follows you", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        user.about?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                user.company?.takeIf { it.isNotBlank() }?.let { InfoLine(Ic.Org, it) }
                user.location?.takeIf { it.isNotBlank() }?.let { InfoLine(Ic.Explore, it) }
                user.blog?.takeIf { it.isNotBlank() }?.let { blog ->
                    val url = if (blog.startsWith("http")) blog else "https://$blog"
                    InfoLine(Ic.Link, blog, MaterialTheme.colorScheme.primary, Modifier.clickable { uriHandler.openUri(url) })
                }
                monthYear(user.createdAt)?.let { InfoLine(Ic.History, "Joined $it") }
            }
            // Icon only: the share glyph says it all.
            Box(
                Modifier.size(44.dp).liquidGlass(CircleShape, 22.dp, rememberAmbient()).clip(CircleShape).clickable(onClick = onShare),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Ic.Share), "Share profile", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (!isMe && !user.isOrg) {
            if (following == true) {
                OutlinedButton(onClick = onToggleFollow, modifier = Modifier.fillMaxWidth()) { Text("Following") }
            } else {
                Button(onClick = onToggleFollow, enabled = following != null, modifier = Modifier.fillMaxWidth()) { Text(if (followsMe) "Follow back" else "Follow") }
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

/**
 * Account switcher: your own picture with a small chevron badge, the pattern used by Gmail, Google and GitHub
 * for "tap to change account", so it reads as switching without a label.
 */
@Composable
private fun AccountSwitcherButton(avatarUrl: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconButton(onClick = onClick) {
        Box(Modifier.size(34.dp)) {
            Avatar(avatarUrl, 30.dp, Modifier.align(Alignment.TopStart), openable = false)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHighest)
                    .border(1.dp, scheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.KeyboardArrowDown, "Switch account", Modifier.size(13.dp), tint = scheme.onSurface)
            }
        }
    }
}
