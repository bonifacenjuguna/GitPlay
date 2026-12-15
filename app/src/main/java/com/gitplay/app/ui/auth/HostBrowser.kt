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
import com.gitplay.app.ui.components.Ic
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.*
import com.gitplay.app.ui.components.ErrorState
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
private class ThreadPage(val repo: HostRepo, val changes: Boolean, val thread: HostThread) : Page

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

/** Repository screens shared by every non-GitHub platform. */
@Composable
fun HostBrowser(host: CodeHost, onAccount: () -> Unit) {
    val stack = remember { mutableStateListOf<Page>() }
    var search by remember { mutableStateOf("") }
    val page = stack.lastOrNull()
    val folder = (page as? RepoPage)?.takeIf { it.tab == 0 && it.dir.isNotEmpty() }
    fun back() { if (folder != null) folder.dir = folder.dir.substringBeforeLast('/', "") else stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = page != null) { back() }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(when (page) {
                    null -> "Repositories"
                    is RepoPage -> page.repo.name
                    is FilePage -> page.path.substringAfterLast('/')
                    is ThreadPage -> "#${page.thread.number}"
                }, maxLines = 1)
            },
            navigationIcon = { if (page != null) TextButton(onClick = { back() }) { Text("Back") } },
        )
    }, bottomBar = {
        NavigationBar {
            NavigationBarItem(selected = true, onClick = { stack.clear() }, icon = { Icon(painterResource(Ic.Book), null, Modifier.size(22.dp)) }, label = { Text("Repositories") })
            NavigationBarItem(selected = false, onClick = onAccount, icon = { Icon(painterResource(Ic.SwitchAccount), null, Modifier.size(22.dp)) }, label = { Text("Accounts") })
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (page) {
                null -> Column {
                    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("Search repositories") }, singleLine = true)
                    Load(search, { kotlinx.coroutines.delay(300); host.repos(search.trim()) }) { repos ->
                        if (repos.isEmpty()) Line("No repositories found")
                        LazyColumn { items(repos) { r -> Line(r.name, r.about.ifBlank { r.path }) { stack.add(RepoPage(r)) } } }
                    }
                }
                is RepoPage -> RepoScreen(host, page) { stack.add(it) }
                is FilePage -> Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
                    if (page.path.endsWith(".md", true)) LazyColumn { item { MarkdownText(text, Modifier.padding(16.dp)) } }
                    else LazyColumn(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                        items(text.lines()) { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, softWrap = false) }
                    }
                }
                is ThreadPage -> ThreadView(host, page)
            }
        }
    }
}

@Composable
private fun RepoScreen(host: CodeHost, page: RepoPage, open: (Page) -> Unit) {
    val repo = page.repo
    var picking by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOfNotNull(0 to "Code", 1 to "Commits", host.issuesName?.let { 2 to it }, 3 to host.changeName).forEach { (i, label) ->
                FilterChip(page.tab == i, { page.tab = i }, { Text(label) })
            }
        }
        if (page.tab < 2) TextButton(onClick = { picking = true }) { Text("Branch: ${page.ref}") }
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
            else -> {
                val changes = page.tab == 3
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
private fun ThreadView(host: CodeHost, page: ThreadPage) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val t = page.thread
    Column(Modifier.imePadding()) {
        Box(Modifier.weight(1f)) {
            Load(version, { host.notes(page.repo, page.changes, t.number) }) { notes ->
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(t.title, style = MaterialTheme.typography.titleLarge) }
                    item { MarkdownText(t.body.ifBlank { "No description." }) }
                    items(notes) { n -> Column { Text(n.author, style = MaterialTheme.typography.titleSmall); MarkdownText(n.body) } }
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
