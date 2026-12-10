package com.gitplay.app.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gitplay.app.AppContainer
import com.gitplay.app.data.DeepLink
import com.gitplay.app.data.UiState
import com.gitplay.app.ui.auth.LoginScreen
import com.gitplay.app.ui.components.decodePathArg
import com.gitplay.app.ui.components.encodePathArg
import com.gitplay.app.ui.home.HomeShell
import com.gitplay.app.ui.repo.CommitScreen
import com.gitplay.app.ui.repo.FileViewerScreen
import com.gitplay.app.ui.repo.RepoDetailScreen
import com.gitplay.app.ui.repo.RepoSearchScreen
import com.gitplay.app.ui.repo.ThreadScreen
import com.gitplay.app.ui.settings.SettingsScreen
import com.gitplay.app.ui.user.OrgsScreen
import com.gitplay.app.ui.user.StarredScreen
import com.gitplay.app.ui.user.UserScreen

private const val LOGIN = "login"
private const val HOME = "home"
private const val REPO = "repo/{owner}/{name}"
private const val FILE = "file/{owner}/{name}?path={path}&ref={ref}"
private const val USER = "user/{login}"
private const val STARRED = "starred"
private const val ORGS = "orgs"
private const val SETTINGS = "settings"
private const val THREAD = "thread/{owner}/{name}/{number}"
private const val COMMIT = "commit/{owner}/{name}/{sha}"
private const val FIND = "find/{owner}/{name}?ref={ref}"

private fun e(s: String) = Uri.encode(s)

/** Every way to move around the app; screens receive this instead of a NavController. */
class Actions(
    val back: () -> Unit,
    val repo: (owner: String, name: String) -> Unit,
    val user: (login: String) -> Unit,
    val thread: (owner: String, name: String, number: Int) -> Unit,
    val commit: (owner: String, name: String, sha: String) -> Unit,
    val file: (owner: String, name: String, path: String, ref: String?) -> Unit,
    val find: (owner: String, name: String, ref: String?) -> Unit,
    val starred: () -> Unit,
    val orgs: () -> Unit,
    val settings: () -> Unit,
)

private fun actionsFor(nav: NavHostController) = Actions(
    back = { nav.popBackStack() },
    repo = { o, n -> nav.navigate("repo/${e(o)}/${e(n)}") },
    user = { l -> nav.navigate("user/${e(l)}") },
    thread = { o, n, num -> nav.navigate("thread/${e(o)}/${e(n)}/$num") },
    commit = { o, n, sha -> nav.navigate("commit/${e(o)}/${e(n)}/${e(sha)}") },
    file = { o, n, path, ref ->
        nav.navigate("file/${e(o)}/${e(n)}?path=${encodePathArg(path)}&ref=${encodePathArg(ref.orEmpty())}")
    },
    find = { o, n, ref -> nav.navigate("find/${e(o)}/${e(n)}?ref=${encodePathArg(ref.orEmpty())}") },
    starred = { nav.navigate(STARRED) },
    orgs = { nav.navigate(ORGS) },
    settings = { nav.navigate(SETTINGS) },
)

@Composable
fun GitPlayRoot(container: AppContainer) {
    val token by container.tokenStore.tokenFlow.collectAsStateWithLifecycle()
    val pending by container.pendingLink.collectAsStateWithLifecycle()
    val loggedIn = token != null
    val startDestination = remember { if (loggedIn) HOME else LOGIN }
    val nav = rememberNavController()
    val actions = remember(nav) { actionsFor(nav) }

    val mainVm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
    val authVm: AuthViewModel = viewModel(factory = viewModelFactory { initializer { AuthViewModel(container.auth) } })
    val exploreVm: ExploreViewModel = viewModel(
        factory = viewModelFactory { initializer { ExploreViewModel(container.gitHub, container.prefs) } }
    )
    val workVm: WorkViewModel = viewModel(factory = viewModelFactory { initializer { WorkViewModel(container) } })
    val me = (mainVm.user.collectAsStateWithLifecycle().value as? UiState.Success)?.data?.login

    LaunchedEffect(loggedIn) {
        val route = nav.currentDestination?.route
        if (loggedIn && route == LOGIN) {
            nav.navigate(HOME) { popUpTo(nav.graph.id) { inclusive = true } }
        } else if (!loggedIn && route != null && route != LOGIN) {
            nav.navigate(LOGIN) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    // A github.com link opened with GitPlay.
    LaunchedEffect(pending, loggedIn) {
        val link = pending ?: return@LaunchedEffect
        if (!loggedIn) return@LaunchedEffect
        container.pendingLink.value = null
        when (link) {
            is DeepLink.Repo -> actions.repo(link.owner, link.name)
            is DeepLink.User -> actions.user(link.login)
            is DeepLink.Thread -> actions.thread(link.owner, link.name, link.number)
            is DeepLink.Commit -> actions.commit(link.owner, link.name, link.sha)
        }
    }

    val stringArg = { key: String -> navArgument(key) { type = NavType.StringType } }
    val slide = 320

    NavHost(
        nav,
        startDestination = startDestination,
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(slide)) + fadeIn(tween(slide))
        },
        exitTransition = { fadeOut(tween(slide / 2)) },
        popEnterTransition = { fadeIn(tween(slide)) },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(slide)) + fadeOut(tween(slide))
        },
    ) {
        composable(LOGIN) { LoginScreen(authVm) }

        composable(HOME) {
            HomeShell(main = mainVm, explore = exploreVm, work = workVm, prefs = container.prefs, actions = actions)
        }

        composable(REPO, arguments = listOf(stringArg("owner"), stringArg("name"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val vm: RepoDetailViewModel = viewModel(
                factory = viewModelFactory { initializer { RepoDetailViewModel(container.gitHub, container.prefs, owner, name) } }
            )
            RepoDetailScreen(vm = vm, actions = actions)
        }

        composable(
            FILE,
            arguments = listOf(
                stringArg("owner"),
                stringArg("name"),
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("ref") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val path = decodePathArg(entry.arguments?.getString("path").orEmpty())
            val ref = decodePathArg(entry.arguments?.getString("ref").orEmpty()).ifEmpty { null }
            val vm: FileViewModel = viewModel(
                factory = viewModelFactory { initializer { FileViewModel(container.gitHub, owner, name, path, ref) } }
            )
            FileViewerScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        composable(USER, arguments = listOf(stringArg("login"))) { entry ->
            val login = entry.arguments?.getString("login").orEmpty()
            val vm: UserViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { UserViewModel(container.gitHub, login, isMe = login.equals(me, ignoreCase = true)) }
                }
            )
            val mainRepos by mainVm.repos.collectAsStateWithLifecycle()
            UserScreen(vm = vm, actions = actions, myRepos = mainRepos.repos.takeIf { !mainRepos.loading })
        }

        composable(STARRED) {
            val vm: StarredViewModel = viewModel(factory = viewModelFactory { initializer { StarredViewModel(container.gitHub) } })
            StarredScreen(vm = vm, actions = actions)
        }

        composable(ORGS) {
            val vm: OrgsViewModel = viewModel(factory = viewModelFactory { initializer { OrgsViewModel(container.gitHub) } })
            OrgsScreen(vm = vm, actions = actions)
        }

        composable(SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(container) } })
            SettingsScreen(main = mainVm, vm = vm, prefs = container.prefs, onBack = actions.back, onOpenProfile = actions.user)
        }

        composable(
            THREAD,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("number") { type = NavType.IntType }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val number = entry.arguments?.getInt("number") ?: 0
            val vm: ThreadViewModel = viewModel(
                factory = viewModelFactory { initializer { ThreadViewModel(container.gitHub, owner, name, number) } }
            )
            ThreadScreen(vm = vm, owner = owner, name = name, actions = actions)
        }

        composable(COMMIT, arguments = listOf(stringArg("owner"), stringArg("name"), stringArg("sha"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val sha = entry.arguments?.getString("sha").orEmpty()
            val vm: CommitViewModel = viewModel(
                factory = viewModelFactory { initializer { CommitViewModel(container.gitHub, owner, name, sha) } }
            )
            CommitScreen(vm = vm, owner = owner, name = name, actions = actions)
        }

        composable(
            FIND,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("ref") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val ref = decodePathArg(entry.arguments?.getString("ref").orEmpty()).ifEmpty { null }
            val vm: RepoSearchViewModel = viewModel(
                factory = viewModelFactory { initializer { RepoSearchViewModel(container.gitHub, owner, name, ref) } }
            )
            RepoSearchScreen(vm = vm, owner = owner, name = name, ref = ref, actions = actions)
        }
    }
}
