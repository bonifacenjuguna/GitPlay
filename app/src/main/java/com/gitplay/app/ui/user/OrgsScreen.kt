@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.user

import androidx.activity.compose.BackHandler
import com.gitplay.app.ui.components.approveInBrowser
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.OrgSort
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.arrangeOrgs
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.OrgsViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup

/** Organizations the signed-in user belongs to. */
@Composable
fun OrgsScreen(vm: OrgsViewModel, prefs: UserPrefs, actions: Actions) {
    // Coming back from GitHub (after installing the app on an organization) shows the new list without pulling down.
    var firstResume by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        if (firstResume) firstResume = false else vm.refresh()
    }
    val state by vm.orgs.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val pinned by prefs.pinnedOrgs.collectAsStateWithLifecycle()
    val sort by prefs.orgSort.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val selection = rememberSelection()
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val roles by vm.roles.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf<GhUser?>(null) }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val leaveScope = androidx.compose.runtime.rememberCoroutineScope()
    val myLogin = (context.applicationContext as com.gitplay.app.GitPlayApp).container.tokenStore.activeLogin.value.orEmpty()

    val all = (state as? UiState.Success)?.data.orEmpty()
    val visible = remember(all, query, sort, pinned) { arrangeOrgs(all, query, sort, pinned) }
    val picked = visible.filter { selection.has(it.login) }
    LaunchedEffect(visible) { selection.retain(visible.map { it.login }) }
    BackHandler(enabled = selection.active) { selection.clear() }

    fun link(login: String) = "https://github.com/$login"
    fun share(list: List<GhUser>) = shareText(context, list.joinToString("\n") { link(it.login) })

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val allPinned = picked.isNotEmpty() && picked.all { it.login in pinned }
                val everything = selection.count == visible.size
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (everything) selection.clear() else selection.selectAll(visible.map { it.login }) },
                    allSelected = everything,
                ) {
                    IconButton(onClick = { prefs.setOrgsPinned(picked.map { it.login }, !allPinned); selection.clear() }) {
                        Icon(painterResource(Ic.Pin), if (allPinned) "Unpin" else "Pin")
                    }
                    IconButton(onClick = { share(picked); selection.clear() }) { Icon(painterResource(Ic.Share), "Share") }
                }
            } else {
                BackTopBar(
                    "Organizations", actions.back,
                    subtitle = if (all.isEmpty()) null else plural(all.size, "organization"),
                    actions = {
                        if (all.isNotEmpty()) {
                            IconButton(onClick = { sortMenu = true }) { Icon(painterResource(Ic.Sort), "Sort") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                OrgSort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label) },
                                        trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                        onClick = { sortMenu = false; prefs.setOrgSort(s) },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (visible.isNotEmpty()) {
                                DropdownMenuItem(text = { Text("Select") }, onClick = { menu = false; selection.start(visible.first().login) })
                            }
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; settings = true })
                        }
                    },
                )
            }
        },
    ) { padding ->
        when (val s = state) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> Column(Modifier.padding(padding)) {
                if (all.size > 6) SearchField(query, { query = it }, "Filter")
                GitPullToRefresh(isRefreshing = refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (visible.isEmpty()) {
                            item {
                                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                                val container = (context.applicationContext as com.gitplay.app.GitPlayApp).container
                                val granted by container.tokenStore.scopes.collectAsStateWithLifecycle()
                                // OAuth sign-ins: either the organization permission is missing or too small (approve it),
                                // or the organization itself hasn't been granted access on GitHub's page for GitPlay.
                                // GitHub App sign-ins: the app has to be installed on the organization.
                                val oauth = granted != null
                                val approveScope = androidx.compose.runtime.rememberCoroutineScope()
                                val scopeMissing = granted?.let { !com.gitplay.app.data.OAuthScopes.covers(it, "write:org") } == true
                                val appPage = "https://github.com/settings/connections/applications/${com.gitplay.app.BuildConfig.GITHUB_CLIENT_ID}"
                                androidx.compose.foundation.layout.Column(
                                    Modifier.fillParentMaxSize(),
                                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                ) {
                                    MessageState(
                                        icon = painterResource(Ic.Org),
                                        title = if (all.isEmpty()) "No organizations found" else "Nothing matches",
                                        message = when {
                                            all.isNotEmpty() -> "Try another name."
                                            scopeMissing -> "This sign-in can only read organizations, or not at all. Approve the new permission, then choose your organizations on GitHub’s page."
                                            oauth -> "GitHub hides an organization from GitPlay until you grant it access. Open GitHub’s page for GitPlay and press Grant next to the organization, then come back."
                                            else -> "GitHub only shares an organization with GitPlay once the GitPlay app is installed on it. Install it on your organization, then pull to refresh."
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        actionLabel = when {
                                            all.isNotEmpty() -> null
                                            scopeMissing -> "Approve permission"
                                            oauth -> "Grant organization access"
                                            else -> "Install on an organization"
                                        },
                                        onAction = when {
                                            all.isNotEmpty() -> null
                                            scopeMissing -> ({ approveScope.launch { container.auth.approveInBrowser(context) { uriHandler.openUri(it) } } })
                                            oauth -> ({ uriHandler.openUri(appPage) })
                                            else -> ({ uriHandler.openUri(com.gitplay.app.ui.components.installUrl()) })
                                        },
                                    )
                                }
                            }
                        }
                        items(visible, key = { it.id }) { org ->
                            OrgRow(
                                org,
                                pinned = org.login in pinned,
                                selecting = selection.active,
                                selected = selection.has(org.login),
                                // Tapping an organization enters its Space. The profile is in the menu.
                                role = when (roles[org.login.lowercase()]) { "admin" -> "Owner"; "member" -> "Member"; else -> null },
                                onClick = { if (selection.active) selection.toggle(org.login) else actions.enterSpace(org.login) },
                                onLongClick = { if (selection.active) selection.toggle(org.login) else selection.start(org.login) },
                                menu = listOf(
                                    "Open profile" to { actions.user(org.login) },
                                    "Manage" to { actions.orgManage(org.login) },
                                    (if (org.login in pinned) "Unpin" else "Pin") to { prefs.setOrgsPinned(listOf(org.login), org.login !in pinned) },
                                    "Select" to { selection.start(org.login) },
                                    "Share" to { share(listOf(org)) },
                                    "Copy name" to { copyText(context, "Organization", org.login) },
                                    "Open on GitHub" to { uriHandler.openUri(link(org.login)) },
                                    "Leave" to { leaving = org },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    leaving?.let { org ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text("Leave ${org.login}?") },
            text = { Text("You’ll lose access to its private repositories. An owner would have to invite you back.") },
            confirmButton = {
                TextButton(onClick = {
                    leaving = null
                    vm.leave(org.login, myLogin) { error -> if (error != null) leaveScope.launch { snackbar.showSnackbar(error) } }
                }) { Text("Leave", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Keep") } },
        )
    }

    if (settings) {
        ModalBottomSheet(onDismissRequest = { settings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                Text("Organization settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
                SettingsGroup(title = "Order", footer = "Pinned organizations stay on top.") {
                    row {
                        ChoiceBlock {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OrgSort.entries.forEach { o -> FilterChip(selected = o == sort, onClick = { prefs.setOrgSort(o) }, label = { Text(o.label) }) }
                            }
                        }
                    }
                }
                SettingsGroup(title = "On GitHub", footer = "If an organization or its repositories are missing, check what GitPlay is allowed to see.") {
                    row { SettingRow(title = "Your organizations", onClick = { uriHandler.openUri("https://github.com/settings/organizations") }) }
                    row { SettingRow(title = "Installed GitHub Apps", onClick = { uriHandler.openUri("https://github.com/settings/installations") }) }
                    row { SettingRow(title = "Authorized OAuth apps", onClick = { uriHandler.openUri("https://github.com/settings/applications") }) }
                }
                SettingsGroup {
                    row {
                        SettingRow(title = "Unpin all", enabled = pinned.isNotEmpty(), onClick = { prefs.setOrgsPinned(pinned, false) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OrgRow(
    org: GhUser,
    pinned: Boolean,
    selecting: Boolean,
    selected: Boolean,
    role: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
) {
    val haptics = LocalHapticFeedback.current
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().rowRule()
            .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(start = ScreenPadding, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) SelectMark(selected)
        Avatar(org.avatarUrl, 44.dp, openable = false)
        Column(Modifier.weight(1f)) {
            Text(org.name ?: org.login, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            org.about?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (role != null) com.gitplay.app.ui.components.Tag(role)
        if (pinned) Icon(painterResource(Ic.Pin), "Pinned", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        if (!selecting) {
            Box {
                IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Options") }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    menu.forEach { (label, action) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() }) }
                }
            }
        }
    }
}
