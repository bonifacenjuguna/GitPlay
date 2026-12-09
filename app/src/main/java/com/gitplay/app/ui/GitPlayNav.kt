package com.gitplay.app.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gitplay.app.AppContainer
import com.gitplay.app.ui.auth.LoginScreen
import com.gitplay.app.ui.components.decodePathArg
import com.gitplay.app.ui.components.encodePathArg
import com.gitplay.app.ui.home.HomeScreen
import com.gitplay.app.ui.repo.FileViewerScreen
import com.gitplay.app.ui.repo.IssueDetailScreen
import com.gitplay.app.ui.repo.PullDetailScreen
import com.gitplay.app.ui.repo.RepoDetailScreen

private const val LOGIN = "login"
private const val HOME = "home"
private const val REPO = "repo/{owner}/{name}"
private const val ISSUE = "issue/{owner}/{name}/{number}"
private const val PULL = "pull/{owner}/{name}/{number}"
private const val FILE = "file/{owner}/{name}?path={path}&ref={ref}"

private fun repoRoute(owner: String, name: String) = "repo/${Uri.encode(owner)}/${Uri.encode(name)}"

@Composable
fun GitPlayRoot(container: AppContainer) {
    val token by container.tokenStore.tokenFlow.collectAsStateWithLifecycle()
    val pending by container.pendingRepo.collectAsStateWithLifecycle()
    val loggedIn = token != null
    val startDestination = remember { if (loggedIn) HOME else LOGIN }
    val nav = rememberNavController()

    val mainVm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
    val authVm: AuthViewModel = viewModel(factory = viewModelFactory { initializer { AuthViewModel(container.auth) } })
    val exploreVm: ExploreViewModel = viewModel(factory = viewModelFactory { initializer { ExploreViewModel(container.gitHub) } })

    LaunchedEffect(loggedIn) {
        val route = nav.currentDestination?.route
        if (loggedIn && route == LOGIN) {
            nav.navigate(HOME) { popUpTo(nav.graph.id) { inclusive = true } }
        } else if (!loggedIn && route != null && route != LOGIN) {
            nav.navigate(LOGIN) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    // A github.com repository link opened with GitPlay.
    LaunchedEffect(pending, loggedIn) {
        val target = pending ?: return@LaunchedEffect
        if (!loggedIn) return@LaunchedEffect
        container.pendingRepo.value = null
        nav.navigate(repoRoute(target.owner, target.name))
        val number = target.number
        if (number != null && target.kind != null) {
            nav.navigate("${target.kind}/${Uri.encode(target.owner)}/${Uri.encode(target.name)}/$number")
        }
    }

    val stringArg = { key: String -> navArgument(key) { type = NavType.StringType } }

    NavHost(nav, startDestination = startDestination) {
        composable(LOGIN) { LoginScreen(authVm) }

        composable(HOME) {
            HomeScreen(
                vm = mainVm,
                explore = exploreVm,
                onOpenRepo = { owner, name -> nav.navigate(repoRoute(owner, name)) },
            )
        }

        composable(REPO, arguments = listOf(stringArg("owner"), stringArg("name"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val vm: RepoDetailViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { RepoDetailViewModel(container.gitHub, container.prefs, owner, name) }
                }
            )
            RepoDetailScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onOpenIssue = { number -> nav.navigate("issue/${Uri.encode(owner)}/${Uri.encode(name)}/$number") },
                onOpenPull = { number -> nav.navigate("pull/${Uri.encode(owner)}/${Uri.encode(name)}/$number") },
                onOpenFile = { path, ref ->
                    nav.navigate(
                        "file/${Uri.encode(owner)}/${Uri.encode(name)}?path=${encodePathArg(path)}&ref=${encodePathArg(ref.orEmpty())}"
                    )
                },
            )
        }

        composable(
            ISSUE,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("number") { type = NavType.IntType }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val number = entry.arguments?.getInt("number") ?: 0
            val vm: IssueDetailViewModel = viewModel(
                factory = viewModelFactory { initializer { IssueDetailViewModel(container.gitHub, owner, name, number) } }
            )
            IssueDetailScreen(vm = vm, onBack = { nav.popBackStack() })
        }

        composable(
            PULL,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("number") { type = NavType.IntType }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val number = entry.arguments?.getInt("number") ?: 0
            val vm: PullDetailViewModel = viewModel(
                factory = viewModelFactory { initializer { PullDetailViewModel(container.gitHub, owner, name, number) } }
            )
            PullDetailScreen(vm = vm, onBack = { nav.popBackStack() })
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
            FileViewerScreen(vm = vm, prefs = container.prefs, onBack = { nav.popBackStack() })
        }
    }
}
