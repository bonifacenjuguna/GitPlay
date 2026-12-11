@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import com.gitplay.app.ui.components.AutoRefresh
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
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.ExploreViewModel
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.WorkViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.FloatingNavBar
import com.gitplay.app.ui.components.NavBarItem
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.installUrl
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: @Composable () -> Painter) {
    HOME("Home", { rememberVectorPainter(Icons.Default.Home) }),
    REPOS("Repos", { painterResource(Ic.Book) }),
    WORK("Work", { painterResource(Ic.Work) }),
    EXPLORE("Explore", { painterResource(Ic.Explore) }),
}

/** The signed-in shell: navigation drawer (hamburger) + bottom bar with the four main tabs. */
@Composable
fun HomeShell(
    main: MainViewModel,
    explore: ExploreViewModel,
    work: WorkViewModel,
    prefs: UserPrefs,
    actions: Actions,
) {
    // The hamburger lives on the start screen only, so it follows the "Start screen" setting live.
    val startIndex = prefs.startTab.collectAsStateWithLifecycle().value.ordinal
    var tabIndex by rememberSaveable { mutableIntStateOf(prefs.startTab.value.ordinal) }
    val navItems = remember { Tab.entries.map { NavBarItem(it.label, it.icon) } }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val menuFor: (Int) -> (() -> Unit)? = { index -> if (index == startIndex) openMenu else null }
    val uriHandler = LocalUriHandler.current
    val userState by main.user.collectAsStateWithLifecycle()
    val me = (userState as? UiState.Success)?.data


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
    // Auto refresh: only what changes while you watch (counters, repositories, the open Work list).
    // Explore is public trending, so it is left alone. Seconds are set in Settings.
    val autoSeconds by prefs.autoRefreshSeconds.collectAsStateWithLifecycle()
    AutoRefresh(autoSeconds, key = tabIndex) {
        when (Tab.entries[tabIndex]) {
            Tab.HOME -> main.refreshQuietly()
            Tab.REPOS -> main.refreshQuietly(reposNow = true)
            Tab.WORK -> { main.refreshQuietly(); work.refreshQuietly() }
            Tab.EXPLORE -> Unit
        }
    }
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
                modifier = Modifier.fillMaxWidth(0.82f).widthIn(max = 310.dp).padding(8.dp).liquidGlass(
                    RoundedCornerShape(36.dp), 36.dp,
                    { ambient(it); translate(-it.x, -it.y) { drawLayer(backdrop) } },
                    blur = 14.dp, tint = 0.52f,
                ),
                drawerContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DrawerHeader(me, onClick = { me?.let { u -> fromMenu { actions.user(u.login) } } })
                    Spacer(Modifier.height(4.dp))
                    DrawerItem("Starred", rememberVectorPainter(Icons.Default.Star)) { fromMenu(actions.starred) }
                    DrawerItem("Organizations", painterResource(Ic.Org)) { fromMenu(actions.orgs) }
                    DrawerItem("Gists", painterResource(Ic.Code)) { fromMenu(actions.gists) }
                    DrawerItem("New repository", painterResource(Ic.Add)) { fromMenu(actions.newRepo) }
                    DrawerItem("Notifications", painterResource(Ic.BellOutline)) { fromMenu(actions.notifications) }
                    DrawerItem("Statistics", painterResource(Ic.Stats)) { fromMenu(actions.stats) }
                    DrawerItem("Settings", rememberVectorPainter(Icons.Default.Settings)) { fromMenu(actions.settings) }
                    DrawerItem("About", rememberVectorPainter(Icons.Default.Info)) { fromMenu(actions.about) }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "GitPlay ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(28.dp),
                    )
                }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).drawBehind { ambient(androidx.compose.ui.geometry.Offset.Zero) }) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(
                        background = androidx.compose.ui.graphics.Color.Transparent,
                        surface = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                ) {
                AnimatedContent(
                    modifier = Modifier.fillMaxSize().drawWithContent {
                        backdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(backdrop)
                    },
                    targetState = tabIndex,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        // A short, decelerating glide: no long spring tail, so the next screen is usable at once.
                        val glide = tween<IntOffset>(260, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
                        (fadeIn(tween(220, delayMillis = 30)) + slideInHorizontally(glide) { it * dir / 10 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(glide) { -it * dir / 12 })
                    },
                    label = "tabs",
                ) { index ->
                    tabState.SaveableStateProvider(index) { when (Tab.entries[index]) {
                        Tab.HOME -> DashboardScreen(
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
                        )
                        Tab.REPOS -> ReposScreen(vm = main, actions = actions, onMenu = menuFor(Tab.REPOS.ordinal), onManageAccess = openAccess)
                        Tab.WORK -> WorkScreen(vm = work, actions = actions, onMenu = menuFor(Tab.WORK.ordinal))
                        Tab.EXPLORE -> ExploreScreen(vm = explore, actions = actions, onMenu = menuFor(Tab.EXPLORE.ordinal))
                    } }
                }
                }
                // Overlaid, not a Scaffold bottom bar: lists scroll behind the floating pill.
                FloatingNavBar(
                    items = navItems,
                    backdrop = backdrop,
                    selectedIndex = tabIndex,
                    onSelect = { tabIndex = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun DrawerHeader(user: GhUser?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(enabled = user != null, onClick = onClick).padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (user != null) {
            Avatar(user.avatarUrl, 64.dp, openable = false) // the whole header opens the profile
            Column {
                Text(user.name ?: user.login, style = MaterialTheme.typography.titleLarge)
                Text("@${user.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${user.followers} followers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("${user.following} following", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Text("GitPlay", style = MaterialTheme.typography.headlineSmall)
            Text("Signing you in…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DrawerItem(label: String, icon: Painter, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) },
        icon = { Icon(icon, null) },
        selected = false,
        onClick = onClick,
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    )
}
