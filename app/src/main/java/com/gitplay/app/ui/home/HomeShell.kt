@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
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
    val startTab = remember(prefs) { prefs.startTab.value.ordinal }
    var tabIndex by rememberSaveable { mutableIntStateOf(startTab) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val userState by main.user.collectAsStateWithLifecycle()
    val me = (userState as? UiState.Success)?.data

    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val closeThen: (() -> Unit) -> Unit = { action ->
        scope.launch { drawer.close() }
        action()
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && tabIndex != 0) { tabIndex = 0 }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DrawerHeader(me, onClick = { me?.let { u -> closeThen { actions.user(u.login) } } })
                    Spacer(Modifier.height(4.dp))
                    DrawerItem("Starred", rememberVectorPainter(Icons.Default.Star)) { closeThen(actions.starred) }
                    DrawerItem("Organizations", painterResource(Ic.Org)) { closeThen(actions.orgs) }
                    DrawerItem("Settings", rememberVectorPainter(Icons.Default.Settings)) { closeThen(actions.settings) }
                    HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                    DrawerItem("Repository access", painterResource(Ic.OpenNew)) {
                        closeThen { uriHandler.openUri(installUrl()) }
                    }
                    DrawerItem("Open GitHub", painterResource(Ic.OpenNew)) {
                        closeThen { uriHandler.openUri("https://github.com") }
                    }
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
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = tabIndex == index,
                            onClick = { tabIndex = index },
                            icon = { Icon(tab.icon(), tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                Crossfade(targetState = tabIndex, label = "tabs") { index ->
                    when (Tab.entries[index]) {
                        Tab.HOME -> DashboardScreen(
                            vm = main,
                            actions = actions,
                            onMenu = openMenu,
                            onOpenWork = { kind, role ->
                                work.show(kind, role)
                                tabIndex = Tab.WORK.ordinal
                            },
                            onSearch = { tabIndex = Tab.EXPLORE.ordinal },
                        )
                        Tab.REPOS -> ReposScreen(vm = main, actions = actions, onMenu = openMenu)
                        Tab.WORK -> WorkScreen(vm = work, actions = actions, onMenu = openMenu)
                        Tab.EXPLORE -> ExploreScreen(vm = explore, actions = actions, onMenu = openMenu)
                    }
                }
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
            Avatar(user.avatarUrl, 64.dp)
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
