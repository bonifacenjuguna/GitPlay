@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
private class NewPullPage(val repo: HostRepo) : Page
private class DiffPage(val repo: HostRepo, val number: String) : Page

private enum class Section { Repos, Starred, Groups, Todo, Issues, Merges, Review }

private val gitLabSections = listOf(Section.Repos, Section.Starred, Section.Groups, Section.Todo, Section.Issues, Section.Merges)
private val bitbucketSections = listOf(Section.Repos, Section.Groups, Section.Merges, Section.Review)

private fun Section.title(gitLab: Boolean) = when (this) {
    Section.Repos -> if (gitLab) "Projects" else "Repositories"
    Section.Starred -> "Starred"
    Section.Groups -> if (gitLab) "Groups" else "Projects"
    Section.Todo -> "To-Do"
    Section.Issues -> "My issues"
    Section.Merges -> if (gitLab) "My merge requests" else "My pull requests"
    Section.Review -> "To review"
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

/** Repository screens shared by every non-GitHub platform. GitLab and Bitbucket add a side menu and write actions. */
@Composable
fun HostBrowser(host: CodeHost, onAccount: () -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val tools = host as? WriteHost
    val stack = remember { mutableStateListOf<Page>() }
    var section by remember { mutableStateOf(Section.Repos) }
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
                            null -> if (tools == null) "Repositories" else section.title(gl != null)
                            is RepoPage -> page.repo.name
                            is FilePage -> page.path.substringAfterLast('/')
                            is EditPage -> "Edit ${page.path.substringAfterLast('/')}"
                            is ThreadPage -> "#${page.thread.number}"
                            is GroupPage -> page.group.name
                            is NewIssuePage -> "New issue"
                            is NewPullPage -> "New pull request"
                            is DiffPage -> "Changes in #${page.number}"
                        }, maxLines = 1)
                    },
                    navigationIcon = {
                        if (page != null) TextButton(onClick = { back() }) { Text("Back") }
                        else if (tools != null) TextButton(onClick = { scope.launch { drawer.open() } }) { Text("☰") }
                    },
                    actions = {
                        if (tools != null && page is RepoPage) RepoMenu(tools, page, run)
                        if (tools != null && page is FilePage) TextButton(onClick = { stack.add(EditPage(page.repo, page.ref, page.path)) }) { Text("Edit") }
                    },
                )
            },
            bottomBar = {
                if (tools == null) NavigationBar {
                    NavigationBarItem(selected = true, onClick = { stack.clear() }, icon = { Icon(painterResource(Ic.Book), null, Modifier.size(22.dp)) }, label = { Text("Repositories") })
                    NavigationBarItem(selected = false, onClick = onAccount, icon = { Icon(painterResource(Ic.SwitchAccount), null, Modifier.size(22.dp)) }, label = { Text("Accounts") })
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (page) {
                    null -> when (if (tools == null) Section.Repos else section) {
                        Section.Repos -> Column {
                            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Search repositories") }, singleLine = true)
                            Load(search, { kotlinx.coroutines.delay(300); host.repos(search.trim()) }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                        }
                        Section.Starred -> Load(section, { gl!!.starred() }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                        Section.Groups -> Load(section, { gl?.groups() ?: bb!!.projects() }) { RepoList(it) { g -> stack.add(GroupPage(g)) } }
                        Section.Todo -> TodoList(gl!!, run) { stack.add(it) }
                        Section.Issues, Section.Merges, Section.Review -> Load(section, { if (section == Section.Review) bb!!.toReview() else tools!!.mine(section == Section.Merges) }) { list ->
                            if (list.isEmpty()) Line(when {
                                gl != null -> "Nothing assigned to you"
                                section == Section.Review -> "No reviews waiting in the 20 latest repositories of each workspace"
                                else -> "You have no open pull requests"
                            })
                            LazyColumn { items(list) { t -> Line(t.title, "${t.repo?.path} · #${t.number}") { stack.add(ThreadPage(t.repo!!, t.changes, t)) } } }
                        }
                    }
                    is RepoPage -> RepoScreen(host, page, run) { stack.add(it) }
                    is GroupPage -> Load(page, { gl?.groupProjects(page.group) ?: bb!!.projectRepos(page.group) }) { RepoList(it) { r -> stack.add(RepoPage(r)) } }
                    is FilePage -> Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
                        if (page.path.endsWith(".md", true)) LazyColumn { item { MarkdownText(text, Modifier.padding(16.dp)) } }
                        else LazyColumn(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                            items(text.lines()) { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, softWrap = false) }
                        }
                    }
                    is EditPage -> Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
                        if ('\u0000' in text || '\uFFFD' in text) { Line("This isn't a text file, so it can't be edited here"); return@Load }
                        var draft by remember(text) { mutableStateOf(text) }
                        var message by remember { mutableStateOf("Update ${page.path.substringAfterLast('/')}") }
                        Column(Modifier.imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f).fillMaxWidth(), textStyle = TextStyle(fontFamily = FontFamily.Monospace))
                            OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), label = { Text("Commit message") }, singleLine = true)
                            TextButton(enabled = message.isNotBlank() && draft != text, onClick = {
                                run {
                                    require(host.file(page.repo, page.ref, page.path) == text) { "This file changed since you opened it. Copy your edit, then open it again." }
                                    tools!!.editFile(page.repo, page.ref, page.path, draft, message.trim()); pop(2); "Committed to ${page.ref}" }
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
                    is ThreadPage -> ThreadView(host, page, run) { stack.add(it) }
                    is NewPullPage -> NewPull(bb!!, page.repo, run) { pop() }
                    is DiffPage -> Load(page, { bb!!.diff(page.repo, page.number) }) { diff ->
                        LazyColumn(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                            items(diff.lines()) {
                                val color = if (it.startsWith("+")) MaterialTheme.colorScheme.primary else if (it.startsWith("-")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                Text(it, color = color, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }

    if (tools == null) screen() else ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Text(if (gl != null) "GitLab" else "Bitbucket", Modifier.padding(horizontal = 28.dp, vertical = 20.dp), style = MaterialTheme.typography.titleLarge)
                (if (gl != null) gitLabSections else bitbucketSections).forEach { s ->
                    NavigationDrawerItem(
                        label = { Text(s.title(gl != null)) }, selected = s == section && page == null,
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
private fun Confirm(title: String, text: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { dismiss(); confirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BranchSheet(host: CodeHost, repo: HostRepo, dismiss: () -> Unit, pick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Box(Modifier.height(360.dp)) {
            Load(repo.id, { host.branches(repo) }) { names ->
                LazyColumn { items(names) { n -> Line(n) { pick(n); dismiss() } } }
            }
        }
    }
}

@Composable
private fun NewPull(bb: BitbucketHost, repo: HostRepo, run: Run, done: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(repo.branch) }
    var picking by remember { mutableStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { picking = 1 }) { Text("From: ${source.ifEmpty { "choose a branch" }}") }
        TextButton(onClick = { picking = 2 }) { Text("Into: $target") }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 4)
        TextButton(enabled = !sending && title.isNotBlank() && source.isNotEmpty() && source != target, onClick = {
            sending = true
            run {
                try { bb.createPull(repo, title.trim(), text, source, target) } finally { sending = false }
                done(); "Pull request created"
            }
        }) { Text("Create pull request") }
    }
    if (picking != 0) BranchSheet(bb, repo, { picking = 0 }) { if (picking == 1) source = it else target = it }
}

@Composable
private fun RepoMenu(tools: WriteHost, page: RepoPage, run: Run) {
    val gl = tools as? GitLabHost
    val bb = tools as? BitbucketHost
    val repo = page.repo
    val ref = page.ref
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var starred by remember(repo.id) { mutableStateOf(false) }
    LaunchedEffect(repo.id) { starred = gl != null && runCatching { repo.id in gl.starredIds() }.getOrDefault(false) }
    TextButton(onClick = { menu = true }) { Text("⋮") }
    DropdownMenu(menu, { menu = false }) {
        if (gl != null) DropdownMenuItem({ Text(if (starred) "Unstar" else "Star") }, { menu = false; run { gl.star(repo, !starred); starred = !starred; if (starred) "Starred" else "Unstarred" } })
        DropdownMenuItem({ Text("New branch from $ref") }, { menu = false; naming = true })
        if (bb != null && ref != repo.branch) DropdownMenuItem({ Text("Delete branch $ref") }, { menu = false; deleting = true })
    }
    if (deleting && bb != null) Confirm("Delete branch?", "$ref will be deleted on Bitbucket.", "Delete", { deleting = false }) {
        run { bb.deleteBranch(repo, ref); page.ref = repo.branch; page.dir = ""; "Branch $ref deleted" }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New branch") },
            text = { OutlinedTextField(name, { name = it.trim() }, singleLine = true, label = { Text("Branch name") }) },
            confirmButton = { TextButton(enabled = name.isNotEmpty(), onClick = { naming = false; run { tools.createBranch(repo, name, ref); "Branch $name created" } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RepoScreen(host: CodeHost, page: RepoPage, run: Run, open: (Page) -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val tools = host as? WriteHost
    val repo = page.repo
    var picking by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOfNotNull(0 to "Code", 1 to "Commits", host.issuesName?.let { 2 to it }, 3 to host.changeName, if (tools != null) 4 to "Pipelines" else null).forEach { (i, label) ->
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
                if (bb != null) TextButton(onClick = { run { bb.runPipeline(repo, page.ref); version++; "Pipeline started" } }) { Text("Run pipeline on ${page.ref}") }
                Load(page.ref to version, { tools!!.pipelines(repo, page.ref) }) { list ->
                    if (list.isEmpty()) Line("No pipelines on this branch")
                    LazyColumn {
                        items(list) { p ->
                            ListItem(
                                headlineContent = { Text("${p.status} · #${p.label}") },
                                supportingContent = { Text("${p.ref} · ${p.date}") },
                                trailingContent = {
                                    Row {
                                        if (p.running) TextButton(onClick = { run { if (gl != null) gl.pipelineAction(repo, p.id, false) else bb!!.stopPipeline(repo, p.id); version++; "Stopping" } }) { Text("Stop") }
                                        if (gl != null) TextButton(onClick = { run { gl.pipelineAction(repo, p.id, true); version++; "Retrying" } }) { Text("Retry") }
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
                if (bb != null && changes) TextButton(onClick = { open(NewPullPage(repo)) }) { Text("New pull request") }
                Load(page.tab, { host.threads(repo, changes) }) { list ->
                    if (list.isEmpty()) Line("Nothing here yet")
                    LazyColumn { items(list) { t -> Line(t.title, "#${t.number} · ${t.state} · ${t.author}") { open(ThreadPage(repo, changes, t)) } } }
                }
            }
        }
    }
    if (picking) BranchSheet(host, repo, { picking = false }) { page.ref = it; page.dir = "" }
}

@Composable
private fun ThreadView(host: CodeHost, page: ThreadPage, run: Run, open: (Page) -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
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
        var asking by remember { mutableStateOf("") }
        var review by remember { mutableStateOf("") }
        if (bb != null) LaunchedEffect(t.number) { review = runCatching { bb.myReview(page.repo, t.number) }.getOrDefault("") }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            if (gl != null && state == "opened") TextButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, false); state = "closed"; "Closed" } }) { Text("Close") }
            if (gl != null && state == "closed") TextButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, true); state = "opened"; "Reopened" } }) { Text("Reopen") }
            if (bb != null) TextButton(onClick = { open(DiffPage(page.repo, t.number)) }) { Text("View changes") }
            if (bb != null && state == "open") {
                val approved = review == "approved"
                val requested = review == "changes_requested"
                TextButton(onClick = { run { bb.review(page.repo, t.number, "approve", !approved); review = if (approved) "" else "approved"; if (approved) "Approval removed" else "Approved" } }) { Text(if (approved) "Unapprove" else "Approve") }
                TextButton(onClick = { run { bb.review(page.repo, t.number, "request-changes", !requested); review = if (requested) "" else "changes_requested"; if (requested) "Request withdrawn" else "Changes requested" } }) { Text(if (requested) "Withdraw request" else "Request changes") }
            }
            if (page.changes && (state == "opened" || state == "open")) TextButton(onClick = { asking = "Merge" }) { Text("Merge") }
            if (bb != null && state == "open") TextButton(onClick = { asking = "Decline" }) { Text("Decline") }
        }
        if (asking.isNotEmpty()) {
            val merging = asking == "Merge"
            Confirm("$asking #${t.number}?", t.title, asking, { asking = "" }) {
                run {
                    if (merging) (host as WriteHost).merge(page.repo, t.number) else bb!!.decline(page.repo, t.number)
                    state = if (merging) "merged" else "declined"
                    if (merging) "Merged" else "Declined"
                }
            }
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
