@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.gitplay.app.ui.home

import com.gitplay.app.R
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRail
import androidx.compose.foundation.layout.wrapContentWidth
import com.gitplay.app.ui.components.ReadableWidth
import com.gitplay.app.ui.components.useSideRail
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import com.gitplay.app.ui.components.AutoRefresh
import com.gitplay.app.ui.components.belowOfflineBanner
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.gitplay.app.data.server
import com.gitplay.app.data.webBase
import com.gitplay.app.data.Account
import com.gitplay.app.ui.components.plural
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.ExploreViewModel
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.WorkKind
import com.gitplay.app.ui.WorkRole
import com.gitplay.app.ui.WorkViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.FloatingNavBar
import com.gitplay.app.ui.components.NavBarItem
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.installUrl
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.tween
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gitplay.app.data.Space
import com.gitplay.app.data.SpaceOrg
import com.gitplay.app.data.SpaceRequest
import com.gitplay.app.data.SpaceTarget
import com.gitplay.app.ui.OrgManageViewModel
import com.gitplay.app.ui.space.LocalSpacePill
import com.gitplay.app.ui.space.PulseScreen
import com.gitplay.app.ui.space.PulseViewModel
import com.gitplay.app.ui.space.RingAvatar
import com.gitplay.app.ui.space.SpacePill
import com.gitplay.app.ui.space.SpaceSheet
import com.gitplay.app.ui.space.accentColorFor
import com.gitplay.app.ui.space.spaceWash
import com.gitplay.app.ui.user.OrgManageContent

private enum class Tab(val label: String, val icon: @Composable () -> Painter) {
    HOME("Home", { rememberVectorPainter(Icons.Default.Home) }),
    REPOS("Repos", { painterResource(Ic.Book) }),
    WORK("Work", { painterResource(Ic.Work) }),
    EXPLORE("Explore", { painterResource(Ic.Explore) }),
    /** Only inside an organization Space: members, teams, invitations. */
    PEOPLE("People", { painterResource(Ic.People) }),
}

/** The signed-in shell: navigation drawer (hamburger) + bottom bar with the main tabs (a fifth, People, inside an organization). */
@Composable
fun HomeShell(
    main: MainViewModel,
    explore: ExploreViewModel,
    work: WorkViewModel,
    prefs: UserPrefs,
    actions: Actions,
    commands: kotlinx.coroutines.flow.MutableStateFlow<com.gitplay.app.data.LaunchTarget?>,
) {
    // The hamburger lives on the start screen only, so it follows the "Start screen" setting live.
    val startIndex = prefs.startTab.collectAsStateWithLifecycle().value.ordinal
    var tabIndex by rememberSaveable { mutableIntStateOf(prefs.startTab.value.ordinal) }
    val rail = useSideRail()
    val spaces = main.spaces
    val space by spaces.current.collectAsStateWithLifecycle()
    val orgsState by spaces.orgs.collectAsStateWithLifecycle()
    val recentOrgs by spaces.recents.collectAsStateWithLifecycle()
    val pinnedOrgs by prefs.pinnedOrgs.collectAsStateWithLifecycle()
    val orgInfo: SpaceOrg? = (space as? Space.Org)?.let { s ->
        orgsState.orgs.firstOrNull { it.login.equals(s.login, ignoreCase = true) } ?: SpaceOrg(s.login)
    }
    // Inside an organization there is a fifth tab. A tab that does not exist in the new Space falls back to Home.
    val tabs = remember(space) { if (space is Space.Org) Tab.entries.toList() else Tab.entries.filter { it != Tab.PEOPLE } }
    val navItems = remember(tabs) { tabs.map { NavBarItem(it.label, it.icon) } }
    val accent = accentColorFor(space)
    var spaceSheet by remember { mutableStateOf(false) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val menuFor: (Int) -> (() -> Unit)? = { index -> if (index == startIndex) openMenu else null }
    val uriHandler = LocalUriHandler.current
    val userState by main.user.collectAsStateWithLifecycle()
    val me = (userState as? UiState.Success)?.data
    val accounts by main.accounts.collectAsStateWithLifecycle()
    val activeLogin by main.activeLogin.collectAsStateWithLifecycle()
    val bookmarks by prefs.bookmarks.collectAsStateWithLifecycle()
    val newDownloads by com.gitplay.app.ui.downloads.Downloads.unseen.collectAsStateWithLifecycle()
    val finishedRuns by prefs.recentRuns.collectAsStateWithLifecycle()
    val inboxMarks by prefs.inboxMarks.collectAsStateWithLifecycle()
    val unread = remember(finishedRuns, inboxMarks) {
        finishedRuns.count { inboxMarks.isUnread("run-${it.runId}", it.at) && !inboxMarks.isCleared("run-${it.runId}", it.at) }
    }
    var accountSheet by remember { mutableStateOf(false) }
    var createKind by remember { mutableStateOf<CreateKind?>(null) }
    var newFile by remember { mutableStateOf(false) }
    // The create flows pick from the repositories of the current Space only.
    val reposState by main.spaceRepos.collectAsStateWithLifecycle()
    val counts by main.spaceCounts.collectAsStateWithLifecycle()
    val appContext = LocalContext.current
    val container = (appContext.applicationContext as com.gitplay.app.GitPlayApp).container
    val providerAccounts by container.providers.accounts.collectAsStateWithLifecycle()
    val waitingReviews by container.pipelines.reviews.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var peopleRequest by remember { mutableStateOf<String?>(null) }

    // Notices ("You’re no longer in X"), a tick and a short fade when the Space changes, a closed drawer, and a tab that exists.
    LaunchedEffect(Unit) {
        spaces.notices.collect { android.widget.Toast.makeText(appContext, it, android.widget.Toast.LENGTH_LONG).show() }
    }
    val fade = remember { Animatable(1f) }
    val firstSpace = remember { booleanArrayOf(true) }
    LaunchedEffect(space) {
        if (tabIndex >= tabs.size) tabIndex = Tab.HOME.ordinal
        drawer.close()
        if (firstSpace[0]) { firstSpace[0] = false; return@LaunchedEffect }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val animationsOff = android.provider.Settings.Global.getFloat(appContext.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!animationsOff) {
            fade.snapTo(0.35f)
            fade.animateTo(1f, tween(260))
        }
    }
    val spaceRequest by spaces.request.collectAsStateWithLifecycle()
    LaunchedEffect(spaceRequest) {
        val req = spaceRequest ?: return@LaunchedEffect
        spaces.consumeRequest()
        when (req.target) {
            SpaceTarget.HOME -> tabIndex = Tab.HOME.ordinal
            SpaceTarget.PEOPLE -> { tabIndex = Tab.PEOPLE.ordinal; peopleRequest = req.section ?: "members" }
        }
        drawer.close()
    }
    val pulse: PulseViewModel? = (space as? Space.Org)?.let { s ->
        viewModel<PulseViewModel>(
            key = "pulse-${s.login}",
            factory = viewModelFactory { initializer { PulseViewModel(container.gitHub, s.login) { main.spaceRepos.value.repos } } },
        )
    }
    // Work shortcuts switch tab, so unlike the other menu items they close the menu.
    val openWork: (WorkKind, WorkRole) -> Unit = { kind, role ->
        work.show(kind, role)
        tabIndex = Tab.WORK.ordinal
        scope.launch { drawer.close() }
    }


    val openStudio: () -> Unit = {
        work.showStudio()
        tabIndex = Tab.WORK.ordinal
        scope.launch { drawer.close() }
    }

    // Repository access lives on GitHub. Remember that we sent the user there so we reload when they come back.
    val openAccess: () -> Unit = {
        main.markInstallOpened()
        uriHandler.openUri(installUrl())
    }
    val promptInstall by main.installPrompt.collectAsStateWithLifecycle()
    LaunchedEffect(promptInstall) {
        if (promptInstall) {
            main.consumeInstallPrompt()
            openAccess()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { main.onAppResumed() }
    // An app shortcut or widget asked Home to open something.
    val command by commands.collectAsStateWithLifecycle()
    LaunchedEffect(command) {
        val target = command ?: return@LaunchedEffect
        commands.value = null
        // Shortcut and widget labels and counts are personal, so they always land in Personal.
        spaces.enter(Space.Personal)
        when (target) {
            com.gitplay.app.data.LaunchTarget.ASSIGNED -> { work.show(WorkKind.ISSUES, WorkRole.ASSIGNED); tabIndex = Tab.WORK.ordinal }
            com.gitplay.app.data.LaunchTarget.REVIEWS -> { work.show(WorkKind.PULLS, WorkRole.REVIEW); tabIndex = Tab.WORK.ordinal }
            com.gitplay.app.data.LaunchTarget.NEW_ISSUE -> createKind = CreateKind.ISSUE
            com.gitplay.app.data.LaunchTarget.INBOX -> actions.inbox()
            com.gitplay.app.data.LaunchTarget.STUDIO -> { work.showStudio(); tabIndex = Tab.WORK.ordinal }
            com.gitplay.app.data.LaunchTarget.NEW_FILE -> newFile = true
        }
        scope.launch { drawer.close() }
    }
    // Auto refresh: only what changes while you watch (counters, repositories, the open Work list).
    // Explore is public trending, so it is left alone. Seconds are set in Settings.
    val autoSeconds by prefs.autoRefreshSeconds.collectAsStateWithLifecycle()
    AutoRefresh(autoSeconds, key = tabIndex to space.key()) {
        when (tabs.getOrElse(tabIndex) { Tab.HOME }) {
            Tab.HOME -> { main.refreshQuietly(); pulse?.refresh() }
            Tab.PEOPLE -> Unit
            Tab.REPOS -> main.refreshQuietly(reposNow = true)
            Tab.WORK -> { main.refreshQuietly(); work.refreshQuietly() }
            Tab.EXPLORE -> Unit
        }
    }
    // Explore quietly picks up new trending repositories now and then. Nothing on screen shows that it happened.
    AutoRefresh(if (tabs.getOrNull(tabIndex) == Tab.EXPLORE) 45 else 0, key = tabIndex) { explore.autoRefresh() }
    // Leave the drawer open when an item is chosen. The drawer's state survives navigation, so pressing back
    // from Starred / Organizations / Settings / a profile lands on the menu exactly as you left it.
    val fromMenu: (() -> Unit) -> Unit = { action -> action() }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && tabIndex != startIndex) { tabIndex = startIndex }

    val backdrop = rememberGraphicsLayer()
    val tabState = rememberSaveableStateHolder()
    val ambient = rememberAmbient()
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = tabIndex == startIndex || drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp * 0.8f, 300.dp)).liquidGlass(
                    RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp), 28.dp, ambient,
                    blur = 14.dp, tint = 0.88f,
                ),
                drawerContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        if (orgInfo != null) SpaceDrawerBanner(
                            org = orgInfo, myLogin = me?.login ?: activeLogin.orEmpty(), accent = accent,
                            onSwitch = { spaceSheet = true },
                        ) else DrawerItem("Switch space", painterResource(Ic.Org)) { spaceSheet = true }
                        DrawerHeader(
                            user = me,
                            others = accounts.filterNot { it.login.equals(activeLogin ?: me?.login, ignoreCase = true) },
                            onProfile = { me?.let { u -> fromMenu { actions.user(u.login) } } },
                            onSwitch = { accountSheet = true },
                        )

                        DrawerLabel("Library")
                        if (space == Space.Personal) DrawerItem("Starred", painterResource(R.drawable.ic_menu_star)) { fromMenu(actions.starred) }
                        DrawerItem("Bookmarks", painterResource(Ic.BookmarkOutline), badge = bookmarks.size.takeIf { it > 0 }?.toString()) { fromMenu(actions.bookmarks) }
                        DrawerItem("Recent", painterResource(Ic.History)) { fromMenu(actions.recent) }
                        DrawerItem("Studio", painterResource(Ic.Code)) { openStudio() }
                        if (space == Space.Personal) DrawerItem("Gists", painterResource(R.drawable.ic_menu_gist)) { fromMenu(actions.gists) }
                        DrawerItem("Projects", painterResource(R.drawable.ic_menu_project)) { fromMenu(actions.projects) }
                        DrawerItem("Organizations", painterResource(com.gitplay.app.ui.components.Ic.Org)) { fromMenu(actions.orgs) }

                        DrawerLabel("Create")
                        DrawerItem("New repository", painterResource(R.drawable.ic_menu_new_repo)) { fromMenu(actions.newRepo) }
                        DrawerItem("New file", painterResource(Ic.FilePlus)) { newFile = true }
                        DrawerItem("New issue", painterResource(R.drawable.ic_menu_new_issue)) { createKind = CreateKind.ISSUE }
                        DrawerItem("New pull request", painterResource(Ic.Pull)) { createKind = CreateKind.PULL }
                        DrawerItem("New branch", painterResource(Ic.Branch)) { createKind = CreateKind.BRANCH }
                        DrawerItem("Upload files", painterResource(Ic.Upload)) { createKind = CreateKind.UPLOAD }

                        DrawerLabel("Activity")
                        DrawerItem(
                            "Notifications", painterResource(Ic.BellOutline),
                            badge = unread.takeIf { it > 0 }?.let { if (it > 9) "9+" else it.toString() }, highlight = true,
                        ) { fromMenu(actions.notifications) }
                        DrawerItem(
                            "Assigned to me", painterResource(R.drawable.ic_menu_assigned),
                            badge = counts.assigned?.takeIf { it > 0 }?.toString(),
                        ) { openWork(WorkKind.ISSUES, WorkRole.ASSIGNED) }
                        DrawerItem(
                            "Review requests", painterResource(R.drawable.ic_menu_review),
                            badge = counts.reviews?.takeIf { it > 0 }?.toString(),
                        ) { openWork(WorkKind.PULLS, WorkRole.REVIEW) }
                        if (providerAccounts.isNotEmpty()) DrawerItem("All accounts", painterResource(Ic.Org), badge = waitingReviews.size.takeIf { it > 0 }?.toString()) { fromMenu(actions.allAccounts) }
                        DrawerItem(
                            "Files",
                            painterResource(Ic.Folder),
                            badge = newDownloads.takeIf { it > 0 }?.toString(),
                            highlight = true,
                        ) { fromMenu(actions.downloads) }
                        if (space == Space.Personal) DrawerItem("Statistics", painterResource(Ic.Stats)) { fromMenu(actions.stats) }

                        DrawerLabel("App")
                        DrawerItem("Settings", painterResource(R.drawable.ic_menu_settings)) { fromMenu(actions.settings) }
                        DrawerItem("Feedback", painterResource(Ic.Feedback)) { fromMenu(actions.feedback) }
                        DrawerItem("About", painterResource(R.drawable.ic_menu_info)) { fromMenu(actions.about) }
                        Text(
                            "GitPlay v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 22.dp),
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            topBar = { com.gitplay.app.ui.components.OfflineBanner() },
        ) { padding ->
            val pill: @Composable () -> Unit = {
                SpacePill(
                    space = space,
                    label = orgInfo?.login ?: "You",
                    avatarUrl = orgInfo?.avatarUrl ?: me?.avatarUrl.orEmpty(),
                    accent = accent,
                    onClick = { spaceSheet = true },
                    onLongClick = { spaces.swapBack() },
                )
            }
            Box(Modifier.fillMaxSize().padding(padding)
                .belowOfflineBanner()
                .spaceWash(space, accent)
                .drawBehind { ambient(androidx.compose.ui.geometry.Offset.Zero) }) {
                CompositionLocalProvider(LocalSpacePill provides pill) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(
                        background = androidx.compose.ui.graphics.Color.Transparent,
                        surface = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                ) {
                TabHost(
                    selected = tabIndex,
                    count = tabs.size,
                    modifier = Modifier.fillMaxSize().padding(start = if (rail) 80.dp else 0.dp)
                        .wrapContentWidth().widthIn(max = ReadableWidth).fillMaxSize()
                        .graphicsLayer { alpha = fade.value; translationY = (1f - fade.value) * 8.dp.toPx() }
                        .drawWithContent {
                        backdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(backdrop)
                    },
                ) { index ->
                    // The Space is part of the key: one Space's scroll position or filter never shows up in another.
                    if (index < tabs.size) tabState.SaveableStateProvider("${space.key()}#$index") { when (tabs[index]) {
                        Tab.HOME -> if (orgInfo != null && pulse != null) PulseScreen(
                            vm = main,
                            pulse = pulse,
                            org = orgInfo,
                            myLogin = me?.login ?: activeLogin.orEmpty(),
                            actions = actions,
                            onMenu = menuFor(Tab.HOME.ordinal),
                            onOpenWork = { kind, role ->
                                work.show(kind, role)
                                tabIndex = Tab.WORK.ordinal
                            },
                            onNewRepo = { actions.newRepo() },
                            onInvite = { tabIndex = Tab.PEOPLE.ordinal; peopleRequest = "invite" },
                            onTeams = { tabIndex = Tab.PEOPLE.ordinal; peopleRequest = "teams" },
                        ) else DashboardScreen(
                            vm = main,
                            actions = actions,
                            onMenu = menuFor(Tab.HOME.ordinal),
                            onOpenWork = { kind, role ->
                                work.show(kind, role)
                                tabIndex = Tab.WORK.ordinal
                            },
                            onSearch = {
                                explore.requestSearchFocus()
                                tabIndex = Tab.EXPLORE.ordinal
                            },
                            onOpenRepos = { tabIndex = Tab.REPOS.ordinal },
                        )
                        Tab.REPOS -> ReposScreen(vm = main, actions = actions, onMenu = menuFor(Tab.REPOS.ordinal), onManageAccess = openAccess)
                        Tab.WORK -> WorkScreen(vm = work, actions = actions, onMenu = menuFor(Tab.WORK.ordinal))
                        Tab.EXPLORE -> ExploreScreen(vm = explore, actions = actions, onMenu = menuFor(Tab.EXPLORE.ordinal))
                        Tab.PEOPLE -> (space as? Space.Org)?.let { s ->
                            val peopleVm: OrgManageViewModel = viewModel(
                                key = "people-${s.login}",
                                factory = viewModelFactory { initializer { OrgManageViewModel(container.gitHub, s.login, me?.login ?: activeLogin) } },
                            )
                            OrgManageContent(
                                vm = peopleVm,
                                actions = actions,
                                embedded = true,
                                request = peopleRequest,
                                onRequestHandled = { peopleRequest = null },
                            )
                        }
                    } }
                }
                }
                }
                // Overlaid, not a Scaffold bottom bar: lists scroll behind the floating pill.
                if (rail) NavigationRail(
                    Modifier.align(Alignment.CenterStart),
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    windowInsets = WindowInsets(0),
                    header = {
                        // The pill's twin on wide screens: tap switches Space, long-press swaps back.
                        Box(
                            Modifier.padding(top = 12.dp).size(56.dp).clip(CircleShape)
                                .combinedClickable(onClick = { spaceSheet = true }, onLongClick = { spaces.swapBack() })
                                .semantics { contentDescription = "Space: ${orgInfo?.login ?: "Personal"}. Switch space." },
                            contentAlignment = Alignment.Center,
                        ) { RingAvatar(orgInfo?.avatarUrl ?: me?.avatarUrl.orEmpty(), 40.dp, accent) }
                    },
                ) {
                    Spacer(Modifier.weight(1f))
                    navItems.forEachIndexed { i, item ->
                        NavigationRailItem(
                            selected = i == tabIndex,
                            onClick = { tabIndex = i },
                            icon = { Icon(item.icon(), null) },
                            label = { Text(item.label) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                } else FloatingNavBar(
                    items = navItems,
                    backdrop = backdrop,
                    selectedIndex = tabIndex.coerceAtMost(tabs.size - 1),
                    onSelect = { tabIndex = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    createKind?.let { kind ->
        CreateFlowSheet(
            kind = kind,
            repos = reposState.repos,
            loading = reposState.loading,
            main = main,
            actions = actions,
            onDismiss = { createKind = null },
        )
    }

    if (newFile) {
        com.gitplay.app.ui.editor.NewFileDialog(
            onDismiss = { newFile = false },
            onCreated = { uri ->
                newFile = false
                scope.launch { drawer.close() }
                actions.textEditor(uri)
            },
        )
    }

    if (spaceSheet) {
        SpaceSheet(
            current = space,
            personalLogin = me?.login ?: activeLogin.orEmpty(),
            personalAvatar = me?.avatarUrl.orEmpty(),
            orgs = orgsState,
            pinned = pinnedOrgs,
            recents = recentOrgs,
            loadBadge = main::loadBadge,
            onPick = { picked ->
                spaceSheet = false
                spaces.enter(picked)
            },
            onRetry = main::refresh,
            onManage = {
                spaceSheet = false
                actions.orgs()
            },
            onDismiss = { spaceSheet = false },
        )
    }

    if (accountSheet) {
        AccountSheet(
            accounts = accounts,
            activeLogin = activeLogin ?: me?.login,
            onDismiss = { accountSheet = false },
            onSwitch = { login ->
                accountSheet = false
                scope.launch { drawer.close() }
                main.switchAccount(login)
            },
            onAdd = {
                accountSheet = false
                scope.launch { drawer.close() }
                main.addAccount()
            },
            onRemove = main::removeAccount,
            onProfile = { login ->
                accountSheet = false
                actions.user(login)
            },
            onSignOut = {
                accountSheet = false
                scope.launch { drawer.close() }
                main.signOut()
            },
        )
    }
}

/** Top of the drawer inside an organization: whose Space this is, and how you are in it. */
@Composable
private fun SpaceDrawerBanner(org: SpaceOrg, myLogin: String, accent: Color, onSwitch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RingAvatar(org.avatarUrl, 48.dp, accent)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(org.login, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Viewing as @$myLogin" + (org.roleLabel?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onSwitch) { Text("Switch space") }
    }
}

@Composable
private fun DrawerHeader(user: GhUser?, others: List<Account>, onProfile: () -> Unit, onSwitch: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 26.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
            // A soft ring around the picture; the whole block opens the profile.
            Box(
                Modifier.size(82.dp).clip(CircleShape).clickable(enabled = user != null, onClick = onProfile)
                    .border(2.dp, Brush.sweepGradient(listOf(scheme.primary, scheme.primary.copy(alpha = 0.25f), scheme.primary)), CircleShape)
                    .padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (user != null) Avatar(user.avatarUrl, 72.dp, openable = false)
                else Box(Modifier.size(72.dp).clip(CircleShape).background(scheme.surfaceContainerHighest))
            }
            SwitchPill(others, onSwitch)
        }
        if (user != null) {
            // Padding sits inside the clip so the first and last letters are never cut at the edge.
            Column(Modifier.offset(x = (-8).dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onProfile).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(
                    user.name ?: user.login,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("@${user.login}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(plural(user.followers, "follower"), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                Box(Modifier.size(3.dp).clip(CircleShape).background(scheme.outline))
                Text("${user.following} following", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
            }
        } else {
            Text("GitPlay", style = MaterialTheme.typography.headlineSmall)
            Text("Signing you in…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

/** "Switch" pill: the other accounts' pictures overlap, then a chevron. Always opens the account sheet. */
@Composable
internal fun SwitchPill(others: List<Account>, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.07f)).clickable(onClick = onClick)
            .padding(start = if (others.isEmpty()) 12.dp else 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (others.isEmpty()) {
            Icon(painterResource(Ic.SwitchAccount), null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text("Accounts", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        } else {
            others.take(2).forEachIndexed { i, account ->
                Box(Modifier.offset(x = (-8 * i).dp).size(26.dp).clip(CircleShape).border(2.dp, scheme.surface, CircleShape)) {
                    Avatar(account.avatarUrl, 26.dp, openable = false)
                }
            }
            Spacer(Modifier.width(if (others.size > 1) 0.dp else 6.dp))
            Text("Switch", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        }
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun DrawerLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
internal fun DrawerItem(
    label: String,
    icon: Painter,
    badge: String? = null,
    /** A badge that asks for attention (unread) is filled; a plain count is quiet. */
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1)
        if (badge != null) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlight) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier.clip(CircleShape)
                    .background(if (highlight) scheme.primary else scheme.onSurface.copy(alpha = 0.08f))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
    }
}

/** One row of the account sheet: a GitHub account, or one from another platform. */
private class SheetEntry(
    val name: String, val handle: String, val avatar: String, val provider: com.gitplay.app.data.Provider?, val active: Boolean,
    val github: Account?, val other: com.gitplay.app.data.ProviderAccount?,
)

private fun com.gitplay.app.data.ProviderAccount.pageUrl() = when (provider) {
    com.gitplay.app.data.Provider.GitLab -> "$webBase/$handle"
    com.gitplay.app.data.Provider.Bitbucket -> "$webBase/$handle/"
    com.gitplay.app.data.Provider.Azure -> webBase
}

/** Everyone signed in on this device, on any platform. Tap to switch, add another, or log out. */
@Composable
internal fun AccountSheet(
    accounts: List<Account>,
    activeLogin: String?,
    onDismiss: () -> Unit,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onSignOut: () -> Unit,
    onProfile: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState()
    val store = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.gitplay.app.GitPlayApp).container.providers
    val others by store.accounts.collectAsStateWithLifecycle()
    val activeOther by store.active.collectAsStateWithLifecycle()
    var confirmRemove by remember { mutableStateOf<Account?>(null) }
    var confirmOther by remember { mutableStateOf<com.gitplay.app.data.ProviderAccount?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val entries = remember(accounts, others, activeLogin, activeOther) {
        (accounts.map { SheetEntry(it.name ?: it.login, it.login, it.avatarUrl, null, activeOther == null && it.login.equals(activeLogin, ignoreCase = true), it, null) } +
            others.map { SheetEntry(it.name, it.handle, it.avatarUrl, it.provider, it.id == activeOther?.id, null, it) })
            .sortedByDescending { it.active }
    }
    val activeHandle = activeOther?.handle ?: activeLogin

    confirmRemove?.let { account ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Log out of @${account.login}?") },
            text = { Text("@${account.login} is signed out on this device. You’ll need to sign in again to use it.") },
            confirmButton = { TextButton(onClick = { confirmRemove = null; onRemove(account.login) }) { Text("Log out", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }
    confirmOther?.let { other ->
        AlertDialog(
            onDismissRequest = { confirmOther = null },
            title = { Text("Log out of @${other.handle}?") },
            text = { Text("Its token is removed from this device. You’ll need to sign in again to use it.") },
            confirmButton = { TextButton(onClick = { confirmOther = null; onDismiss(); store.remove(other.id) }) { Text("Log out", color = scheme.error) } },
            dismissButton = { TextButton(onClick = { confirmOther = null }) { Text("Cancel") } },
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Log out of @$activeLogin?") },
            text = {
                Text(
                    if (accounts.size > 1) "Your other accounts stay signed in and one of them opens next."
                    else "Recent repositories and search history on this device will be cleared too.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("Log out") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "Accounts", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Text(
                "Switch without signing in again. Each account keeps its own bookmarks, pins and history.",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
            )
            entries.forEach { e ->
                val platform = e.provider?.label ?: "GitHub"
                val switchTo: () -> Unit = {
                    if (e.github != null) onSwitch(e.github.login) else { onDismiss(); store.activate(e.other!!.id) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !e.active, onClick = switchTo)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    com.gitplay.app.ui.auth.AccountFace(e.avatar, e.provider, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (e.active) "@${e.handle} · in use" else "@${e.handle}") + (e.other?.server?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1,
                        )
                    }
                    if (e.active) Icon(Icons.Default.Check, "In use", tint = scheme.primary)
                    AccountMenu(
                        name = e.name, handle = e.handle, platform = platform,
                        pageUrl = e.other?.pageUrl() ?: "https://github.com/${e.handle}",
                        active = e.active,
                        onSwitch = switchTo,
                        onProfile = if (e.github != null && onProfile != null) ({ onProfile(e.handle) }) else null,
                        onLogout = {
                            when {
                                e.other != null -> confirmOther = e.other
                                e.active -> confirmSignOut = true
                                else -> confirmRemove = e.github
                            }
                        },
                    )
                }
            }
            SheetAction("Add another account", painterResource(Ic.Add), scheme.onSurface, onAdd)
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = scheme.onSurface.copy(alpha = 0.08f))
            SheetAction(
                if (activeHandle != null) "Log out of @$activeHandle" else "Log out",
                painterResource(Ic.Logout), scheme.error,
            ) { if (activeOther != null) confirmOther = activeOther else confirmSignOut = true }
        }
    }
}

/** The three dots on an account row. Everything you can do with that one account, named after it. */
@Composable
private fun AccountMenu(name: String, handle: String, platform: String, pageUrl: String, active: Boolean, onSwitch: () -> Unit, onProfile: (() -> Unit)?, onLogout: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = LocalUriHandler.current
    var open by remember { mutableStateOf(false) }
    val at = "@$handle"
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(Ic.MoreHoriz), "More options for $at", Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(at, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = scheme.onSurface.copy(alpha = 0.08f))
            if (!active) MenuEntry("Switch to $at", Ic.SwitchAccount) { open = false; onSwitch() }
            if (onProfile != null) MenuEntry("View profile", Ic.People) { open = false; onProfile() }
            MenuEntry("Copy username", Ic.Copy) {
                open = false
                context.getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("$platform username", at))
                com.gitplay.app.ui.components.confirmCopied(context, "Copied $at")
            }
            MenuEntry("Open on $platform", Ic.OpenNew) { open = false; uriHandler.openUri(pageUrl) }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = scheme.onSurface.copy(alpha = 0.08f))
            MenuEntry("Log out of $at", Ic.Logout, scheme.error) { open = false; onLogout() }
        }
    }
}

@Composable
private fun MenuEntry(label: String, icon: Int, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val ink = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(label, color = ink) },
        leadingIcon = {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color)
        },
        onClick = onClick,
    )
}

@Composable
private fun SheetAction(label: String, icon: Painter, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = color)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
