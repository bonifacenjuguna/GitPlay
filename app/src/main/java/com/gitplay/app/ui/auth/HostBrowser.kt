@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.*
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MarkdownText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private sealed interface Page
private class RepoPage(val repo: HostRepo) : Page {
    var tab by mutableIntStateOf(0)
    var ref by mutableStateOf(repo.branch)
    var dir by mutableStateOf("")
}
private class FilePage(val repo: HostRepo, val ref: String, val path: String) : Page
private class EditPage(val repo: HostRepo, val ref: String, val path: String) : Page
private class ThreadPage(val repo: HostRepo, val changes: Boolean, val thread: HostThread) : Page
private class GroupPage(val group: HostRepo) : Page
private class NewIssuePage(val repo: HostRepo) : Page

private enum class Section(val title: String) {
    Projects("Projects"), Starred("Starred"), Groups("Groups"), Todo("To-Do"), Issues("My issues"), Merges("My merge requests")
}

private typealias Run = (suspend () -> String) -> Unit

@Composable
private fun <T> Load(key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var tries by remember { mutableIntStateOf(0) }
    var result by remember(key, tries) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, tries) {
        result = try { Result.success(load()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val r = result
    when {
        r == null -> LoadingState(Modifier.fillMaxSize())
        r.isFailure -> ErrorState(r.exceptionOrNull()?.message ?: "Couldn't load this.", { tries++ }, Modifier.fillMaxSize())
        else -> content(r.getOrThrow())
    }
}

@Composable
private fun Line(title: String, sub: String = "", onClick: (() -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (sub.isBlank()) null else ({ Text(sub, maxLines = 2) }),
        modifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun RepoList(repos: List<HostRepo>, open: (HostRepo) -> Unit) {
    if (repos.isEmpty()) Line("Nothing here yet")
    LazyColumn { items(repos) { r -> Line(r.name, r.about.ifBlank { r.path }) { open(r) } } }
}

/** Repository screens shared by every non-GitHub platform. GitLab adds a side menu and write actions. */
@Composable
fun HostBrowser(host: CodeHost, onAccount: () -> Unit) {
    val gl = host as? GitLabHost
    val stack = remember { mutableStateListOf<Page>() }
    var section by remember { mutableStateOf(Section.Projects) }
    var search by remember { mutableStateOf("") }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val page = stack.lastOrNull()
    val folder = (page as? RepoPage)?.takeIf { it.tab == 0 && it.dir.isNotEmpty() }
    fun back() { if (folder != null) folder.dir = folder.dir.substringBeforeLast('/', "") else stack.removeAt(stack.lastIndex) }
    fun pop(n: Int = 1) = repeat(n) { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    val run: Run = { block ->
        scope.launch {
            val message = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "That didn't work." }
            snack.showSnackbar(message)
        }
    }
    BackHandler(enabled = page != null) { back() }

    val screen: @Composable () -> Unit = {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(when (page) {
                            null -> if (gl == null) "Repositories" else section.title
                            is RepoPage -> page.repo.name
                            is FilePage -> page.path.substringAfterLast('/')
                            is EditPage -> "Edit ${page.path.substringAfterLast('/')}"
                            is ThreadPage -> "#${page.thread.number}"
                            is GroupPage -> page.group.name
                            is NewIssuePage -> "New issue"
                        }, maxLines = 1)
                    },
                    navigationIcon = {
                        if (page != null) TextButton(onClick = { back() }) { Text("Back") }
                        else if (gl != null) TextButton(onClick = { scope.launch { drawer.open() } }) { Text("☰") }
                    },
                    actions = {
                        if (gl != null && page is RepoPage) RepoMenu(gl, page.repo, page.ref, run)
                        if (gl != null && page is FilePage) TextButton(onClick = { stack.add(EditPage(page.repo, page.ref, page.path)) }) { Text("Edit") }
                    },
                )
            },
            bottomBar = {
                if (gl == null) NavigationBar {
                    NavigationBarItem(selected = true, onClick = { stack.clear() }, icon = { Icon(painterResource(Ic.Book), null, Modifier.size(22.dp)) }, label = { Text("Repositories") })
                    NavigationBarItem(selected = false, onClick = onAccount, icon = { Icon(painterResource(Ic.SwitchAccount), null, Modifier.size(22.dp)) }, label = { Text("Accounts") })
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (page) {
                    null -> when (if (gl == null) Section.Projects else section) {
                        Section.Projects -> Column {
                            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Search repositories") }, singleLine = true)
                            Load(search, { kotlinx.coroutines.delay(300); host.repos(search.trim()) }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                        }
                        Section.Starred -> Load(section, { gl!!.starred() }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                        Section.Groups -> Load(section, { gl!!.groups() }) { RepoList(it) { g -> stack.add(GroupPage(g)) } }
                        Section.Todo -> TodoList(gl!!, run) { stack.add(it) }
                        Section.Issues, Section.Merges -> Load(section, { gl!!.mine(section == Section.Merges) }) { list ->
                            if (list.isEmpty()) Line("Nothing assigned to you")
                            LazyColumn { items(list) { t -> Line(t.title, "${t.repo?.path} · #${t.number}") { stack.add(ThreadPage(t.repo!!, t.changes, t)) } } }
                        }
                    }
                    is RepoPage -> RepoScreen(host, gl, page, run) { stack.add(it) }
                    is GroupPage -> Load(page, { gl!!.groupProjects(page.group) }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                    is FilePage -> Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
                        if (page.path.endsWith(".md", true)) LazyColumn { item { MarkdownText(text, Modifier.padding(16.dp)) } }
                        else LazyColumn(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                            items(text.lines()) { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, softWrap = false) }
                        }
                    }
                    is EditPage -> Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
                        var draft by remember(text) { mutableStateOf(text) }
                        var message by remember { mutableStateOf("Update ${page.path.substringAfterLast('/')}") }
                        Column(Modifier.imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f).fillMaxWidth(), textStyle = TextStyle(fontFamily = FontFamily.Monospace))
                            OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), label = { Text("Commit message") }, singleLine = true)
                            TextButton(enabled = message.isNotBlank() && draft != text, onClick = {
                                run { gl!!.editFile(page.repo, page.ref, page.path, draft, message.trim()); pop(2); "Committed to ${page.ref}" }
                            }) { Text("Commit to ${page.ref}") }
                        }
                    }
                    is NewIssuePage -> Column(Modifier.imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        var title by remember { mutableStateOf("") }
                        var text by remember { mutableStateOf("") }
                        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 4)
                        TextButton(enabled = title.isNotBlank(), onClick = { run { gl!!.createIssue(page.repo, title.trim(), text); pop(); "Issue created" } }) { Text("Create issue") }
                    }
                    is ThreadPage -> ThreadView(host, gl, page, run)
                }
            }
        }
    }

    if (gl == null) screen() else ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Text("GitLab", Modifier.padding(horizontal = 28.dp, vertical = 20.dp), style = MaterialTheme.typography.titleLarge)
                Section.entries.forEach { s ->
                    NavigationDrawerItem(
                        label = { Text(s.title) }, selected = s == section && page == null,
                        onClick = { section = s; stack.clear(); scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                HorizontalDivider(Modifier.padding(16.dp))
                NavigationDrawerItem(label = { Text("Accounts") }, selected = false, onClick = onAccount, modifier = Modifier.padding(horizontal = 12.dp))
            }
        },
    ) { screen() }
}

@Composable
private fun TodoList(gl: GitLabHost, run: Run, open: (Page) -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    Load(version, { gl.todos() }) { list ->
        if (list.isEmpty()) Line("All caught up")
        LazyColumn {
            items(list) { t ->
                ListItem(
                    headlineContent = { Text(t.title, maxLines = 2) },
                    supportingContent = { Text("${t.author} · ${t.state}", maxLines = 1) },
                    trailingContent = { TextButton(onClick = { run { gl.done(t.todo); version++; "Marked done" } }) { Text("Done") } },
                    modifier = Modifier.clickable { open(ThreadPage(t.repo!!, t.changes, t)) },
                )
            }
        }
    }
}

@Composable
private fun RepoMenu(gl: GitLabHost, repo: HostRepo, ref: String, run: Run) {
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var starred by remember(repo.id) { mutableStateOf(false) }
    LaunchedEffect(repo.id) { starred = runCatching { repo.id in gl.starredIds() }.getOrDefault(false) }
    TextButton(onClick = { menu = true }) { Text("⋮") }
    DropdownMenu(menu, { menu = false }) {
        DropdownMenuItem({ Text(if (starred) "Unstar" else "Star") }, { menu = false; run { gl.star(repo, !starred); starred = !starred; if (starred) "Starred" else "Unstarred" } })
        DropdownMenuItem({ Text("New branch from $ref") }, { menu = false; naming = true })
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New branch") },
            text = { OutlinedTextField(name, { name = it.trim() }, singleLine = true, label = { Text("Branch name") }) },
            confirmButton = { TextButton(enabled = name.isNotEmpty(), onClick = { naming = false; run { gl.createBranch(repo, name, ref); "Branch $name created" } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RepoScreen(host: CodeHost, gl: GitLabHost?, page: RepoPage, run: Run, open: (Page) -> Unit) {
    val repo = page.repo
    var picking by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOfNotNull(0 to "Code", 1 to "Commits", host.issuesName?.let { 2 to it }, 3 to host.changeName, if (gl != null) 4 to "Pipelines" else null).forEach { (i, label) ->
                FilterChip(page.tab == i, { page.tab = i }, { Text(label) })
            }
        }
        if (page.tab < 2 || page.tab == 4) TextButton(onClick = { picking = true }) { Text("Branch: ${page.ref}") }
        when (page.tab) {
            0 -> Load(page.ref to page.dir, { host.tree(repo, page.ref, page.dir) }) { entries ->
                val readme = entries.firstOrNull { !it.dir && it.name.equals("README.md", true) }
                LazyColumn {
                    items(entries) { e ->
                        Line(if (e.dir) "${e.name}/" else e.name) { if (e.dir) page.dir = e.path else open(FilePage(repo, page.ref, e.path)) }
                    }
                    if (readme != null) item { Line("Read ${readme.name}", "Open the formatted README") { open(FilePage(repo, page.ref, readme.path)) } }
                }
            }
            1 -> Load(page.ref, { host.commits(repo, page.ref) }) { list ->
                LazyColumn { items(list) { Line(it.title, "${it.author} · ${it.date}") } }
            }
            4 -> {
                var version by remember { mutableIntStateOf(0) }
                Load(page.ref to version, { gl!!.pipelines(repo, page.ref) }) { list ->
                    if (list.isEmpty()) Line("No pipelines on this branch")
                    LazyColumn {
                        items(list) { p ->
                            ListItem(
                                headlineContent = { Text("${p.status} · #${p.id}") },
                                supportingContent = { Text("${p.ref} · ${p.date}") },
                                trailingContent = {
                                    Row {
                                        if (p.status == "running" || p.status == "pending") TextButton(onClick = { run { gl!!.pipelineAction(repo, p.id, false); version++; "Cancelled" } }) { Text("Cancel") }
                                        TextButton(onClick = { run { gl!!.pipelineAction(repo, p.id, true); version++; "Retrying" } }) { Text("Retry") }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            else -> {
                val changes = page.tab == 3
                if (gl != null && !changes) TextButton(onClick = { open(NewIssuePage(repo)) }) { Text("New issue") }
                Load(page.tab, { host.threads(repo, changes) }) { list ->
                    if (list.isEmpty()) Line("Nothing here yet")
                    LazyColumn { items(list) { t -> Line(t.title, "#${t.number} · ${t.state} · ${t.author}") { open(ThreadPage(repo, changes, t)) } } }
                }
            }
        }
    }
    if (picking) ModalBottomSheet(onDismissRequest = { picking = false }) {
        Box(Modifier.height(360.dp)) {
            Load(repo.id, { host.branches(repo) }) { names ->
                LazyColumn { items(names) { n -> Line(n) { page.ref = n; page.dir = ""; picking = false } } }
            }
        }
    }
}

@Composable
private fun ThreadView(host: CodeHost, gl: GitLabHost?, page: ThreadPage, run: Run) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val t = page.thread
    var state by remember { mutableStateOf(t.state) }
    Column(Modifier.imePadding()) {
        Box(Modifier.weight(1f)) {
            Load(version, { host.notes(page.repo, page.changes, t.number) }) { notes ->
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(t.title, style = MaterialTheme.typography.titleLarge) }
                    item { Text(state, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                    item { MarkdownText(t.body.ifBlank { "No description." }) }
                    items(notes) { n -> Column { Text(n.author, style = MaterialTheme.typography.titleSmall); MarkdownText(n.body) } }
                }
            }
        }
        if (gl != null) Row(Modifier.padding(horizontal = 8.dp)) {
            if (state == "opened") TextButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, false); state = "closed"; "Closed" } }) { Text("Close") }
            if (state == "closed") TextButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, true); state = "opened"; "Reopened" } }) { Text("Reopen") }
            if (page.changes && state == "opened") TextButton(onClick = { run { gl.merge(page.repo, t.number); state = "merged"; "Merged" } }) { Text("Merge") }
        }
        error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Comment") }, maxLines = 4)
        TextButton(enabled = !sending && draft.isNotBlank(), onClick = {
            sending = true
            error = null
            scope.launch {
                try {
                    host.comment(page.repo, page.changes, t.number, draft.trim())
                    draft = ""
                    version++
                } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Couldn't send." }
                sending = false
            }
        }) { Text(if (sending) "Sending…" else "Send") }
    }
}
