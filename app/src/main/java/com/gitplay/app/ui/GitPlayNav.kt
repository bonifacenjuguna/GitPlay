package com.gitplay.app.ui

import com.gitplay.app.ui.components.ScrollWhenShort
import com.gitplay.app.ui.components.ReadableWidth
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import com.gitplay.app.ui.components.GlassPage
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.gitplay.app.ui.auth.WelcomeScreen
import com.gitplay.app.ui.components.decodePathArg
import com.gitplay.app.ui.components.encodePathArg
import com.gitplay.app.ui.home.HomeShell
import com.gitplay.app.ui.library.BookmarksScreen
import com.gitplay.app.ui.library.RecentScreen
import com.gitplay.app.ui.repo.CommitScreen
import com.gitplay.app.ui.repo.FileViewerScreen
import com.gitplay.app.ui.repo.RepoDetailScreen
import com.gitplay.app.ui.repo.RepoSearchScreen
import com.gitplay.app.ui.repo.ThreadScreen
import com.gitplay.app.ui.notify.InboxScreen
import com.gitplay.app.ui.notify.rememberWatchController
import com.gitplay.app.ui.repo.RunScreen
import com.gitplay.app.ui.settings.NotificationSettingsScreen
import com.gitplay.app.ui.edit.EditProfileScreen
import com.gitplay.app.ui.edit.FileEditorScreen
import com.gitplay.app.ui.edit.NewPullScreen
import com.gitplay.app.ui.edit.NewRepoScreen
import com.gitplay.app.ui.edit.RepoSettingsScreen
import com.gitplay.app.ui.edit.UploadScreen
import com.gitplay.app.ui.gists.GistEditorScreen
import com.gitplay.app.ui.gists.GistScreen
import com.gitplay.app.ui.gists.GistsScreen
import com.gitplay.app.ui.settings.SettingsScreen
import com.gitplay.app.ui.about.AboutScreen
import com.gitplay.app.ui.feedback.FeedbackScreen
import com.gitplay.app.ui.feedback.FeedbackViewModel
import com.gitplay.app.ui.feedback.emailDeveloper
import com.gitplay.app.ui.projects.ProjectScreen
import com.gitplay.app.ui.projects.ProjectsScreen
import com.gitplay.app.ui.stats.StatisticsScreen
import com.gitplay.app.ui.stats.StatsViewModel
import com.gitplay.app.ui.user.OrgsScreen
import com.gitplay.app.ui.user.StarredScreen
import com.gitplay.app.ui.user.UserScreen

private const val LOGIN = "login"
private const val WELCOME = "welcome"
private const val HOME = "home"
private const val REPO = "repo/{owner}/{name}"
private const val FILE = "file/{owner}/{name}?path={path}&ref={ref}&line={line}&find={find}"
private const val USER = "user/{login}"
private const val STARRED = "starred"
private const val BOOKMARKS = "bookmarks"
private const val RECENT = "recent"
private const val ORGS = "orgs"
private const val ORG_MANAGE = "org-manage/{login}"
private const val SETTINGS = "settings"
private const val STATS = "statistics"
private const val ABOUT = "about"
private const val FEEDBACK = "feedback"
private const val DOWNLOADS = "downloads"
private const val TEXT_EDITOR = "text-editor?uri={uri}"
private const val THREAD = "thread/{owner}/{name}/{number}"
private const val COMMIT = "commit/{owner}/{name}/{sha}"
private const val RUN = "run/{owner}/{name}/{runId}"
private const val INBOX = "inbox"
private const val ALL_ACCOUNTS = "all-accounts"
private const val NOTIFICATIONS = "settings/notifications"
private const val FIND = "find/{owner}/{name}?ref={ref}"
private const val NEW_REPO = "new-repo"
private const val REPO_SETTINGS = "repo-settings/{owner}/{name}"
private const val EDITOR = "editor/{owner}/{name}?path={path}&ref={ref}&dir={dir}"
private const val UPLOAD = "upload/{owner}/{name}?ref={ref}&dir={dir}"
private const val NEW_PULL = "new-pr/{owner}/{name}?head={head}"
private const val EDIT_PROFILE = "settings/profile"
private const val GISTS = "gists"
private const val DIFF = "diff"
private const val PROJECTS = "projects?owner={owner}"
private const val PROJECT = "project/{id}"
private const val GIST = "gist/{id}"
private const val GIST_EDIT = "gist-edit?id={id}"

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
    /** Opens a file scrolled to [line] (1-based), with [query] highlighted. */
    val fileAt: (owner: String, name: String, path: String, ref: String?, line: Int, query: String) -> Unit,
    val starred: () -> Unit,
    val bookmarks: () -> Unit,
    val recent: () -> Unit,
    val orgs: () -> Unit,
    /** Opens the management screen of an organization: people, teams, invitations, access and settings. */
    val orgManage: (login: String) -> Unit,
    /** Enters an organization's Space (or Personal for null) and lands on its Home. Never changes the account. */
    val enterSpace: (login: String?) -> Unit,
    val settings: () -> Unit,
    val stats: () -> Unit,
    val about: () -> Unit,
    val feedback: () -> Unit,
    /** Opens Files (Downloads and Studio together). */
    val downloads: () -> Unit,
    /** Opens Files on the Studio space. */
    val studioFiles: () -> Unit,
    /** Opens a file saved in Downloads/GitPlay in the in-app editor. [uri] is the file's Uri as a string. */
    val textEditor: (uri: String) -> Unit,
    /** Opens changed files (of a commit or pull request) full screen, starting at [index]. */
    val diff: (title: String, subtitle: String, files: List<com.gitplay.app.data.model.GhFileChange>, index: Int) -> Unit,
    val run: (owner: String, name: String, runId: Long) -> Unit,
    val notifications: () -> Unit,
    val inbox: () -> Unit,
    /** One Home for every connected account. */
    val allAccounts: () -> Unit,
    // ----- writing -----
    val newRepo: () -> Unit,
    val repoSettings: (owner: String, name: String) -> Unit,
    val editor: (owner: String, name: String, path: String, ref: String?, dir: String) -> Unit,
    val upload: (owner: String, name: String, ref: String?, dir: String) -> Unit,
    val newPull: (owner: String, name: String, head: String?) -> Unit,
    val editProfile: () -> Unit,
    val gists: () -> Unit,
    val trash: () -> Unit,
    val invitations: () -> Unit,
    val manageRepo: (owner: String, name: String) -> Unit,
    val localRepos: () -> Unit,
    val localRepo: (id: String) -> Unit,
    val projects: () -> Unit,
    val project: (id: String) -> Unit,
    val gist: (id: String) -> Unit,
    val newGist: () -> Unit,
    val editGist: (id: String) -> Unit,
    /** Close the editor or upload screen and continue to a new pull request for [head]. */
    val pullFromEditor: (owner: String, name: String, head: String) -> Unit,
    /** Close the new-PR screen and open the pull request that was just created. */
    val threadFromEditor: (owner: String, name: String, number: Int) -> Unit,
    /** Close the gist editor and show the gist. */
    val gistFromEditor: (id: String) -> Unit,
    /** Replace the current repository screens with another repository (after create or rename). */
    val replaceRepo: (owner: String, name: String) -> Unit,
    /** Leave the repository screens entirely (after delete). */
    val leaveRepo: () -> Unit,
)

private fun actionsFor(nav: NavHostController, spaces: com.gitplay.app.data.SpaceStore): Actions {
    // A double tap would otherwise stack two copies of the same screen and run the slide twice.
    var lastRoute = ""
    var lastAt = 0L
    fun go(route: String) {
        val now = android.os.SystemClock.uptimeMillis()
        if (route == lastRoute && now - lastAt < 500) return
        lastRoute = route
        lastAt = now
        nav.navigate(route)
    }
    return Actions(
    back = { nav.popBackStack() },
    repo = { o, n -> go("repo/${e(o)}/${e(n)}") },
    user = { l -> go("user/${e(l)}") },
    thread = { o, n, num -> go("thread/${e(o)}/${e(n)}/$num") },
    commit = { o, n, sha -> go("commit/${e(o)}/${e(n)}/${e(sha)}") },
    file = { o, n, path, ref ->
        go("file/${e(o)}/${e(n)}?path=${encodePathArg(path)}&ref=${encodePathArg(ref.orEmpty())}")
    },
    fileAt = { o, n, path, ref, line, query ->
        go(
            "file/${e(o)}/${e(n)}?path=${encodePathArg(path)}&ref=${encodePathArg(ref.orEmpty())}" +
                "&line=$line&find=${encodePathArg(query)}",
        )
    },
    find = { o, n, ref -> go("find/${e(o)}/${e(n)}?ref=${encodePathArg(ref.orEmpty())}") },
    starred = { go(STARRED) },
    bookmarks = { go(BOOKMARKS) },
    recent = { go(RECENT) },
    orgs = { go(ORGS) },
    // The management screen now lives in the People tab of the organization's Space; the old route stays for deep links.
    orgManage = { l ->
        spaces.enter(com.gitplay.app.data.Space.org(l))
        spaces.request(com.gitplay.app.data.SpaceRequest(com.gitplay.app.data.SpaceTarget.PEOPLE))
        nav.popBackStack(HOME, inclusive = false)
    },
    enterSpace = { l ->
        spaces.enter(if (l == null) com.gitplay.app.data.Space.Personal else com.gitplay.app.data.Space.org(l))
        spaces.request(com.gitplay.app.data.SpaceRequest(com.gitplay.app.data.SpaceTarget.HOME))
        nav.popBackStack(HOME, inclusive = false)
    },
    settings = { go(SETTINGS) },
    stats = { go(STATS) },
    about = { go(ABOUT) },
    feedback = { go(FEEDBACK) },
    downloads = { com.gitplay.app.ui.downloads.FilesLaunch.space = com.gitplay.app.ui.downloads.FileSpace.ALL; go(DOWNLOADS) },
    studioFiles = { com.gitplay.app.ui.downloads.FilesLaunch.space = com.gitplay.app.ui.downloads.FileSpace.STUDIO; go(DOWNLOADS) },
    textEditor = { uri -> go("text-editor?uri=${encodePathArg(uri)}") },
    diff = { title, subtitle, files, index ->
        com.gitplay.app.data.DiffHandoff.session = com.gitplay.app.data.DiffSession(title, subtitle, files, index)
        go(DIFF)
    },
    run = { o, n, id -> go("run/${e(o)}/${e(n)}/$id") },
    notifications = { go(NOTIFICATIONS) },
    inbox = { go(INBOX) },
    allAccounts = { go(ALL_ACCOUNTS) },
    newRepo = { go(NEW_REPO) },
    repoSettings = { o, n -> go("repo-settings/${e(o)}/${e(n)}") },
    editor = { o, n, path, ref, dir ->
        go("editor/${e(o)}/${e(n)}?path=${encodePathArg(path)}&ref=${encodePathArg(ref.orEmpty())}&dir=${encodePathArg(dir)}")
    },
    upload = { o, n, ref, dir ->
        go("upload/${e(o)}/${e(n)}?ref=${encodePathArg(ref.orEmpty())}&dir=${encodePathArg(dir)}")
    },
    newPull = { o, n, head -> go("new-pr/${e(o)}/${e(n)}?head=${encodePathArg(head.orEmpty())}") },
    editProfile = { go(EDIT_PROFILE) },
    gists = { go(GISTS) },
    trash = { go("trash") },
    invitations = { go("invitations") },
    manageRepo = { owner, name -> go("manage/${e(owner)}/${e(name)}") },
    localRepos = { go("local") },
    localRepo = { id -> go("local/${e(id)}") },
    // Inside an organization Space, Projects opens filtered to that organization.
    projects = {
        val here = spaces.current.value
        go(if (here is com.gitplay.app.data.Space.Org) "projects?owner=${e(here.login)}" else "projects")
    },
    project = { id -> go("project/${e(id)}") },
    gist = { id -> go("gist/${e(id)}") },
    newGist = { go("gist-edit?id=") },
    editGist = { id -> go("gist-edit?id=${e(id)}") },
    pullFromEditor = { o, n, head ->
        nav.popBackStack()
        go("new-pr/${e(o)}/${e(n)}?head=${encodePathArg(head)}")
    },
    threadFromEditor = { o, n, num ->
        nav.popBackStack()
        go("thread/${e(o)}/${e(n)}/$num")
    },
    gistFromEditor = { id ->
        nav.popBackStack()
        go("gist/${e(id)}")
    },
    replaceRepo = { o, n ->
        nav.popBackStack(REPO, inclusive = true)
        go("repo/${e(o)}/${e(n)}")
    },
    leaveRepo = { nav.popBackStack(REPO, inclusive = true) },
)
}

@Composable
fun GitPlayRoot(container: AppContainer) {
    val token by container.tokenStore.tokenFlow.collectAsStateWithLifecycle()
    val pending by container.pendingLink.collectAsStateWithLifecycle()
    val loggedIn = token != null
    val startDestination = remember { if (loggedIn) HOME else if (!container.prefs.introSeen) WELCOME else LOGIN }
    val nav = rememberNavController()
    val actions = remember(nav) { actionsFor(nav, container.spaces) }

    val mainVm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
    val authVm: AuthViewModel = viewModel(factory = viewModelFactory { initializer { AuthViewModel(container.auth) } })
    val exploreVm: ExploreViewModel = viewModel(
        factory = viewModelFactory { initializer { ExploreViewModel(container.gitHub, container.prefs, container.spaces) } }
    )
    val workVm: WorkViewModel = viewModel(factory = viewModelFactory { initializer { WorkViewModel(container) } })
    val other by container.providers.active.collectAsStateWithLifecycle()
    val account = other
    if (account != null) {
        val github by mainVm.accounts.collectAsStateWithLifecycle()
        com.gitplay.app.ui.auth.ProviderHomeScreen(account, github, mainVm::switchAccount, { mainVm.addAccount("provider:${account.id}") }, mainVm::removeAccount)
        return
    }
    val me = (mainVm.user.collectAsStateWithLifecycle().value as? UiState.Success)?.data?.login

    LaunchedEffect(loggedIn) {
        // A finished sign-in must not leave the sign-in screen in its "waiting for browser" state: the next time it
        // opens (Add another account) it has to wait for a tap instead of starting by itself.
        if (loggedIn) authVm.cancel()
        val route = nav.currentDestination?.route
        if (loggedIn && (route == LOGIN || route == WELCOME)) {
            nav.navigate(HOME) { popUpTo(nav.graph.id) { inclusive = true } }
        } else if (!loggedIn && route != null && route != LOGIN && route != WELCOME) {
            nav.navigate(LOGIN) { popUpTo(nav.graph.id) { inclusive = true } }
        }
    }

    // Switching account (from the menu or from a profile) always lands on Home, showing the new account.
    val activeLogin by container.tokenStore.activeLogin.collectAsStateWithLifecycle()
    var lastActive by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeLogin) {
        val before = lastActive
        if (activeLogin != null) lastActive = activeLogin
        if (loggedIn && before != null && activeLogin != null && !before.equals(activeLogin, ignoreCase = true)) {
            nav.popBackStack(HOME, inclusive = false)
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
            is DeepLink.Run -> actions.run(link.owner, link.name, link.runId)
            is DeepLink.Go -> {
                // Start from Home, so back never lands in whatever was open when the shortcut was tapped.
                nav.popBackStack(HOME, inclusive = false)
                if (link.target == com.gitplay.app.data.LaunchTarget.INBOX) actions.inbox() else container.homeCommand.value = link.target
            }
        }
    }

    val stringArg = { key: String -> navArgument(key) { type = NavType.StringType } }
    // Short, decelerating moves (Material "emphasized"). Only the screen arriving or leaving fades; the one underneath
    // just drifts, so it is a plain translation of a layer that already exists. Less alpha, less offscreen drawing, no stutter.
    val glide = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val moveMs = 280
    val fadeMs = 150

    NavHost(
        nav,
        startDestination = startDestination,
        enterTransition = {
            slideInHorizontally(tween(moveMs, easing = glide)) { it / 5 } + fadeIn(tween(fadeMs, easing = glide))
        },
        exitTransition = {
            slideOutHorizontally(tween(moveMs, easing = glide)) { -it / 12 }
        },
        popEnterTransition = {
            slideInHorizontally(tween(moveMs, easing = glide)) { -it / 12 }
        },
        popExitTransition = {
            slideOutHorizontally(tween(moveMs - 40, easing = glide)) { it / 5 } + fadeOut(tween(fadeMs, easing = glide))
        },
    ) {
        page(WELCOME) {
            ScrollWhenShort {
            WelcomeScreen(
                onFinish = {
                    container.prefs.markIntroSeen()
                    nav.navigate(LOGIN) { popUpTo(WELCOME) { inclusive = true } }
                },
            )
            }
        }

        page(LOGIN) {
            val saved by mainVm.accounts.collectAsStateWithLifecycle()
            val others by container.providers.accounts.collectAsStateWithLifecycle()
            // Back only exists when another account is signed in to go back to.
            val back: (() -> Unit)? = if (saved.isEmpty() && others.isEmpty()) null else ({
                val target = container.tokenStore.returnTo
                when {
                    target != null && target.startsWith("provider:") && others.any { it.id == target.removePrefix("provider:") } ->
                        container.providers.activate(target.removePrefix("provider:"))
                    target != null && saved.any { it.login.equals(target, ignoreCase = true) } -> mainVm.switchAccount(target)
                    saved.isNotEmpty() -> mainVm.switchAccount(saved.first().login)
                    else -> container.providers.activate(others.first().id)
                }
            })
            LoginScreen(authVm, onBack = back)
        }

        page(HOME, maxWidth = androidx.compose.ui.unit.Dp.Unspecified) {
            HomeShell(main = mainVm, explore = exploreVm, work = workVm, prefs = container.prefs, actions = actions, commands = container.homeCommand)
        }

        page(REPO, arguments = listOf(stringArg("owner"), stringArg("name"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val vm: RepoDetailViewModel = viewModel(
                factory = viewModelFactory { initializer { container.stats.view("repo", "$owner/$name"); RepoDetailViewModel(container.gitHub, container.prefs, owner, name) } }
            )
            RepoDetailScreen(vm = vm, actions = actions, prefs = container.prefs)
        }

        page(
            FILE,
            arguments = listOf(
                stringArg("owner"),
                stringArg("name"),
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("ref") { type = NavType.StringType; defaultValue = "" },
                navArgument("line") { type = NavType.IntType; defaultValue = 0 },
                navArgument("find") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val path = decodePathArg(entry.arguments?.getString("path").orEmpty())
            val ref = decodePathArg(entry.arguments?.getString("ref").orEmpty()).ifEmpty { null }
            val line = entry.arguments?.getInt("line") ?: 0
            val find = decodePathArg(entry.arguments?.getString("find").orEmpty())
            val vm: FileViewModel = viewModel(
                factory = viewModelFactory { initializer { container.stats.view("file", "$owner/$name"); FileViewModel(container.gitHub, owner, name, path, ref) } }
            )
            FileViewerScreen(vm = vm, prefs = container.prefs, actions = actions, startLine = line, startQuery = find)
        }

        page(USER, arguments = listOf(stringArg("login"))) { entry ->
            val login = entry.arguments?.getString("login").orEmpty()
            val vm: UserViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { container.stats.view("user"); UserViewModel(container.gitHub, login, isMe = login.equals(me, ignoreCase = true)) }
                }
            )
            val mainRepos by mainVm.repos.collectAsStateWithLifecycle()
            val saved by mainVm.accounts.collectAsStateWithLifecycle()
            UserScreen(
                vm = vm, actions = actions, myRepos = mainRepos.repos.takeIf { !mainRepos.loading },
                onSignOut = mainVm::signOut,
                accounts = saved, activeLogin = me,
                onSwitchAccount = mainVm::switchAccount, onAddAccount = mainVm::addAccount,
            )
        }

        page(STARRED) {
            val vm: StarredViewModel = viewModel(factory = viewModelFactory { initializer { StarredViewModel(container.gitHub) } })
            StarredScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(BOOKMARKS) {
            val vm: SavedReposViewModel = viewModel(factory = viewModelFactory { initializer { SavedReposViewModel(container.gitHub) } })
            BookmarksScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(RECENT) {
            val vm: SavedReposViewModel = viewModel(factory = viewModelFactory { initializer { SavedReposViewModel(container.gitHub) } })
            RecentScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(ORGS) {
            val vm: OrgsViewModel = viewModel(factory = viewModelFactory { initializer { OrgsViewModel(container.gitHub, container.spaces) } })
            OrgsScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(ORG_MANAGE, arguments = listOf(stringArg("login"))) { entry ->
            val login = entry.arguments?.getString("login").orEmpty()
            val vm: OrgManageViewModel = viewModel(
                factory = viewModelFactory { initializer { OrgManageViewModel(container.gitHub, login, me) } }
            )
            com.gitplay.app.ui.user.OrgManageScreen(vm = vm, actions = actions)
        }

        page(DOWNLOADS) {
            com.gitplay.app.ui.downloads.DownloadsScreen(onBack = actions.back, onEdit = actions.textEditor)
        }

        page(DIFF) {
            com.gitplay.app.ui.repo.DiffScreen(prefs = container.prefs, actions = actions)
        }

        page(TEXT_EDITOR, arguments = listOf(navArgument("uri") { type = NavType.StringType; defaultValue = "" })) { entry ->
            val uri = decodePathArg(entry.arguments?.getString("uri").orEmpty())
            val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
            val vm: com.gitplay.app.ui.editor.EditorViewModel = viewModel(
                key = "text-editor:$uri",
                factory = viewModelFactory { initializer { com.gitplay.app.ui.editor.EditorViewModel(appContext, uri) } },
            )
            com.gitplay.app.ui.editor.EditorScreen(vm = vm, prefs = container.prefs, onBack = actions.back)
        }

        page(SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(container) } })
            SettingsScreen(main = mainVm, vm = vm, prefs = container.prefs, onBack = actions.back, onOpenProfile = actions.user, onOpenNotifications = actions.notifications)
        }

        page(ABOUT) {
            AboutScreen(onBack = actions.back, onRepositoryAccess = { mainVm.markInstallOpened() }, onFeedback = actions.feedback)
        }

        page(FEEDBACK) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val vm: FeedbackViewModel = viewModel(factory = viewModelFactory { initializer { FeedbackViewModel(container) } })
            androidx.compose.runtime.LaunchedEffect(Unit) {
                com.gitplay.app.ui.home.FeedbackShortcut.category?.let(vm::setCategory)
                com.gitplay.app.ui.home.FeedbackShortcut.category = null
            }
            FeedbackScreen(vm = vm, onBack = actions.back, onEmail = { emailDeveloper(context) })
        }

        page(STATS) {
            val vm: StatsViewModel = viewModel(factory = viewModelFactory { initializer { StatsViewModel(container) } })
            StatisticsScreen(vm = vm, actions = actions, main = mainVm)
        }

        page(ALL_ACCOUNTS) {
            com.gitplay.app.ui.auth.AllAccountsScreen(onBack = actions.back)
        }

        page(INBOX) {
            val vm: InboxViewModel = viewModel(factory = viewModelFactory { initializer { InboxViewModel(container) } })
            InboxScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(NOTIFICATIONS) {
            NotificationSettingsScreen(prefs = container.prefs, onBack = actions.back, actions = actions)
        }

        page(
            RUN,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("runId") { type = NavType.LongType }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val runId = entry.arguments?.getLong("runId") ?: 0L
            val vm: RunViewModel = viewModel(
                factory = viewModelFactory { initializer { container.stats.view("run", "$owner/$name"); RunViewModel(container.gitHub, owner, name, runId) } }
            )
            val watch = rememberWatchController(container.prefs)
            watch.gate.Dialogs()
            RunScreen(vm = vm, watch = watch, actions = actions)
        }

        page(
            THREAD,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("number") { type = NavType.IntType }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val number = entry.arguments?.getInt("number") ?: 0
            val vm: ThreadViewModel = viewModel(
                factory = viewModelFactory { initializer { container.stats.view("thread", "$owner/$name"); ThreadViewModel(container.gitHub, owner, name, number) } }
            )
            val every by container.prefs.autoRefreshSeconds.collectAsStateWithLifecycle()
            ThreadScreen(vm = vm, owner = owner, name = name, me = me, actions = actions, autoRefreshSeconds = every)
        }

        page(COMMIT, arguments = listOf(stringArg("owner"), stringArg("name"), stringArg("sha"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val sha = entry.arguments?.getString("sha").orEmpty()
            val vm: CommitViewModel = viewModel(
                factory = viewModelFactory { initializer { container.stats.view("commit", "$owner/$name"); CommitViewModel(container.gitHub, owner, name, sha) } }
            )
            CommitScreen(vm = vm, owner = owner, name = name, actions = actions)
        }

        page(NEW_REPO) {
            val vm: NewRepoViewModel = viewModel(factory = viewModelFactory { initializer { NewRepoViewModel(container.gitHub, container.spaces) } })
            NewRepoScreen(vm = vm, actions = actions, onCreated = { mainVm.refresh() })
        }

        page(REPO_SETTINGS, arguments = listOf(stringArg("owner"), stringArg("name"))) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val vm: RepoSettingsViewModel = viewModel(
                factory = viewModelFactory { initializer { RepoSettingsViewModel(container.gitHub, owner, name) } }
            )
            RepoSettingsScreen(vm = vm, actions = actions, onReposChanged = { mainVm.refresh() })
        }

        page(
            EDITOR,
            arguments = listOf(
                stringArg("owner"),
                stringArg("name"),
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("ref") { type = NavType.StringType; defaultValue = "" },
                navArgument("dir") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val path = decodePathArg(entry.arguments?.getString("path").orEmpty())
            val ref = decodePathArg(entry.arguments?.getString("ref").orEmpty()).ifEmpty { null }
            val dir = decodePathArg(entry.arguments?.getString("dir").orEmpty())
            val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
            val vm: FileEditorViewModel = viewModel(
                factory = viewModelFactory { initializer { FileEditorViewModel(container.gitHub, owner, name, path, ref, dir, appContext) } }
            )
            FileEditorScreen(vm = vm, actions = actions, prefs = container.prefs)
        }

        page(
            UPLOAD,
            arguments = listOf(
                stringArg("owner"),
                stringArg("name"),
                navArgument("ref") { type = NavType.StringType; defaultValue = "" },
                navArgument("dir") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val ref = decodePathArg(entry.arguments?.getString("ref").orEmpty()).ifEmpty { null }
            val dir = decodePathArg(entry.arguments?.getString("dir").orEmpty())
            val vm: UploadViewModel = viewModel(
                factory = viewModelFactory { initializer { UploadViewModel(container.gitHub, container.appContext, owner, name, ref, dir) } }
            )
            UploadScreen(vm = vm, actions = actions)
        }

        page(
            NEW_PULL,
            arguments = listOf(stringArg("owner"), stringArg("name"), navArgument("head") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty()
            val name = entry.arguments?.getString("name").orEmpty()
            val head = decodePathArg(entry.arguments?.getString("head").orEmpty()).ifEmpty { null }
            val vm: NewPullViewModel = viewModel(
                factory = viewModelFactory { initializer { NewPullViewModel(container.gitHub, owner, name, head) } }
            )
            NewPullScreen(vm = vm, actions = actions)
        }

        page(EDIT_PROFILE) {
            val vm: EditProfileViewModel = viewModel(factory = viewModelFactory { initializer { EditProfileViewModel(container.gitHub) } })
            EditProfileScreen(vm = vm, actions = actions, onSaved = { mainVm.refresh() })
        }

        page(PROJECTS, arguments = listOf(navArgument("owner") { type = NavType.StringType; defaultValue = "" })) { entry ->
            val owner = entry.arguments?.getString("owner").orEmpty().ifBlank { null }
            val vm: ProjectsViewModel = viewModel(factory = viewModelFactory { initializer { ProjectsViewModel(
                container.projects,
                token = { container.tokenStore.get() },
                probe = { com.gitplay.app.data.probeScopes(container.apiClient) },
                owner = owner,
            ) } })
            ProjectsScreen(vm = vm, prefs = container.prefs, actions = actions, onSignInAgain = mainVm::reauthorize)
        }

        page(PROJECT, arguments = listOf(stringArg("id"))) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val vm: ProjectViewModel = viewModel(factory = viewModelFactory { initializer { ProjectViewModel(container.projects, id) } })
            ProjectScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page("trash") {
            com.gitplay.app.ui.trash.TrashScreen(container, onBack = actions.back)
        }

        page("invitations") {
            com.gitplay.app.ui.manage.InvitationsScreen(container, onBack = actions.back, onOpen = actions.repo)
        }

        page("manage/{owner}/{name}", arguments = listOf(stringArg("owner"), stringArg("name"))) { entry ->
            com.gitplay.app.ui.manage.ManageRepoScreen(
                container,
                entry.arguments?.getString("owner").orEmpty(),
                entry.arguments?.getString("name").orEmpty(),
                onBack = actions.back,
                onGone = actions.back,
            )
        }

        page("local") {
            com.gitplay.app.ui.local.LocalReposScreen(container.localRepos, onBack = actions.back, onOpen = actions.localRepo)
        }

        page("local/{id}", arguments = listOf(stringArg("id"))) { entry ->
            com.gitplay.app.ui.local.LocalRepoScreen(container, entry.arguments?.getString("id").orEmpty(), onBack = actions.back, onOpenRemote = actions.repo)
        }

        page(GISTS) {
            val vm: GistsViewModel = viewModel(factory = viewModelFactory { initializer { GistsViewModel(container.gitHub) } })
            GistsScreen(vm = vm, prefs = container.prefs, actions = actions)
        }

        page(GIST, arguments = listOf(stringArg("id"))) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val vm: GistViewModel = viewModel(factory = viewModelFactory { initializer { container.stats.view("gist"); GistViewModel(container.gitHub, id) } })
            GistScreen(vm = vm, actions = actions)
        }

        page(GIST_EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType; defaultValue = "" })) { entry ->
            val id = entry.arguments?.getString("id").orEmpty().ifEmpty { null }
            val vm: GistEditorViewModel = viewModel(factory = viewModelFactory { initializer { GistEditorViewModel(container.gitHub, id) } })
            GistEditorScreen(vm = vm, actions = actions)
        }

        page(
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

private fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    maxWidth: androidx.compose.ui.unit.Dp = ReadableWidth,
    content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments = arguments) { entry -> GlassPage(maxWidth) { content(entry) } }
