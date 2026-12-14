@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.user

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.gitplay.app.ui.components.approveInBrowser
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.DEFAULT_PERMISSIONS
import com.gitplay.app.data.Invitee
import com.gitplay.app.data.MemberFilter
import com.gitplay.app.data.OAuthScopes
import com.gitplay.app.data.OrgMember
import com.gitplay.app.data.UiState
import com.gitplay.app.data.arrangeMembers
import com.gitplay.app.data.inviteSummary
import com.gitplay.app.data.model.GhOrgDetail
import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhTeam
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.parseInvitee
import com.gitplay.app.data.teamSlug
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.OrgManageViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.Selection
import com.gitplay.app.ui.components.SectionHeader
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.NavSetting
import com.gitplay.app.ui.settings.NoteRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting

private enum class OrgTab(val key: String, val title: String) {
    MEMBERS("members", "Members"),
    TEAMS("teams", "Teams"),
    INVITES("invites", "Invites"),
    ACCESS("access", "Access"),
    SETTINGS("settings", "Settings"),
}

/** A question asked before something that can't be taken back. */
private class Confirm(val title: String, val text: String, val action: String, val run: () -> Unit)

/** One entry of a row's menu. */
private class RowAction(val label: String, val danger: Boolean = false, val run: () -> Unit)

/** What every tab needs, so the tabs don't each take a dozen parameters. */
private class OrgUi(
    val vm: OrgManageViewModel,
    val actions: Actions,
    val owner: Boolean,
    val restricted: Boolean,
    val me: String?,
    val selection: Selection,
    val ask: (Confirm) -> Unit,
    val open: (String) -> Unit,
    val copy: (String) -> Unit,
)

/**
 * Manage one organization: its people, teams, invitations, access rules and settings.
 *
 * [embedded] is the People tab of an organization Space: no back arrow, the Space pill in the bar, room under the
 * floating navigation bar. [request] jumps to a tab ("members", "teams", "invites", "access", "settings") or, for
 * "invite", opens the invitation sheet; [onRequestHandled] is called once it has been acted on.
 */
@Composable
fun OrgManageContent(
    vm: OrgManageViewModel,
    actions: Actions,
    embedded: Boolean = false,
    request: String? = null,
    onRequestHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val container = (context.applicationContext as com.gitplay.app.GitPlayApp).container
    val approveScope = androidx.compose.runtime.rememberCoroutineScope()
    val granted by container.tokenStore.scopes.collectAsStateWithLifecycle()
    val detail by vm.detail.collectAsStateWithLifecycle()
    val role by vm.role.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val invites by vm.invites.collectAsStateWithLifecycle()
    val teams by vm.teams.collectAsStateWithLifecycle()
    val selection = rememberSelection()
    val snackbar = remember { SnackbarHostState() }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var inviteSheet by remember { mutableStateOf(false) }
    var teamSheet by remember { mutableStateOf(false) }
    var blockDialog by remember { mutableStateOf(false) }
    var profileSheet by remember { mutableStateOf(false) }
    var openTeam by remember { mutableStateOf<GhTeam?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    val tab = OrgTab.entries[tabIndex.coerceIn(0, OrgTab.entries.lastIndex)]
    val owner = role == "admin"
    val restricted = role == "member"
    val ui = OrgUi(
        vm = vm, actions = actions, owner = owner, restricted = restricted, me = vm.me, selection = selection,
        ask = { confirm = it },
        open = { actions.user(it) },
        copy = { copyText(context, "Username", it) },
    )
    val d = (detail as? UiState.Success)?.data
    val needsApproval = !restricted && granted?.let { !OAuthScopes.covers(it, "admin:org") } == true
    val memberList = (members as? UiState.Success)?.data.orEmpty()
    val inviteList = (invites as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tabIndex) { selection.clear() }
    BackHandler(enabled = selection.active) { selection.clear() }

    // Which rows "select all" can take: people other than yourself, or every pending invitation.
    val selectable: List<String> = when (tab) {
        OrgTab.MEMBERS -> memberList.map { it.user.login }.filterNot { it.equals(vm.me, ignoreCase = true) }
        OrgTab.INVITES -> inviteList.map { it.id.toString() }
        else -> emptyList()
    }

    // The bar's buttons are the same whether the screen is on its own or inside the People tab.
    val barActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                        if (owner && tab != OrgTab.SETTINGS) {
                            IconButton(onClick = {
                                when (tab) {
                                    OrgTab.TEAMS -> teamSheet = true
                                    OrgTab.ACCESS -> blockDialog = true
                                    else -> inviteSheet = true
                                }
                            }) { Icon(Icons.Default.Add, when (tab) { OrgTab.TEAMS -> "New team"; OrgTab.ACCESS -> "Block a user"; else -> "Invite" }) }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Open profile") }, onClick = { menu = false; actions.user(vm.org) })
                            DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { menu = false; uriHandler.openUri("https://github.com/${vm.org}") })
                            DropdownMenuItem(text = { Text("Copy name") }, onClick = { menu = false; copyText(context, "Organization", vm.org) })
                        }
    }

    LaunchedEffect(request) {
        val key = request ?: return@LaunchedEffect
        when (key) {
            "invite" -> { tabIndex = OrgTab.INVITES.ordinal; vm.ensure("invites"); inviteSheet = true }
            else -> OrgTab.entries.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { tabIndex = it; vm.ensure(key) }
        }
        onRequestHandled()
    }

    Scaffold(
        containerColor = if (embedded) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        contentWindowInsets = if (embedded) androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        snackbarHost = {
            SnackbarHost(
                snackbar,
                if (embedded) Modifier.padding(bottom = com.gitplay.app.ui.components.navBarClearance()) else Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            if (selection.active) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (selection.count == selectable.size) selection.clear() else selection.selectAll(selectable) },
                    allSelected = selectable.isNotEmpty() && selection.count == selectable.size,
                ) {
                    IconButton(onClick = {
                        val keys = selection.keys.toList()
                        if (tab == OrgTab.MEMBERS) {
                            confirm = Confirm(
                                "Remove ${plural(keys.size, "person", "people")}?",
                                "They lose access to the organization’s private repositories and teams. You can invite them again later.",
                                "Remove",
                            ) { vm.removeMembers(keys); selection.clear() }
                        } else {
                            confirm = Confirm(
                                "Cancel ${plural(keys.size, "invitation")}?",
                                "The invitation links stop working.",
                                "Cancel invitations",
                            ) { vm.cancelInvites(keys.mapNotNull { it.toLongOrNull() }); selection.clear() }
                        }
                    }) { Icon(Icons.Default.Delete, "Remove") }
                }
            } else if (embedded) {
                val pill = com.gitplay.app.ui.space.LocalSpacePill.current
                androidx.compose.material3.TopAppBar(
                    expandedHeight = 52.dp,
                    title = {
                        if (pill != null) pill() else Text(
                            d?.name?.takeIf { it.isNotBlank() } ?: vm.org,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    },
                    actions = barActions,
                    colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                )
            } else {
                BackTopBar(
                    d?.name?.takeIf { it.isNotBlank() } ?: vm.org, actions.back,
                    subtitle = when (role) {
                        "admin" -> "You’re an owner"
                        "member" -> "You’re a member"
                        else -> null
                    },
                    actions = barActions,
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrgTab.entries.forEachIndexed { i, t ->
                    val count = when (t) {
                        OrgTab.MEMBERS -> memberList.size.takeIf { it > 0 }
                        OrgTab.TEAMS -> (teams as? UiState.Success)?.data?.size?.takeIf { it > 0 }
                        OrgTab.INVITES -> inviteList.size.takeIf { it > 0 }
                        else -> null
                    }
                    FilterChip(
                        selected = i == tabIndex,
                        onClick = { tabIndex = i; vm.ensure(t.key) },
                        label = { Text(if (count != null) "${t.title} $count" else t.title) },
                    )
                }
            }
            if (needsApproval) {
                ApprovalNote(onApprove = { approveScope.launch { container.auth.approveInBrowser(context) { uriHandler.openUri(it) } } })
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = if (embedded) com.gitplay.app.ui.components.navBarClearance() else 0.dp)) {
                when (tab) {
                    OrgTab.MEMBERS -> MembersTab(ui, members, refreshing)
                    OrgTab.TEAMS -> TeamsTab(ui, teams, refreshing, onOpen = { openTeam = it; vm.openTeam(it.slug) }, onNew = { teamSheet = true })
                    OrgTab.INVITES -> InvitesTab(ui, invites, refreshing, onInvite = { inviteSheet = true })
                    OrgTab.ACCESS -> AccessTab(ui, refreshing)
                    OrgTab.SETTINGS -> SettingsTab(ui, d, onEditProfile = { profileSheet = true })
                }
            }
        }
    }

    if (inviteSheet) {
        InviteSheet(busy = busy, onDismiss = { inviteSheet = false }, onSend = { who, asOwner -> vm.invite(who, asOwner) { inviteSheet = false; tabIndex = OrgTab.INVITES.ordinal; vm.ensure("invites") } })
    }
    if (teamSheet) {
        NewTeamSheet(org = vm.org, busy = busy, onDismiss = { teamSheet = false }, onCreate = { n, desc, secret -> vm.createTeam(n, desc, secret) { teamSheet = false } })
    }
    openTeam?.let { team ->
        TeamMembersSheet(
            vm = vm, team = team, owner = owner,
            onDismiss = { openTeam = null; vm.closeTeam() },
            onOpenUser = { openTeam = null; vm.closeTeam(); actions.user(it) },
        )
    }
    if (blockDialog) {
        BlockDialog(busy = busy, onDismiss = { blockDialog = false }, onBlock = { vm.block(it) { blockDialog = false } })
    }
    if (profileSheet && d != null) {
        ProfileSheet(d, busy, onDismiss = { profileSheet = false }) { n, desc, company, blog, loc, mail, tw ->
            vm.saveProfile(n, desc, company, blog, loc, mail, tw) { profileSheet = false }
        }
    }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(c.title) },
            text = { Text(c.text) },
            confirmButton = {
                TextButton(onClick = { confirm = null; c.run() }) { Text(c.action, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep") } },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Tabs
// ---------------------------------------------------------------------------------------------

@Composable
private fun ApprovalNote(onApprove: () -> Unit) {
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Changing members and settings needs one more permission.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onApprove) { Text("Approve") }
        }
    }
}

@Composable
private fun MembersTab(ui: OrgUi, state: UiState<List<OrgMember>>, refreshing: Boolean) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by remember { mutableStateOf(MemberFilter.ALL) }
    when (state) {
        UiState.Loading -> LoadingState()
        is UiState.Error -> ErrorState(state.message, ui.vm::loadMembers)
        is UiState.Success -> {
            val visible = remember(state.data, query, filter) { arrangeMembers(state.data, query, filter) }
            LaunchedEffect(visible) { ui.selection.retain(visible.map { it.user.login }) }
            Column(Modifier.fillMaxSize()) {
                if (state.data.size > 6) SearchField(query, { query = it }, "Filter people")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MemberFilter.entries.forEach { f ->
                        FilterChip(selected = f == filter, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
                GitPullToRefresh(isRefreshing = refreshing, onRefresh = { ui.vm.refresh("members") }, modifier = Modifier.weight(1f)) {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (visible.isEmpty()) {
                            item { MessageState(painterResource(Ic.People), "No one here", "Try another name or filter.") }
                        }
                        items(visible, key = { it.user.login }) { m ->
                            val login = m.user.login
                            val self = login.equals(ui.me, ignoreCase = true)
                            val canPick = ui.owner && !self
                            PersonRow(
                                user = m.user,
                                tags = buildList { if (m.owner) add("Owner"); if (self) add("You") },
                                subtitle = null,
                                selecting = ui.selection.active,
                                selected = ui.selection.has(login),
                                onClick = {
                                    if (ui.selection.active) { if (canPick) ui.selection.toggle(login) } else ui.open(login)
                                },
                                onLongClick = { if (canPick) { if (ui.selection.active) ui.selection.toggle(login) else ui.selection.start(login) } },
                                menu = buildList {
                                    add(RowAction("Open profile") { ui.open(login) })
                                    if (canPick) {
                                        add(RowAction(if (m.owner) "Make member" else "Make owner") { ui.vm.setOwner(login, !m.owner) })
                                        add(RowAction("Select") { ui.selection.start(login) })
                                    }
                                    add(RowAction("Copy username") { ui.copy(login) })
                                    if (canPick) {
                                        add(RowAction("Remove from organization", danger = true) {
                                            ui.ask(Confirm(
                                                "Remove $login?",
                                                "They lose access to the organization’s private repositories and teams. You can invite them again later.",
                                                "Remove",
                                            ) { ui.vm.removeMembers(listOf(login)) })
                                        })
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

@Composable
private fun TeamsTab(ui: OrgUi, state: UiState<List<GhTeam>>, refreshing: Boolean, onOpen: (GhTeam) -> Unit, onNew: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    when (state) {
        UiState.Loading -> LoadingState()
        is UiState.Error -> ErrorState(state.message, ui.vm::loadTeams)
        is UiState.Success -> GitPullToRefresh(isRefreshing = refreshing, onRefresh = { ui.vm.refresh("teams") }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (state.data.isEmpty()) {
                    item {
                        MessageState(
                            painterResource(Ic.People), "No teams yet",
                            "Teams group people so you can give them access to repositories together.",
                            actionLabel = if (ui.owner) "New team" else null,
                            onAction = if (ui.owner) onNew else null,
                        )
                    }
                }
                items(state.data, key = { it.id }) { team ->
                    TextRow(
                        title = team.name,
                        subtitle = team.description?.takeIf { it.isNotBlank() },
                        tag = if (team.privacy == "secret") "Secret" else null,
                        icon = Ic.People,
                        onClick = { onOpen(team) },
                        menu = buildList {
                            add(RowAction("Members") { onOpen(team) })
                            if (team.htmlUrl.isNotBlank()) add(RowAction("Open on GitHub") { uriHandler.openUri(team.htmlUrl) })
                            if (ui.owner) {
                                add(RowAction("Delete team", danger = true) {
                                    ui.ask(Confirm(
                                        "Delete ${team.name}?",
                                        "The team and its repository access are removed. People stay in the organization.",
                                        "Delete",
                                    ) { ui.vm.deleteTeam(team.slug) })
                                })
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InvitesTab(ui: OrgUi, state: UiState<List<GhOrgInvite>>, refreshing: Boolean, onInvite: () -> Unit) {
    if (ui.restricted) {
        MessageState(painterResource(Ic.Lock), "Owners only", "Only organization owners can see pending invitations.")
        return
    }
    when (state) {
        UiState.Loading -> LoadingState()
        is UiState.Error -> ErrorState(state.message, ui.vm::loadInvites)
        is UiState.Success -> {
            LaunchedEffect(state.data) { ui.selection.retain(state.data.map { it.id.toString() }) }
            GitPullToRefresh(isRefreshing = refreshing, onRefresh = { ui.vm.refresh("invites") }, modifier = Modifier.fillMaxSize()) {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (state.data.isEmpty()) {
                        item {
                            MessageState(
                                painterResource(Ic.Mail), "No pending invitations",
                                "People you invite show up here until they accept.",
                                actionLabel = if (ui.owner) "Invite someone" else null,
                                onAction = if (ui.owner) onInvite else null,
                            )
                        }
                    }
                    items(state.data, key = { it.id }) { invite ->
                        val key = invite.id.toString()
                        val name = invite.login ?: invite.email ?: "Unknown"
                        TextRow(
                            title = name,
                            subtitle = inviteSummary(invite),
                            tag = null,
                            icon = if (invite.email != null) Ic.Mail else null,
                            selecting = ui.selection.active,
                            selected = ui.selection.has(key),
                            onClick = {
                                if (ui.selection.active) ui.selection.toggle(key) else invite.login?.let { ui.open(it) }
                            },
                            onLongClick = { if (ui.owner) { if (ui.selection.active) ui.selection.toggle(key) else ui.selection.start(key) } },
                            menu = buildList {
                                add(RowAction("Copy ${if (invite.email != null) "email" else "username"}") { ui.copy(name) })
                                if (ui.owner) {
                                    add(RowAction("Select") { ui.selection.start(key) })
                                    add(RowAction("Cancel invitation", danger = true) { ui.vm.cancelInvites(listOf(invite.id)) })
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessTab(ui: OrgUi, refreshing: Boolean) {
    if (ui.restricted) {
        MessageState(painterResource(Ic.Lock), "Owners only", "Only organization owners can see outside collaborators and blocked users.")
        return
    }
    val outside by ui.vm.outside.collectAsStateWithLifecycle()
    val blocked by ui.vm.blocked.collectAsStateWithLifecycle()
    GitPullToRefresh(isRefreshing = refreshing, onRefresh = { ui.vm.refresh("access") }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SectionHeader("Outside collaborators") }
            when (val s = outside) {
                UiState.Loading -> item { LoadingState(Modifier.padding(24.dp)) }
                is UiState.Error -> item { Text(s.message, Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp), color = MaterialTheme.colorScheme.error) }
                is UiState.Success -> {
                    if (s.data.isEmpty()) item { QuietText("People who can reach a repository without being members appear here.") }
                    items(s.data, key = { "o" + it.login }) { u ->
                        PersonRow(
                            user = u, tags = emptyList(), subtitle = null, selecting = false, selected = false,
                            onClick = { ui.open(u.login) }, onLongClick = {},
                            menu = buildList {
                                add(RowAction("Open profile") { ui.open(u.login) })
                                if (ui.owner) {
                                    add(RowAction("Remove from all repositories", danger = true) {
                                        ui.ask(Confirm(
                                            "Remove ${u.login}?",
                                            "They lose access to every repository in the organization.",
                                            "Remove",
                                        ) { ui.vm.removeOutside(u.login) })
                                    })
                                }
                            },
                        )
                    }
                }
            }
            item { SectionHeader("Blocked users") }
            when (val s = blocked) {
                UiState.Loading -> item { LoadingState(Modifier.padding(24.dp)) }
                is UiState.Error -> item { Text(s.message, Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp), color = MaterialTheme.colorScheme.error) }
                is UiState.Success -> {
                    if (s.data.isEmpty()) item { QuietText("Blocked people can’t interact with the organization’s repositories. Use + to block someone.") }
                    items(s.data, key = { "b" + it.login }) { u ->
                        PersonRow(
                            user = u, tags = emptyList(), subtitle = null, selecting = false, selected = false,
                            onClick = { ui.open(u.login) }, onLongClick = {},
                            menu = buildList {
                                add(RowAction("Open profile") { ui.open(u.login) })
                                if (ui.owner) add(RowAction("Unblock") { ui.vm.unblock(u.login) })
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(ui: OrgUi, detail: GhOrgDetail?, onEditProfile: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val publicMember by ui.vm.publicMember.collectAsStateWithLifecycle()
    val busy by ui.vm.busy.collectAsStateWithLifecycle()
    val org = ui.vm.org
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
        SettingsGroup(title = "Profile", footer = "The name, description and links people see on the organization’s page.") {
            if (ui.owner) row { NavSetting(title = "Edit organization profile", subtitle = detail?.name ?: org, onClick = onEditProfile) }
        }
        if (ui.owner && detail?.defaultRepositoryPermission != null) {
            SettingsGroup(title = "Repositories", footer = "Applies to every repository in the organization. Repositories can still give someone more access.") {
                row {
                    ChoiceBlock(title = "Default permission", description = "What every member can do on every repository.") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DEFAULT_PERMISSIONS.forEach { (key, label) ->
                                FilterChip(
                                    selected = detail.defaultRepositoryPermission == key,
                                    onClick = { if (detail.defaultRepositoryPermission != key) ui.vm.setDefaultPermission(key) },
                                    enabled = !busy,
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                row {
                    SwitchSetting(
                        title = "Members can create repositories",
                        subtitle = "Turn off so only owners can create them.",
                        checked = detail.membersCanCreateRepositories ?: true,
                        enabled = !busy,
                        onChange = { ui.vm.setMembersCanCreate(it) },
                    )
                }
            }
        }
        SettingsGroup(title = "Your membership") {
            row {
                SwitchSetting(
                    title = "Show me on the organization’s page",
                    subtitle = "Other people can see that you belong to $org.",
                    checked = publicMember == true,
                    enabled = publicMember != null && !busy,
                    onChange = { ui.vm.setPublicMembership(it) },
                )
            }
            row {
                NavSetting(
                    title = "Leave organization",
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = {
                        ui.ask(Confirm(
                            "Leave $org?",
                            "You lose access to its private repositories and teams. An owner has to invite you back. The last owner can’t leave.",
                            "Leave",
                        ) { ui.vm.leave { ui.actions.back() } })
                    },
                )
            }
        }
        SettingsGroup(title = "On GitHub", footer = "Billing, security rules, apps and webhooks are managed on GitHub.") {
            if (detail?.twoFactorRequired != null) {
                row {
                    NavSetting(
                        title = "Two-factor authentication", value = if (detail.twoFactorRequired == true) "Required" else "Not required",
                        external = true, onClick = { uriHandler.openUri("https://github.com/organizations/$org/settings/security") },
                    )
                }
            }
            row { NavSetting(title = "Organization settings", external = true, onClick = { uriHandler.openUri("https://github.com/organizations/$org/settings/profile") }) }
            row { NavSetting(title = "People", external = true, onClick = { uriHandler.openUri("https://github.com/orgs/$org/people") }) }
            row { NavSetting(title = "Audit log", external = true, onClick = { uriHandler.openUri("https://github.com/organizations/$org/settings/audit-log") }) }
            row { NavSetting(title = "GitHub Apps and OAuth apps", external = true, onClick = { uriHandler.openUri("https://github.com/organizations/$org/settings/installations") }) }
        }
        if (!ui.owner) {
            SettingsGroup { row { NoteRow("Only owners can change this organization’s profile, people and rules.") } }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Rows
// ---------------------------------------------------------------------------------------------

@Composable
private fun QuietText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
    )
}

@Composable
private fun RowMenu(menu: List<RowAction>) {
    if (menu.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            menu.forEach { a ->
                DropdownMenuItem(
                    text = { Text(a.label, color = if (a.danger) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified) },
                    onClick = { open = false; a.run() },
                )
            }
        }
    }
}

/** A person: avatar, username and small tags (Owner, You). */
@Composable
private fun PersonRow(
    user: GhUser,
    tags: List<String>,
    subtitle: String?,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    menu: List<RowAction>,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().rowRule()
            .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(start = ScreenPadding, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) SelectMark(selected)
        Avatar(user.avatarUrl, 40.dp, openable = false)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(user.login, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                tags.forEach { Tag(it) }
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!selecting) RowMenu(menu)
    }
}

/** A row with a title, a line under it and an icon instead of an avatar: teams and invitations. */
@Composable
private fun TextRow(
    title: String,
    subtitle: String?,
    tag: String?,
    icon: Int?,
    onClick: () -> Unit,
    menu: List<RowAction>,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().rowRule()
            .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(start = ScreenPadding, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) SelectMark(selected)
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Icon(Icons.Default.Person, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (tag != null) Tag(tag)
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!selecting) RowMenu(menu)
    }
}

// ---------------------------------------------------------------------------------------------
// Sheets and dialogs
// ---------------------------------------------------------------------------------------------

@Composable
private fun OrgSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(horizontal = ScreenPadding).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun InviteSheet(busy: Boolean, onDismiss: () -> Unit, onSend: (who: String, owner: Boolean) -> Unit) {
    var who by remember { mutableStateOf("") }
    var asOwner by remember { mutableStateOf(false) }
    val parsed = parseInvitee(who)
    OrgSheet("Invite to organization", onDismiss) {
        OutlinedTextField(
            who, { who = it }, label = { Text("Username or email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            isError = who.isNotBlank() && parsed == null,
            supportingText = {
                Text(
                    when {
                        who.isBlank() -> "A GitHub username sends an invitation on GitHub; an email address sends it by email."
                        parsed == null -> "That doesn’t look like a username or an email address."
                        parsed is Invitee.Email -> "An invitation will be emailed."
                        else -> "GitHub will invite @${(parsed as Invitee.Username).login}."
                    },
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None),
        )
        ChoiceBlockLite("Role") {
            FilterChip(selected = !asOwner, onClick = { asOwner = false }, label = { Text("Member") })
            FilterChip(selected = asOwner, onClick = { asOwner = true }, label = { Text("Owner") })
        }
        if (asOwner) {
            Text("Owners can change settings, remove people and delete teams.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { onSend(who, asOwner) }, enabled = parsed != null && !busy, modifier = Modifier.fillMaxWidth()) { Text("Send invitation") }
    }
}

@Composable
private fun ChoiceBlockLite(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun NewTeamSheet(org: String, busy: Boolean, onDismiss: () -> Unit, onCreate: (name: String, description: String, secret: Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf(false) }
    OrgSheet("New team", onDismiss) {
        OutlinedTextField(
            name, { name = it }, label = { Text("Team name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            supportingText = { if (name.isNotBlank()) Text("github.com/orgs/$org/teams/${teamSlug(name)}") },
        )
        OutlinedTextField(
            description, { description = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ChoiceBlockLite("Who can see this team") {
            FilterChip(selected = !secret, onClick = { secret = false }, label = { Text("Every member") })
            FilterChip(selected = secret, onClick = { secret = true }, label = { Text("Only its members") })
        }
        Button(onClick = { onCreate(name, description, secret) }, enabled = teamSlug(name).isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Create team")
        }
    }
}

@Composable
private fun TeamMembersSheet(vm: OrgManageViewModel, team: GhTeam, owner: Boolean, onDismiss: () -> Unit, onOpenUser: (String) -> Unit) {
    val state by vm.teamMembers.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var add by remember { mutableStateOf("") }
    OrgSheet(team.name, onDismiss) {
        team.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (owner) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    add, { add = it }, label = { Text("Add by username") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None),
                )
                Button(
                    onClick = { vm.addToTeam(add) { add = "" } },
                    enabled = parseInvitee(add) is Invitee.Username && !busy,
                ) { Text("Add") }
            }
        }
        when (val s = state) {
            UiState.Loading -> LoadingState(Modifier.padding(16.dp))
            is UiState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
            is UiState.Success -> {
                Text(plural(s.data.size, "member"), style = MaterialTheme.typography.titleSmall)
                if (s.data.isEmpty()) QuietText("Nobody is on this team yet.")
                s.data.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().combinedClickable(onClick = { onOpenUser(u.login) }).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(u.avatarUrl, 36.dp, openable = false)
                        Text(u.login, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (owner) IconButton(onClick = { vm.removeFromTeam(u.login) }, enabled = !busy) { Icon(Icons.Default.Delete, "Remove from team") }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockDialog(busy: Boolean, onDismiss: () -> Unit, onBlock: (String) -> Unit) {
    var who by remember { mutableStateOf("") }
    val parsed = parseInvitee(who) as? Invitee.Username
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block a user") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("They can’t interact with the organization’s repositories, and any access they had is removed.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    who, { who = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None),
                )
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let { onBlock(it.login) } }, enabled = parsed != null && !busy) { Text("Block", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ProfileSheet(
    d: GhOrgDetail,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, company: String, blog: String, location: String, email: String, twitter: String) -> Unit,
) {
    var name by remember { mutableStateOf(d.name.orEmpty()) }
    var description by remember { mutableStateOf(d.description.orEmpty()) }
    var company by remember { mutableStateOf(d.company.orEmpty()) }
    var blog by remember { mutableStateOf(d.blog.orEmpty()) }
    var location by remember { mutableStateOf(d.location.orEmpty()) }
    var email by remember { mutableStateOf(d.email.orEmpty()) }
    var twitter by remember { mutableStateOf(d.twitter.orEmpty()) }
    val changed = name != d.name.orEmpty() || description != d.description.orEmpty() || company != d.company.orEmpty() ||
        blog != d.blog.orEmpty() || location != d.location.orEmpty() || email != d.email.orEmpty() || twitter != d.twitter.orEmpty()
    OrgSheet("Organization profile", onDismiss) {
        OutlinedTextField(name, { name = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        OutlinedTextField(company, { company = it }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            blog, { blog = it }, label = { Text("Website") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(location, { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            email, { email = it }, label = { Text("Public email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        OutlinedTextField(twitter, { twitter = it }, label = { Text("X / Twitter username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { onSave(name, description, company, blog, location, email, twitter) },
            enabled = changed && !busy, modifier = Modifier.fillMaxWidth(),
        ) { Text("Save profile") }
    }
}
