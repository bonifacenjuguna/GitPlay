@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.gitplay.app.ui.auth

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.GitPlayApp
import com.gitplay.app.R
import com.gitplay.app.data.*
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.ui.code.CodeBlock
import com.gitplay.app.notify.PipelineWatcher
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.home.DrawerItem
import com.gitplay.app.ui.home.DrawerLabel
import com.gitplay.app.ui.home.SwitchPill
import com.gitplay.app.ui.repo.PillTabs
import com.gitplay.app.ui.repo.ReleaseTags
import com.gitplay.app.ui.theme.StatusColors
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private sealed interface Page
private class RepoPage(val repo: HostRepo) : Page {
    var tab by mutableIntStateOf(0)
    var ref by mutableStateOf(repo.branch)
    var dir by mutableStateOf("")
}
private class FilePage(val repo: HostRepo, val ref: String, val path: String) : Page
private class NewFilePage(val repo: HostRepo, val ref: String, val dir: String) : Page

/** Goes up after any commit that adds, moves or removes files, so the file list reloads. */
private var treeStamp by mutableIntStateOf(0)

private data class Picked(val uri: Uri, val name: String, val size: Long)

private fun picked(context: android.content.Context, uri: Uri): Picked {
    var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "file" }
    var size = -1L
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                it.getString(0)?.let { n -> name = n }
                if (!it.isNull(1)) size = it.getLong(1)
            }
        }
    }
    return Picked(uri, name, size)
}

private fun sizeText(bytes: Long) = when {
    bytes < 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "%.1f MB".format(bytes / 1048576.0)
}

private fun badPath(path: String) = path.isBlank() || path.startsWith("/") || path.endsWith("/") || path.split('/').any { it.isBlank() || it == "." || it == ".." }
private class EditPage(val repo: HostRepo, val ref: String, val path: String) : Page
private class ThreadPage(val repo: HostRepo, val changes: Boolean, val thread: HostThread) : Page
private class GroupPage(val group: HostRepo) : Page
private class NewIssuePage(val repo: HostRepo) : Page
/** [source] and [target] fill the form in when it is opened from Compare. */
private class NewPullPage(val repo: HostRepo, val source: String = "", val target: String = repo.branch) : Page
private class ComparePage(val repo: HostRepo, from: String, to: String) : Page {
    var from by mutableStateOf(from)
    var to by mutableStateOf(to)
}
private class DiffPage(val repo: HostRepo, val number: String) : Page
private class ChecksPage(val repo: HostRepo, val number: String) : Page
private class CommitPage(val repo: HostRepo, val commit: HostCommit) : Page
private class SearchPage(val repo: HostRepo, val ref: String) : Page
private class JobsPage(val repo: HostRepo, val pipeline: HostRun) : Page
private class JobPage(val repo: HostRepo, val job: HostRun, val pipeline: String = "") : Page

private class HostTab(val label: String, val title: String, val icon: Int, val sections: List<Section>)

private enum class Section { Repos, Starred, Groups, Todo, Issues, Merges, Review, Watch }

/** The signed-in account of the screen, so a repository menu can pin pipelines for the right one. */
private val LocalAccount = staticCompositionLocalOf<ProviderAccount?> { null }

/** The label of a section in the menu, and in the pill strip above its list. */
private fun Section.title(gitLab: Boolean) = when (this) {
    Section.Repos -> if (gitLab) "Projects" else "Repositories"
    Section.Starred -> "Starred"
    Section.Groups -> if (gitLab) "Groups" else "Projects"
    Section.Todo -> "To-Do"
    Section.Issues -> "My issues"
    Section.Merges -> if (gitLab) "My merge requests" else "My pull requests"
    Section.Review -> "To review"
    Section.Watch -> "Pipeline watch"
}

private fun Section.pill(gitLab: Boolean) = when (this) {
    Section.Repos -> "All"
    Section.Issues -> "Issues"
    Section.Merges -> if (gitLab) "Merge requests" else "Pull requests"
    Section.Watch -> "Pipelines"
    else -> title(gitLab)
}

private typealias Run = (suspend () -> String) -> Unit

/**
 * What to tell the person when a request fails. A dropped connection says so in the words the GitHub screens use, which
 * also lets the error card reload by itself the moment the connection returns.
 */
private fun Throwable.hostMessage(fallback: String): String = when (this) {
    is java.net.UnknownHostException, is java.net.ConnectException -> "$MSG_OFFLINE."
    is java.net.SocketTimeoutException -> "The request timed out. Try again."
    is java.io.IOException -> "Network error. Check your connection."
    else -> message ?: fallback
}

/**
 * Loads something and shows it the way the GitHub screens do: skeleton rows while waiting, the same error card with
 * retry, and pull to refresh that keeps what is on screen until the new result arrives.
 */
@Composable
private fun <T> Load(
    key: Any,
    load: suspend () -> T,
    modifier: Modifier = Modifier.fillMaxSize(),
    refreshable: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    var tries by remember { mutableIntStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(key, tries) {
        refreshing = true
        val r = try { Result.success(load()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
        result = r
        refreshing = false
    }
    val r = result
    val body: @Composable BoxScope.() -> Unit = {
        when {
            r == null -> SkeletonList()
            r.isFailure -> ErrorState(r.exceptionOrNull()?.hostMessage("Couldn't load this.") ?: "Couldn't load this.", { tries++ }, Modifier.align(Alignment.Center))
            else -> content(r.getOrThrow())
        }
    }
    if (refreshable) GitPullToRefresh(refreshing && r != null, { tries++ }, modifier, body) else Box(modifier, content = body)
}

private fun threadStatus(state: String, changes: Boolean): ThreadStatus {
    val s = state.lowercase()
    return when {
        "merge" in s || s == "completed" -> ThreadStatus("Merged", StatusColors.Merged, Ic.Pull)
        s in OpenStates -> ThreadStatus("Open", StatusColors.Open, if (changes) Ic.Pull else Ic.Issue)
        else -> ThreadStatus(
            if ("declin" in s) "Declined" else if (s.isBlank()) "Closed" else s.replaceFirstChar { it.uppercase() },
            StatusColors.Closed, if (changes) Ic.Pull else Ic.IssueClosed,
        )
    }
}

private val OpenStates = setOf("opened", "open", "active", "new", "proposed", "committed", "to do", "doing", "approved")

private fun runStatus(p: HostRun): ThreadStatus {
    val s = p.status.lowercase()
    val label = p.status.replaceFirstChar { it.uppercase() }
    return when {
        p.running -> ThreadStatus(label, StatusColors.Pending, Ic.Play)
        "success" in s || "succeed" in s || "passed" in s -> ThreadStatus(label, StatusColors.Open, Ic.CheckCircle)
        "fail" in s || "error" in s -> ThreadStatus(label, StatusColors.Closed, Ic.ErrorCircle)
        else -> ThreadStatus(label, StatusColors.Draft, Ic.Commit)
    }
}

// ---------- Rows: the same ruled rows as the GitHub lists ----------

@Composable
private fun HostRepoRow(repo: HostRepo, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().rowRule().clickable(onClick = onClick).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(scheme.primary.copy(alpha = 0.12f)), Alignment.Center) {
                Icon(painterResource(Ic.Book), null, Modifier.size(14.dp), tint = scheme.primary)
            }
            Text(repo.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (repo.about.isNotBlank()) Text(repo.about, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Mono(repo.path)
    }
}

@Composable
private fun RepoList(repos: List<HostRepo>, bottom: androidx.compose.ui.unit.Dp, open: (HostRepo) -> Unit) {
    if (repos.isEmpty()) {
        MessageState(painterResource(Ic.Book), "Nothing here yet", "There are no repositories to show.", Modifier.padding(top = 48.dp))
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = bottom)) {
        items(repos) { r -> HostRepoRow(r) { open(r) } }
    }
}

@Composable
private fun FileRow(name: String, isDir: Boolean, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = ScreenPadding, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FileTypeIcon(name, isDir)
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RowDivider()
    }
}

@Composable
private fun ThreadRow(t: HostThread, changes: Boolean, showRepo: Boolean, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val s = threadStatus(t.state, changes)
    Row(Modifier.fillMaxWidth().rowRule().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(s.label, s.color, s.icon)
                Mono("#${t.number}")
            }
            Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(if (showRepo) t.repo?.path else null, t.author.ifBlank { null }).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

/** Pull and merge requests that can still be approved by a swipe. */
private val SwipeStates = setOf("opened", "open", "active")

/**
 * A merge or pull request row. Swipe right to approve without opening it, left to open it in the browser. The row snaps back
 * either way, so nothing is lost if the swipe was a slip.
 */
@Composable
private fun PullRow(host: CodeHost, t: HostThread, repo: HostRepo, showRepo: Boolean, run: Run, onClick: () -> Unit) {
    val review = host as? ReviewHost
    if (review == null || t.state.lowercase() !in SwipeStates) {
        ThreadRow(t, true, showRepo, onClick)
        return
    }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> run { review.approveQuick(repo, t.number); "Approved #${t.number}" }
            SwipeToDismissBoxValue.EndToStart -> uri.openUri(review.pullLink(repo, t.number))
            else -> Unit
        }
        false
    })
    val direction = state.dismissDirection
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            if (direction != SwipeToDismissBoxValue.Settled) {
                val approving = direction == SwipeToDismissBoxValue.StartToEnd
                Row(
                    Modifier.fillMaxSize().background(if (approving) StatusColors.Open else scheme.primary).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (approving) Arrangement.Start else Arrangement.End,
                ) {
                    Icon(painterResource(if (approving) Ic.CheckCircle else Ic.OpenNew), null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (approving) "Approve" else "Open in browser", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) {
        // Solid only while it is being dragged, so the row looks the same as every other at rest.
        Box(Modifier.then(if (direction != SwipeToDismissBoxValue.Settled) Modifier.background(scheme.surfaceContainerLowest) else Modifier)) {
            ThreadRow(t, true, showRepo, onClick)
        }
    }
}

@Composable
private fun CommitRow(c: HostCommit, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().rowRule().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(Ic.Commit), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(c.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${c.author} · ${c.date}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun Empty(icon: Int, title: String, message: String) =
    MessageState(painterResource(icon), title, message, Modifier.padding(top = 48.dp))

// ---------- Pieces shared by the pages ----------

/** The branch pill: the same soft capsule as the account switch in the menu. */
@Composable
private fun BranchPill(ref: String, dir: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.07f)).clickable(onClick = onClick).padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Ic.Branch), null, Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(ref, Modifier.widthIn(max = 200.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
        }
        if (dir.isNotEmpty()) Mono("/$dir", Modifier.weight(1f, fill = false))
    }
}

/**
 * The comment pill: glass like the search field, with Send inside it. While it has the keyboard, and [formatting] is on,
 * a row of Markdown keys sits above it.
 */
@Composable
private fun Composer(value: String, onChange: (String) -> Unit, sending: Boolean, formatting: Boolean = true, onSend: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    // The parent clears the text after a comment is sent; follow it.
    LaunchedEffect(value) { if (field.text != value) field = TextFieldValue(value, TextRange(value.length)) }
    val edit: (TextFieldValue) -> Unit = { field = it; onChange(it.text) }
    Column {
        if (formatting && focused) MarkdownBar(field, edit, Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(top = 6.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 6.dp).heightIn(min = 48.dp)
                .liquidGlass(RoundedCornerShape(26.dp), 40.dp, rememberAmbient()).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Write a comment", style = MaterialTheme.typography.bodyLarge, color = muted)
                BasicTextField(
                    value = field, onValueChange = edit, modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
            IconButton(enabled = !sending && value.isNotBlank(), onClick = onSend) { Icon(painterResource(Ic.Send), "Send") }
        }
    }
}

@Composable
private fun Confirm(title: String, text: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { dismiss(); confirm() }) { Text(action, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BranchSheet(host: CodeHost, repo: HostRepo, current: String, dismiss: () -> Unit, pick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Box(Modifier.height(360.dp)) {
            Load(repo.id, { host.branches(repo) }, refreshable = false) { names ->
                LazyColumn {
                    items(names) { n ->
                        Row(
                            Modifier.fillMaxWidth().clickable { pick(n); dismiss() }.padding(horizontal = ScreenPadding, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(painterResource(Ic.Branch), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (n == current) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderDrawerHeader(account: ProviderAccount, onAccounts: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 26.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier.size(82.dp).clip(CircleShape)
                    .border(2.dp, Brush.sweepGradient(listOf(scheme.primary, scheme.primary.copy(alpha = 0.25f), scheme.primary)), CircleShape)
                    .padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (account.avatarUrl.isNotBlank()) Avatar(account.avatarUrl, 72.dp, openable = false)
                else Box(Modifier.size(72.dp).clip(CircleShape).background(Color(account.provider.color)), Alignment.Center) {
                    Text(account.provider.mark, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                }
            }
            SwitchPill(emptyList(), onAccounts)
        }
        Column {
            Text(account.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painterResource(when (account.provider) { Provider.GitLab -> R.drawable.logo_gitlab; Provider.Bitbucket -> R.drawable.logo_bitbucket; Provider.Azure -> R.drawable.logo_azure }),
                    account.provider.label, Modifier.size(16.dp),
                )
                Text(
                    "@${account.handle}" + account.server.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Repository screens shared by every non-GitHub platform. They are built from the same pieces as the GitHub client:
 * the glass side menu behind the hamburger, the floating bottom bar, the pill tab strip, the search pill, ruled rows
 * and status pills. GitLab, Bitbucket and Azure DevOps all add write actions and a Work tab.
 */
@Composable
fun HostBrowser(account: ProviderAccount, host: CodeHost, onAccount: () -> Unit, onSettings: () -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val az = host as? AzureHost
    val tools = host as? WriteHost
    val stack = remember { mutableStateListOf<Page>() }
    var everything by remember { mutableStateOf(false) }
    val waiting by (LocalContext.current.applicationContext as GitPlayApp).container.pipelines.reviews.collectAsState()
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
            val message = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { e.hostMessage("That didn't work.") }
            snack.showSnackbar(message)
        }
    }
    val reposSections = listOf(Section.Repos)
    val librarySections = when {
        gl != null -> listOf(Section.Starred, Section.Groups)
        tools != null -> listOf(Section.Groups)
        else -> emptyList()
    }
    val workSections = when {
        gl != null -> listOf(Section.Issues, Section.Merges, Section.Todo, Section.Watch)
        bb != null -> listOf(Section.Merges, Section.Review, Section.Watch)
        az != null -> listOf(Section.Issues, Section.Merges, Section.Review, Section.Watch)
        else -> emptyList()
    }
    val rail = useSideRail()
    val ambient = rememberAmbient()
    val backdrop = rememberGraphicsLayer()
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }
    val go: (Section) -> Unit = { s -> section = s; stack.clear(); scope.launch { drawer.close() } }
    val repoTitle = if (gl != null) "Projects" else "Repositories"
    // Bottom bar: Repos, then the library (Starred and Groups, or Projects), then Work. Accounts live in the menu header.
    val tabs = remember(gl != null, tools != null) {
        buildList {
            add(HostTab("Repos", repoTitle, Ic.Book, reposSections))
            if (librarySections.isNotEmpty()) add(
                if (gl != null) HostTab("Starred", "Library", R.drawable.ic_menu_star, librarySections)
                else HostTab("Projects", "Projects", Ic.Org, librarySections),
            )
            if (workSections.isNotEmpty()) add(HostTab("Work", "Work", Ic.Work, workSections))
        }
    }
    val current = tabs.firstOrNull { section in it.sections } ?: tabs.first()
    val navItems = remember(tabs) { tabs.map { t -> NavBarItem(t.label) { painterResource(t.icon) } } }
    val selectedTab = tabs.indexOf(current)
    val onTab: (Int) -> Unit = { i -> if (tabs[i] != current) section = tabs[i].sections.first() }
    val openWeb = androidx.compose.ui.platform.LocalUriHandler.current
    val webHome = account.webBase

    if (everything) {
        BackHandler { everything = false }
        AllAccountsScreen { everything = false }
        return
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && page != null) { back() }
    BackHandler(enabled = !drawer.isOpen && page == null && section != Section.Repos) { section = Section.Repos }

    CompositionLocalProvider(LocalAccount provides account) {
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = page == null || drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(minOf(LocalConfiguration.current.screenWidthDp.dp * 0.8f, 300.dp)).liquidGlass(
                    RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp), 28.dp, ambient,
                    blur = 14.dp, tint = 0.88f,
                ),
                drawerContainerColor = Color.Transparent,
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    ProviderDrawerHeader(account) { scope.launch { drawer.close() }; onAccount() }
                    DrawerLabel("Library")
                    DrawerItem(repoTitle, painterResource(Ic.Book)) { go(Section.Repos) }
                    if (gl != null) DrawerItem("Starred", painterResource(R.drawable.ic_menu_star)) { go(Section.Starred) }
                    if (tools != null) DrawerItem(Section.Groups.title(gl != null), painterResource(Ic.Org)) { go(Section.Groups) }
                    if (workSections.isNotEmpty()) {
                        DrawerLabel("Activity")
                        DrawerItem("All accounts", painterResource(Ic.People), badge = waiting.size.takeIf { it > 0 }?.toString()) { scope.launch { drawer.close() }; everything = true }
                        if (gl != null) DrawerItem(Section.Todo.title(true), painterResource(Ic.CheckCircle)) { go(Section.Todo) }
                        if (gl != null || az != null) DrawerItem(if (az != null) "My work items" else Section.Issues.title(true), painterResource(R.drawable.ic_menu_assigned)) { go(Section.Issues) }
                        DrawerItem(Section.Merges.title(gl != null), painterResource(Ic.Pull)) { go(Section.Merges) }
                        if (bb != null || az != null) DrawerItem(Section.Review.title(false), painterResource(R.drawable.ic_menu_review)) { go(Section.Review) }
                        DrawerItem(Section.Watch.title(false), painterResource(Ic.Play)) { go(Section.Watch) }
                    }
                    DrawerLabel("App")
                    DrawerItem("Settings", painterResource(R.drawable.ic_menu_settings)) { scope.launch { drawer.close() }; onSettings() }
                    DrawerItem("Open on ${account.provider.label}", painterResource(Ic.OpenNew)) { scope.launch { drawer.close() }; openWeb.openUri(webHome) }
                    Text(
                        "GitPlay v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 22.dp),
                    )
                }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            topBar = { OfflineBanner() },
            snackbarHost = { SnackbarHost(snack) },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad).belowOfflineBanner().drawBehind { ambient(Offset.Zero) }) {
                MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(background = Color.Transparent, surface = Color.Transparent)) {
                    Box(
                        Modifier.fillMaxSize().padding(start = if (rail && page == null) 80.dp else 0.dp)
                            .wrapContentWidth().widthIn(max = ReadableWidth).fillMaxSize()
                            .drawWithContent {
                                backdrop.record { this@drawWithContent.drawContent() }
                                drawLayer(backdrop)
                            },
                    ) {
                        if (page == null) RootScreen(
                            host = host, section = section,
                            sections = current.sections,
                            title = current.title,
                            onSection = { section = it },
                            search = search, onSearch = { search = it },
                            onMenu = openMenu, run = run, open = { stack.add(it) },
                        ) else Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                            PageScreen(host, page, run, { back() }, { n -> pop(n) }, { stack.add(it) })
                        }
                    }
                }
                if (page == null) {
                    if (rail) NavigationRail(
                        Modifier.align(Alignment.CenterStart),
                        containerColor = Color.Transparent,
                        windowInsets = WindowInsets(0),
                    ) {
                        Spacer(Modifier.weight(1f))
                        navItems.forEachIndexed { i, item ->
                            NavigationRailItem(selected = i == selectedTab, onClick = { onTab(i) }, icon = { Icon(item.icon(), null) }, label = { Text(item.label) })
                        }
                        Spacer(Modifier.weight(1f))
                    } else FloatingNavBar(
                        items = navItems, backdrop = backdrop, selectedIndex = selectedTab, onSelect = onTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
    }
}

/** A main tab: the title bar with the hamburger, the pill strip for its lists, then the list. */
@Composable
private fun RootScreen(
    host: CodeHost,
    section: Section,
    sections: List<Section>,
    title: String,
    onSection: (Section) -> Unit,
    search: String,
    onSearch: (String) -> Unit,
    onMenu: () -> Unit,
    run: Run,
    open: (Page) -> Unit,
) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val az = host as? AzureHost
    val tools = host as? WriteHost
    val clear = navBarClearance()
    Column(Modifier.fillMaxSize()) {
        MenuTopBar(title = title, onMenu = onMenu)
        if (sections.size > 1) PillTabs(sections.map { if (az != null && it == Section.Issues) "Work items" else it.pill(gl != null) }, sections.indexOf(section).coerceAtLeast(0)) { onSection(sections[it]) }
        Box(Modifier.weight(1f)) {
            when (section) {
                Section.Repos -> Column(Modifier.fillMaxSize()) {
                    SearchField(search, onSearch, "Search repositories")
                    Load(search, { delay(300); host.repos(search.trim()) }, Modifier.weight(1f)) { RepoList(it, clear) { r -> open(RepoPage(r)) } }
                }
                Section.Starred -> Load(section, { gl!!.starred() }) { RepoList(it, clear) { r -> open(RepoPage(r)) } }
                Section.Groups -> Load(section, { gl?.groups() ?: bb?.projects() ?: az!!.projects() }) { RepoList(it, clear) { g -> open(GroupPage(g)) } }
                Section.Todo -> TodoList(gl!!, run, clear) { open(it) }
                Section.Watch -> PipelineWatchList(clear, run, open)
                Section.Issues, Section.Merges, Section.Review -> Load(section, { if (section == Section.Review) (bb?.toReview() ?: az!!.toReview()) else tools!!.mine(section == Section.Merges) }) { list ->
                    if (list.isEmpty()) Empty(
                        Ic.CheckCircle, "All clear",
                        when {
                            gl != null -> "Nothing is assigned to you."
                            section == Section.Issues -> "No work items are assigned to you."
                            section == Section.Review && az != null -> "No pull requests are waiting for your review."
                            section == Section.Review -> "No reviews waiting in the 20 latest repositories of each workspace."
                            else -> "You have no open pull requests."
                        },
                    ) else LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = clear)) {
                        items(list) { t -> if (t.changes) PullRow(host, t, t.repo!!, true, run) { open(ThreadPage(t.repo!!, true, t)) } else ThreadRow(t, false, true, { open(ThreadPage(t.repo!!, false, t)) }) }
                    }
                }
            }
        }
    }
}

/**
 * The pipeline watch list: every pinned repository of every connected account with its newest result. Red and green
 * come from the last background check, so the list opens at once and works offline.
 */
@Composable
private fun PipelineWatchList(bottom: androidx.compose.ui.unit.Dp, run: Run, open: (Page) -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as GitPlayApp).container
    val here = LocalAccount.current
    val pins by container.pipelines.pins.collectAsState()
    val shots by container.pipelines.snapshots.collectAsState()
    val accounts by container.providers.accounts.collectAsState()
    LaunchedEffect(pins.size) { if (pins.isNotEmpty()) PipelineWatcher.refreshNow(context) }
    var branchFor by remember { mutableStateOf<PinnedPipeline?>(null) }
    branchFor?.let { pin ->
        val branches by produceState<List<String>?>(null, pin.key) {
            val account = accounts.firstOrNull { it.id == pin.accountId }
            value = runCatching { account?.let { container.providers.host(it)?.branches(pin.repo()) } }.getOrNull().orEmpty()
        }
        AlertDialog(
            onDismissRequest = { branchFor = null },
            title = { Text("Watch which branch?") },
            text = {
                val list = branches
                when {
                    list == null -> Text("Loading branches…")
                    list.isEmpty() -> Text("Couldn't load the branches. Switch to that account and try again.")
                    else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                        list.take(40).forEach { b ->
                            TextButton(onClick = {
                                container.pipelines.moveBranch(pin.key, b)
                                PipelineWatcher.refreshNow(context)
                                branchFor = null
                            }, enabled = b != pin.branch) { Text(if (b == pin.branch) "$b (current)" else b) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { branchFor = null }) { Text("Cancel") } },
        )
    }
    if (pins.isEmpty()) {
        Empty(Ic.Play, "Nothing pinned", "Open a repository, tap the menu and choose Watch pipelines. Its latest result shows here, and you get a notification when a run finishes.")
        return
    }
    val scheme = MaterialTheme.colorScheme
    LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = bottom)) {
        items(pins, key = { it.key }) { pin ->
            val account = accounts.firstOrNull { it.id == pin.accountId }
            val shot = shots[pin.key]
            val look = if (shot == null || shot.status.isBlank()) null else runStatus(HostRun(shot.runId, shot.status, pin.branch, shot.date, shot.label))
            Row(
                Modifier.fillMaxWidth().rowRule().clickable {
                    if (account != null && account.id == here?.id) open(RepoPage(pin.repo()).also { it.tab = 4 })
                    else run { "Switch to ${account?.provider?.label ?: "that account"} to open ${pin.name}." }
                }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(painterResource(look?.icon ?: Ic.Play), null, Modifier.size(22.dp), tint = look?.color ?: scheme.outline)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(pin.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(account?.provider?.mark.orEmpty(), style = MaterialTheme.typography.labelMedium, color = scheme.outline)
                    }
                    Text(
                        if (look == null) (if (shot == null) "Checking…" else "No pipeline runs yet")
                        else listOf(look.label, "#${shot!!.label}", pin.branch, shot.date).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = look?.color ?: scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val now = System.currentTimeMillis()
                    val notes = listOfNotNull(
                        if (pin.mutedUntil > now) "Muted" else null,
                        if (pin.failuresOnly) "Failures only" else null,
                    )
                    Mono(if (notes.isEmpty()) pin.path else pin.path + " · " + notes.joinToString(", "))
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options for ${pin.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem({ Text(if (pin.failuresOnly) "Notify for every result" else "Notify only on failures") }, {
                            menu = false
                            container.pipelines.update(pin.key) { it.copy(failuresOnly = !it.failuresOnly) }
                        })
                        if (pin.mutedUntil > System.currentTimeMillis()) {
                            DropdownMenuItem({ Text("Unmute") }, {
                                menu = false
                                container.pipelines.update(pin.key) { it.copy(mutedUntil = 0L) }
                            })
                        } else {
                            DropdownMenuItem({ Text("Mute for 1 hour") }, {
                                menu = false
                                container.pipelines.update(pin.key) { it.copy(mutedUntil = System.currentTimeMillis() + 3_600_000L) }
                            })
                            DropdownMenuItem({ Text("Mute for 1 day") }, {
                                menu = false
                                container.pipelines.update(pin.key) { it.copy(mutedUntil = System.currentTimeMillis() + 86_400_000L) }
                            })
                        }
                        if (shot != null && shot.runId.isNotBlank() && look != null && shot.health != PipelineHealth.RUNNING) {
                            DropdownMenuItem({ Text("Re-run latest") }, {
                                menu = false
                                run {
                                    val host = account?.let { container.providers.host(it) } ?: throw IllegalStateException("Sign in to that account first")
                                    rerunPipeline(host, pin.repo(), shot.runId, pin.branch)
                                    PipelineWatcher.refreshNow(context, force = true)
                                    "Running ${pin.name} again"
                                }
                            })
                        }
                        DropdownMenuItem({ Text("Change branch") }, { menu = false; branchFor = pin })
                        DropdownMenuItem({ Text("Stop watching") }, {
                            menu = false
                            container.pipelines.unpin(pin.key)
                            PipelineWatcher.sync(context)
                            run { "Stopped watching ${pin.name}" }
                        })
                    }
                }
            }
        }
    }
}

/** A pushed page: back arrow and title in the same capsule bar every GitHub screen uses. */
@Composable
private fun PageScreen(host: CodeHost, page: Page, run: Run, back: () -> Unit, pop: (Int) -> Unit, open: (Page) -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val az = host as? AzureHost
    val tools = host as? WriteHost
    when (page) {
        is RepoPage -> {
            BackTopBar(page.repo.name, back, subtitle = page.repo.path, actions = {
                if (tools != null) {
                    IconButton(onClick = { open(SearchPage(page.repo, page.ref)) }) { Icon(Icons.Default.Search, "Search") }
                    RepoMenu(tools, page, run, open)
                }
            })
            RepoScreen(host, page, run, open)
        }
        is GroupPage -> {
            BackTopBar(page.group.name, back)
            Load(page, { gl?.groupProjects(page.group) ?: bb?.projectRepos(page.group) ?: az!!.projectRepos(page.group) }) { RepoList(it, 12.dp) { r -> open(RepoPage(r)) } }
        }
        is FilePage -> {
            val name = page.path.substringAfterLast('/')
            BackTopBar(name, back, subtitle = page.path.substringBeforeLast('/', "").ifEmpty { null }, actions = {
                if (tools != null) {
                    IconButton(onClick = { open(EditPage(page.repo, page.ref, page.path)) }) { Icon(Icons.Default.Edit, "Edit") }
                    FileMenu(tools, page, run, pop)
                }
            })
            FileBody(host, page)
        }
        is EditPage -> {
            BackTopBar("Edit ${page.path.substringAfterLast('/')}", back)
            Load(page, { host.file(page.repo, page.ref, page.path) }, refreshable = false) { text ->
                if ('\u0000' in text || '\uFFFD' in text) {
                    Empty(Ic.File, "Can't edit this file", "This isn't a text file, so it can't be edited here.")
                    return@Load
                }
                var draft by remember(text) { mutableStateOf(text) }
                var message by remember { mutableStateOf("Update ${page.path.substringAfterLast('/')}") }
                Column(Modifier.fillMaxSize().imePadding().padding(horizontal = ScreenPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        draft, { draft = it }, Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    )
                    OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Commit message") }, singleLine = true)
                    Button(
                        enabled = message.isNotBlank() && draft != text, modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            run {
                                require(host.file(page.repo, page.ref, page.path) == text) { "This file changed since you opened it. Copy your edit, then open it again." }
                                tools!!.editFile(page.repo, page.ref, page.path, draft, message.trim()); treeStamp++; pop(2); "Committed to ${page.ref}"
                            }
                        },
                    ) { Text("Commit to ${page.ref}") }
                }
            }
        }
        is NewFilePage -> {
            BackTopBar("New file", back, subtitle = "${page.repo.name} · ${page.ref}")
            Column(Modifier.fillMaxSize().imePadding().padding(horizontal = ScreenPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var name by remember { mutableStateOf("") }
                var text by remember { mutableStateOf("") }
                var message by remember { mutableStateOf("") }
                val prefix = if (page.dir.isEmpty()) "" else page.dir + "/"
                val path = prefix + name.trim()
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("File name") }, singleLine = true,
                    prefix = if (prefix.isEmpty()) null else ({ Text(prefix, maxLines = 1, overflow = TextOverflow.Ellipsis) }),
                    supportingText = { Text("Use a / in the name to make folders, like docs/guide.md") },
                    isError = name.isNotBlank() && badPath(name.trim()),
                )
                OutlinedTextField(
                    text, { text = it }, Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Content") },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                )
                OutlinedTextField(
                    message, { message = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true,
                    label = { Text("Commit message") }, placeholder = { Text("Add ${name.trim().substringAfterLast('/').ifEmpty { "file" }}") },
                )
                Button(
                    enabled = name.isNotBlank() && !badPath(name.trim()), modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        run {
                            require(path !in tools!!.existing(page.repo, page.ref, path.substringBeforeLast('/', ""))) { "A file called ${path.substringAfterLast('/')} is already there. Open it and edit it instead." }
                            tools.commit(page.repo, page.ref, message.trim().ifEmpty { "Add ${path.substringAfterLast('/')}" }, listOf(FileChange.Put(path, text.toByteArray(), false)))
                            treeStamp++; pop(1); "Created ${path.substringAfterLast('/')}"
                        }
                    },
                ) { Text("Commit to ${page.ref}") }
            }
        }
        is NewIssuePage -> {
            BackTopBar(if (az != null) "New work item" else "New issue", back)
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var title by remember { mutableStateOf("") }
                var text by remember { mutableStateOf("") }
                var type by remember { mutableStateOf("") }
                if (az != null) Load(page.repo.id, { az.itemTypes(page.repo) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), refreshable = false) { types ->
                    LaunchedEffect(types) { if (type.isEmpty()) type = types.firstOrNull { it == "Task" } ?: types.firstOrNull().orEmpty() }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { FilterChip(it == type, { type = it }, { Text(it, maxLines = 1) }) }
                    }
                }
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Title") }, singleLine = true)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Description") }, minLines = 4)
                Button(enabled = title.isNotBlank() && (az == null || type.isNotEmpty()), modifier = Modifier.fillMaxWidth(), onClick = { run { if (az != null) az.createItem(page.repo, type, title.trim(), text) else gl!!.createIssue(page.repo, title.trim(), text); pop(1); if (az != null) "Work item created" else "Issue created" } }) { Text(if (az != null) "Create work item" else "Create issue") }
            }
        }
        is NewPullPage -> {
            BackTopBar(if (gl != null) "New merge request" else "New pull request", back)
            NewPull(host, page.repo, run, { t, d, s, b -> if (gl != null) gl.createMerge(page.repo, t, d, s, b) else bb?.createPull(page.repo, t, d, s, b) ?: az!!.createPull(page.repo, t, d, s, b) }, if (gl != null) "Merge request" else "Pull request", page.source, page.target) { pop(1) }
        }
        is ThreadPage -> {
            BackTopBar("#${page.thread.number}", back, subtitle = page.repo.path)
            ThreadView(host, page, run, open)
        }
        is DiffPage -> {
            BackTopBar("Changes in #${page.number}", back, subtitle = page.repo.path)
            ReviewDiffScreen(host as ReviewHost, page.repo, page.number, { gl?.mergeChanges(page.repo, page.number) ?: bb?.diff(page.repo, page.number) ?: az!!.diff(page.repo, page.number) }, run)
        }
        is ChecksPage -> {
            BackTopBar("Checks on #${page.number}", back, subtitle = page.repo.path)
            val uri = androidx.compose.ui.platform.LocalUriHandler.current
            ChecksList(host as ReviewHost, page.repo, page.number, { uri.openUri(it) }) { runStatus(it) }
        }
        is CommitPage -> {
            BackTopBar(page.commit.title, back, subtitle = "${page.commit.author} · ${page.commit.date}")
            DiffLoader(page, { gl?.commitDiff(page.repo, page.commit.id) ?: bb?.commitDiff(page.repo, page.commit.id) ?: az!!.commitDiff(page.repo, page.commit.id) })
        }
        is ComparePage -> {
            BackTopBar("Compare branches", back, subtitle = page.repo.path)
            CompareScreen(tools!!, page, open)
        }
        is SearchPage -> {
            BackTopBar("Search", back, subtitle = "${page.repo.path} · ${page.ref}")
            SearchScreen(tools!!, page, open)
        }
        is JobsPage -> {
            BackTopBar("Pipeline #${page.pipeline.label}", back, subtitle = "${page.pipeline.ref} · ${page.repo.path}")
            Load(page, { gl?.jobs(page.repo, page.pipeline.id) ?: bb?.steps(page.repo, page.pipeline.id) ?: az!!.steps(page.repo, page.pipeline.id) }) { jobs ->
                if (jobs.isEmpty()) Empty(Ic.Play, "Nothing to show", "This pipeline has no ${if (gl != null) "jobs" else "steps"} yet.")
                else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) {
                    items(jobs) { j ->
                        val s = runStatus(j)
                        Column(Modifier.fillMaxWidth().rowRule().clickable { open(JobPage(page.repo, j, page.pipeline.id)) }.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(s.label, s.color, s.icon)
                                Mono(j.ref)
                            }
                            Text(j.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (j.date.isNotBlank()) Text(j.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        is JobPage -> {
            val j = page.job
            BackTopBar(j.label, back, subtitle = "${j.ref} · ${j.status}", actions = {
                if (gl != null) {
                    val action = when {
                        j.running -> "cancel" to "Cancel"
                        j.status == "manual" -> "play" to "Run"
                        else -> "retry" to "Retry"
                    }
                    TextButton(onClick = { run { gl.jobAction(page.repo, j.id, action.first); pop(1); "${action.second}: ${j.label}" } }) { Text(action.second) }
                }
            })
            val prefs = (LocalContext.current.applicationContext as GitPlayApp).container.prefs
            val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
            Load(page, { gl?.jobLog(page.repo, j.id) ?: bb?.stepLog(page.repo, page.pipeline, j.id) ?: az!!.stepLog(page.repo, page.pipeline, j.id) }) { log ->
                if (log.isBlank()) Empty(Ic.Code, "No log yet", "This job hasn't printed anything. Pull down to refresh.")
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    CodeBlock(code = log, fileName = "job.log", showHeader = false, lineNumbers = true, fontSize = fontSize, collapseAfter = 0)
                }
            }
        }
    }
}

/** Loads a unified diff and draws it with the colours the GitHub diff view uses. */
@Composable
private fun DiffLoader(key: Any, load: suspend () -> String) {
    Load(key, load) { diff -> DiffText(diff) }
}

/** A unified diff, drawn with the colours the GitHub diff view uses. */
@Composable
private fun DiffText(diff: String) {
    Box(Modifier.fillMaxSize()) {
        if (diff.isBlank()) Empty(Ic.Code, "No changes", "There are no file changes to show.")
        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // File headers become separators; the rest is the unified diff the GitHub diff view already draws.
            val cleaned = remember(diff) {
                diff.lineSequence().mapNotNull { l ->
                    when {
                        l.startsWith("diff --git") -> "@@ " + l.substringAfter(" b/", l.removePrefix("diff --git "))
                        l.startsWith("index ") || l.startsWith("--- ") || l.startsWith("+++ ") || l.startsWith("new file") || l.startsWith("deleted file") || l.startsWith("similarity") -> null
                        else -> l
                    }
                }.joinToString("\n")
            }
            DiffBody(cleaned, "")
        }
    }
}

@Composable
private fun FileBody(host: CodeHost, page: FilePage) {
    val prefs = (LocalContext.current.applicationContext as GitPlayApp).container.prefs
    val lineNumbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    Load(page, { host.file(page.repo, page.ref, page.path) }) { text ->
        val name = page.path.substringAfterLast('/')
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (renderMd && name.endsWith(".md", true)) MarkdownText(text, Modifier.padding(ScreenPadding))
            else CodeBlock(code = text, fileName = name, showHeader = false, lineNumbers = lineNumbers, fontSize = fontSize, collapseAfter = 0)
        }
    }
}

@Composable
private fun TodoList(gl: GitLabHost, run: Run, bottom: androidx.compose.ui.unit.Dp, open: (Page) -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    Load(version, { gl.todos() }) { list ->
        if (list.isEmpty()) Empty(Ic.CheckCircle, "All caught up", "Your to-do list is empty.")
        else LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = bottom)) {
            item {
                TextButton(onClick = { run { gl.markAllDone(); version++; "All marked done" } }) { Text("Mark all done (${list.size})") }
            }
            items(list) { t ->
                ThreadRow(t, t.changes, true, { open(ThreadPage(t.repo!!, t.changes, t)) }, trailing = {
                    TextButton(onClick = { run { gl.done(t.todo); version++; "Marked done" } }) { Text("Done") }
                })
            }
        }
    }
}

@Composable
private fun NewPull(host: CodeHost, repo: HostRepo, run: Run, create: suspend (String, String, String, String) -> Unit, noun: String, initialSource: String = "", initialTarget: String = repo.branch, done: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var source by remember { mutableStateOf(initialSource) }
    var target by remember { mutableStateOf(initialTarget) }
    var picking by remember { mutableStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(false, { picking = 1 }, { Text("From: ${source.ifEmpty { "choose a branch" }}", maxLines = 1) }, leadingIcon = { Icon(painterResource(Ic.Branch), null, Modifier.size(16.dp)) })
            FilterChip(false, { picking = 2 }, { Text("Into: $target", maxLines = 1) }, leadingIcon = { Icon(painterResource(Ic.Branch), null, Modifier.size(16.dp)) })
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Title") }, singleLine = true)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), label = { Text("Description") }, minLines = 4)
        Button(enabled = !sending && title.isNotBlank() && source.isNotEmpty() && source != target, modifier = Modifier.fillMaxWidth(), onClick = {
            sending = true
            run {
                try { create(title.trim(), text, source, target) } finally { sending = false }
                done(); "$noun created"
            }
        }) { Text("Create ${noun.lowercase()}") }
    }
    if (picking != 0) BranchSheet(host, repo, if (picking == 1) source else target, { picking = 0 }) { if (picking == 1) source = it else target = it }
}

/** Starts a pipeline on the branch; asks which one when the repository has several. */
@Composable
private fun RunBuild(az: AzureHost, repo: HostRepo, ref: String, run: Run, done: () -> Unit) {
    var choices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = ScreenPadding)) {
        FilledTonalButton(onClick = {
            run {
                val all = az.definitions(repo)
                when {
                    all.isEmpty() -> "This repository has no pipelines yet."
                    all.size == 1 -> { az.runBuild(repo, ref, all[0].first); done(); "Pipeline started" }
                    else -> { choices = all; menu = true; "Choose a pipeline" }
                }
            }
        }) {
            Icon(painterResource(Ic.Play), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Run pipeline on $ref", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(menu, { menu = false }) {
            choices.forEach { (id, name) -> DropdownMenuItem({ Text(name) }, { menu = false; run { az.runBuild(repo, ref, id); done(); "Pipeline started" } }) }
        }
    }
}

@Composable
private fun FileMenu(tools: WriteHost, page: FilePage, run: Run, pop: (Int) -> Unit) {
    val context = LocalContext.current
    val name = page.path.substringAfterLast('/')
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) run {
            val data = tools.raw(page.repo, page.ref, page.path)
            withContext(Dispatchers.IO) { requireNotNull(context.contentResolver.openOutputStream(uri)) { "Couldn't write that file." }.use { it.write(data) } }
            "Saved $name (${sizeText(data.size.toLong())})"
        }
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(painterResource(Ic.MoreHoriz), "More") }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("Download") }, { menu = false; save.launch(name) })
            DropdownMenuItem({ Text("Copy path") }, { menu = false; copyText(context, "File path", page.path) })
            DropdownMenuItem({ Text("Rename or move") }, { menu = false; renaming = true })
            DropdownMenuItem({ Text("Delete file", color = MaterialTheme.colorScheme.error) }, { menu = false; deleting = true })
        }
    }
    if (deleting) Confirm("Delete file?", "$name will be deleted from ${page.ref} in a new commit. You can restore it from the history.", "Delete", { deleting = false }) {
        run { tools.commit(page.repo, page.ref, "Delete $name", listOf(FileChange.Remove(page.path))); treeStamp++; pop(1); "Deleted $name" }
    }
    if (renaming) {
        var target by remember { mutableStateOf(page.path) }
        val clean = target.trim()
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename or move") },
            text = {
                OutlinedTextField(
                    target, { target = it }, shape = RoundedCornerShape(16.dp), label = { Text("New path") },
                    supportingText = { Text("Change the folders in the path to move the file") }, isError = clean.isNotEmpty() && badPath(clean),
                )
            },
            confirmButton = {
                TextButton(enabled = clean != page.path && !badPath(clean), onClick = {
                    renaming = false
                    run {
                        require(clean !in tools.existing(page.repo, page.ref, clean.substringBeforeLast('/', ""))) { "Something called ${clean.substringAfterLast('/')} is already there." }
                        tools.commit(page.repo, page.ref, "Rename $name to ${clean.substringAfterLast('/')}".takeIf { clean.substringBeforeLast('/', "") == page.path.substringBeforeLast('/', "") } ?: "Move $name to ${clean.substringBeforeLast('/', "top folder")}", listOf(FileChange.Move(page.path, clean)))
                        treeStamp++; pop(1); "Moved to $clean"
                    }
                }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RepoMenu(tools: WriteHost, page: RepoPage, run: Run, open: (Page) -> Unit) {
    val gl = tools as? GitLabHost
    val bb = tools as? BitbucketHost
    val az = tools as? AzureHost
    val repo = page.repo
    val ref = page.ref
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var uploads by remember { mutableStateOf<List<Picked>>(emptyList()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uploads = uris.map { picked(context, it) }
    }
    val account = LocalAccount.current
    val container = (context.applicationContext as GitPlayApp).container
    val pins by container.pipelines.pins.collectAsState()
    var starred by remember(repo.id) { mutableStateOf(false) }
    LaunchedEffect(repo.id) { starred = gl != null && runCatching { repo.id in gl.starredIds() }.getOrDefault(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(painterResource(Ic.MoreHoriz), "More") }
        DropdownMenu(menu, { menu = false }) {
            if (gl != null) DropdownMenuItem({ Text(if (starred) "Unstar" else "Star") }, { menu = false; run { gl.star(repo, !starred); starred = !starred; if (starred) "Starred" else "Unstarred" } })
            if (gl != null || bb != null || az != null) {
                val clone = if (az != null) az.webUrl(repo) else "${gl?.base ?: "https://bitbucket.org"}/${repo.path}.git"
                DropdownMenuItem({ Text("Copy clone URL") }, { menu = false; copyText(context, "Clone URL", clone) })
                DropdownMenuItem({ Text("Share link") }, { menu = false; shareText(context, clone.removeSuffix(".git")) })
            }
            DropdownMenuItem({ Text("New file") }, { menu = false; open(NewFilePage(repo, ref, page.dir)) })
            DropdownMenuItem({ Text("Upload files") }, { menu = false; pick.launch(arrayOf("*/*")) })
            DropdownMenuItem({ Text("Search") }, { menu = false; open(SearchPage(repo, ref)) })
            if (account != null) {
                val pin = PinnedPipeline(account.id, repo.id, repo.path, repo.name, repo.branch)
                val watching = pins.any { it.key == pin.key }
                DropdownMenuItem({ Text(if (watching) "Stop watching pipelines" else "Watch pipelines") }, {
                    menu = false
                    run {
                        if (watching) { container.pipelines.unpin(pin.key); PipelineWatcher.sync(context); "Stopped watching ${repo.name}" }
                        else if (!container.pipelines.pin(pin)) "You can watch up to $MAX_PINNED_PIPELINES repositories. Stop watching one first."
                        else { PipelineWatcher.sync(context); PipelineWatcher.refreshNow(context); "Watching ${repo.name}. You will be told when a pipeline on ${repo.branch} finishes." }
                    }
                })
            }
            DropdownMenuItem({ Text("Compare branches") }, { menu = false; open(ComparePage(repo, repo.branch, ref)) })
            DropdownMenuItem({ Text("New branch from $ref") }, { menu = false; naming = true })
            if ((bb != null || gl != null) && ref != repo.branch) DropdownMenuItem({ Text("Delete branch $ref") }, { menu = false; deleting = true })
        }
    }
    if (deleting && (bb != null || gl != null)) Confirm("Delete branch?", "$ref will be deleted on ${if (gl != null) "GitLab" else "Bitbucket"}.", "Delete", { deleting = false }) {
        run { if (gl != null) gl.deleteBranch(repo, ref) else bb!!.deleteBranch(repo, ref); page.ref = repo.branch; page.dir = ""; "Branch $ref deleted" }
    }
    if (uploads.isNotEmpty()) {
        var message by remember(uploads) { mutableStateOf("") }
        val tooBig = uploads.any { it.size > MAX_TRANSFER }
        val fallback = if (uploads.size == 1) "Add ${uploads[0].name}" else "Add ${uploads.size} files"
        AlertDialog(
            onDismissRequest = { uploads = emptyList() },
            title = { Text(if (uploads.size == 1) "Upload 1 file" else "Upload ${uploads.size} files") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("To ${if (page.dir.isEmpty()) "the top folder" else page.dir} on $ref", style = MaterialTheme.typography.bodySmall)
                    Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        uploads.forEach { Text("${it.name}  ${sizeText(it.size)}".trim(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) }
                    }
                    if (tooBig) Text("Files over 25 MB can't be uploaded from the phone.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(message, { message = it }, singleLine = true, shape = RoundedCornerShape(16.dp), label = { Text("Commit message") }, placeholder = { Text(fallback) })
                }
            },
            confirmButton = {
                TextButton(enabled = !tooBig, onClick = {
                    val files = uploads
                    uploads = emptyList()
                    run {
                        val taken = tools.existing(repo, ref, page.dir)
                        val changes = files.map { f ->
                            val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(f.uri)?.use { it.readBytes() } }
                                ?: throw IllegalStateException("Couldn't read ${f.name}.")
                            require(bytes.size <= MAX_TRANSFER) { "${f.name} is over 25 MB." }
                            val path = if (page.dir.isEmpty()) f.name else "${page.dir}/${f.name}"
                            FileChange.Put(path, bytes, path in taken)
                        }
                        tools.commit(repo, ref, message.trim().ifEmpty { fallback }, changes)
                        treeStamp++
                        val replaced = changes.count { (it as FileChange.Put).replace }
                        (if (changes.size == 1) "Uploaded ${files[0].name}" else "Uploaded ${changes.size} files") + if (replaced > 0) " ($replaced replaced)" else ""
                    }
                }) { Text("Upload") }
            },
            dismissButton = { TextButton(onClick = { uploads = emptyList() }) { Text("Cancel") } },
        )
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New branch") },
            text = { OutlinedTextField(name, { name = it.trim() }, singleLine = true, shape = RoundedCornerShape(16.dp), label = { Text("Branch name") }) },
            confirmButton = { TextButton(enabled = name.isNotEmpty(), onClick = { naming = false; run { tools.createBranch(repo, name, ref); "Branch $name created" } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RepoScreen(host: CodeHost, page: RepoPage, run: Run, open: (Page) -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val az = host as? AzureHost
    val tools = host as? WriteHost
    val repo = page.repo
    var picking by remember { mutableStateOf(false) }
    val tabs = listOfNotNull(0 to "Code", 1 to "Commits", host.issuesName?.let { 2 to it }, 3 to host.changeName, if (tools != null) 4 to "Pipelines" else null, if (tools != null) 5 to (if (tools.hasReleases) "Releases" else "Tags") else null)
    Column(Modifier.fillMaxSize()) {
        PillTabs(tabs.map { it.second }, tabs.indexOfFirst { it.first == page.tab }.coerceAtLeast(0)) { page.tab = tabs[it].first }
        if (page.tab < 2 || page.tab >= 4) BranchPill(page.ref, if (page.tab == 0) page.dir else "") { picking = true }
        Box(Modifier.weight(1f)) {
            when (page.tab) {
                0 -> Load(Triple(page.ref, page.dir, treeStamp), { host.tree(repo, page.ref, page.dir) }) { entries ->
                    val sorted = entries.sortedWith(compareByDescending<HostEntry> { it.dir }.thenBy { it.name.lowercase() })
                    val readme = entries.firstOrNull { !it.dir && it.name.equals("README.md", true) }
                    if (entries.isEmpty()) Empty(Ic.Folder, "Empty folder", "There are no files here.")
                    else LazyColumn {
                        items(sorted) { e -> FileRow(e.name, e.dir) { if (e.dir) page.dir = e.path else open(FilePage(repo, page.ref, e.path)) } }
                        if (readme != null) item {
                            Row(
                                Modifier.fillMaxWidth().clickable { open(FilePage(repo, page.ref, readme.path)) }.padding(horizontal = ScreenPadding, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(painterResource(Ic.Book), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Read ${readme.name}", style = MaterialTheme.typography.titleSmall)
                                    Text("Open the formatted README", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                1 -> Load(page.ref, { host.commits(repo, page.ref) }) { list ->
                    if (list.isEmpty()) Empty(Ic.Commit, "No commits", "There are no commits on this branch.")
                    else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) { items(list) { c -> CommitRow(c, if ((gl != null || bb != null || az != null) && c.id.isNotBlank()) ({ open(CommitPage(repo, c)) }) else null) } }
                }
                4 -> {
                    var version by remember { mutableIntStateOf(0) }
                    Column(Modifier.fillMaxSize()) {
                        if (az != null) RunBuild(az, repo, page.ref, run) { version++ }
                        if (bb != null) FilledTonalButton(
                            onClick = { run { bb.runPipeline(repo, page.ref); version++; "Pipeline started" } },
                            modifier = Modifier.padding(horizontal = ScreenPadding),
                        ) {
                            Icon(painterResource(Ic.Play), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Run pipeline on ${page.ref}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Load(page.ref to version, { tools!!.pipelines(repo, page.ref) }, Modifier.weight(1f)) { list ->
                            if (list.isEmpty()) Empty(Ic.Play, "No pipelines", "There are no pipelines on this branch.")
                            else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) {
                                items(list) { p ->
                                    val s = runStatus(p)
                                    Row(Modifier.fillMaxWidth().rowRule().then(if (gl != null || bb != null || az != null) Modifier.clickable { open(JobsPage(repo, p)) } else Modifier).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StatusPill(s.label, s.color, s.icon)
                                                Mono("#${p.label}")
                                            }
                                            Text("${p.ref} · ${p.date}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (p.running) TextButton(onClick = { run { if (gl != null) gl.pipelineAction(repo, p.id, false) else if (bb != null) bb.stopPipeline(repo, p.id) else az!!.stopBuild(repo, p.id); version++; "Stopping" } }) { Text("Stop") }
                                        if (gl != null) TextButton(onClick = { run { gl.pipelineAction(repo, p.id, true); version++; "Retrying" } }) { Text("Retry") }
                                        if (az != null && !p.running) TextButton(onClick = { run { az.rerunBuild(repo, p.id); version++; "Pipeline queued" } }) { Text("Retry") }
                                    }
                                }
                            }
                        }
                    }
                }
                5 -> ReleasesTab(tools!!, page, run)
                else -> {
                    val changes = page.tab == 3
                    Load(page.tab, { host.threads(repo, changes) }) { list ->
                        if (list.isEmpty()) Empty(if (changes) Ic.Pull else Ic.Issue, "Nothing here yet", if (changes) "There are no ${host.changeName.lowercase()} yet." else "There are no issues yet.")
                        else LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 88.dp)) {
                            items(list) { t -> if (changes) PullRow(host, t, repo, false, run) { open(ThreadPage(repo, true, t)) } else ThreadRow(t, false, false, { open(ThreadPage(repo, false, t)) }) }
                        }
                    }
                    // New issue / new pull request: the same floating button GitHub uses for "New repository".
                    if (gl != null || (bb != null && changes) || az != null) FloatingActionButton(
                        onClick = { open(if (changes) NewPullPage(repo) else NewIssuePage(repo)) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(ScreenPadding),
                        containerColor = MaterialTheme.colorScheme.primary,
                    ) { Icon(Icons.Default.Add, if (changes) "New pull request" else if (az != null) "New work item" else "New issue") }
                }
            }
        }
    }
    if (picking) BranchSheet(host, repo, page.ref, { picking = false }) { page.ref = it; page.dir = "" }
}

/** Pick labels (or tags) and people for one issue, work item, merge request or pull request. */
@Composable
private fun MetaSheet(meta: MetaHost, repo: HostRepo, changes: Boolean, number: String, current: HostMeta, run: Run, dismiss: () -> Unit, saved: () -> Unit) {
    val labelsTitle = meta.labelsName(changes)
    val peopleTitle = meta.peopleName(changes)
    val single = meta.singlePerson(changes)
    var labelOptions by remember { mutableStateOf<Result<List<HostLabel>>?>(null) }
    var peopleOptions by remember { mutableStateOf<Result<List<HostPerson>>?>(null) }
    var picked by remember { mutableStateOf(current.labels.map { it.name }) }
    var people by remember { mutableStateOf(current.people) }
    var typed by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (labelsTitle != null) labelOptions = try { Result.success(meta.labelOptions(repo, changes)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    LaunchedEffect(Unit) {
        if (peopleTitle != null) peopleOptions = try { Result.success(meta.peopleOptions(repo, changes)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val bad = MaterialTheme.colorScheme.error
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(listOfNotNull(labelsTitle, peopleTitle).joinToString(" and "), style = MaterialTheme.typography.titleLarge)
            if (labelsTitle != null) {
                Text(labelsTitle, style = MaterialTheme.typography.titleSmall)
                val loaded = labelOptions
                if (loaded == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else {
                    loaded.exceptionOrNull()?.let { Text(it.hostMessage("Couldn't load the ${labelsTitle.lowercase()}."), color = bad, style = MaterialTheme.typography.bodySmall) }
                    val names = (loaded.getOrNull().orEmpty().map { it.name } + picked).distinct()
                    if (names.isEmpty() && !meta.canAddLabels(changes)) Text("There are no ${labelsTitle.lowercase()} here yet.", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        names.forEach { name ->
                            FilterChip(
                                selected = name in picked,
                                onClick = { picked = if (name in picked) picked - name else picked + name },
                                label = { Text(name) },
                            )
                        }
                    }
                }
                if (meta.canAddLabels(changes)) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(typed, { typed = it }, Modifier.weight(1f), label = { Text("New ${labelsTitle.lowercase().removeSuffix("s")}") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    TextButton(enabled = typed.isNotBlank(), onClick = { picked = (picked + typed.trim()).distinct(); typed = "" }) { Text("Add") }
                }
            }
            if (peopleTitle != null) {
                Text(peopleTitle, style = MaterialTheme.typography.titleSmall)
                val loaded = peopleOptions
                if (loaded == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else {
                    loaded.exceptionOrNull()?.let { Text(it.hostMessage("Couldn't load the people."), color = bad, style = MaterialTheme.typography.bodySmall) }
                    val everyone = (loaded.getOrNull().orEmpty() + people).distinctBy { it.id }
                    if (everyone.size > 12) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Find a person") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    val shown = everyone.filter { p -> query.isBlank() || p.name.contains(query, true) || p.handle.contains(query, true) || people.any { it.id == p.id } }
                    if (everyone.isEmpty()) Text("There is nobody to choose from.", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shown.forEach { p ->
                            val on = people.any { it.id == p.id }
                            FilterChip(
                                selected = on,
                                onClick = { people = if (on) people.filter { it.id != p.id } else if (single) listOf(p) else people + p },
                                label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val wantLabels = picked
                    val wantPeople = people
                    dismiss()
                    run {
                        val labelsChanged = labelsTitle != null && wantLabels.toSet() != current.labels.map { it.name }.toSet()
                        val peopleChanged = peopleTitle != null && wantPeople.map { it.id }.toSet() != current.people.map { it.id }.toSet()
                        try {
                            if (labelsChanged) meta.setLabels(repo, changes, number, wantLabels)
                            if (peopleChanged) meta.setPeople(repo, changes, number, wantPeople)
                        } finally { saved() }
                        if (labelsChanged || peopleChanged) "Saved" else "Nothing changed"
                    }
                },
            ) { Text("Save") }
        }
    }
}

/** Labels as the same chips GitHub uses, and the people beneath them. Tap to edit. */
@Composable
private fun MetaChips(meta: MetaHost, changes: Boolean, value: HostMeta, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (value.labels.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            value.labels.forEach { LabelChip(GhLabel(it.name, it.color.ifBlank { "8B8B9A" })) }
        }
        if (value.people.isNotEmpty()) Text(
            "${meta.peopleName(changes) ?: "People"}: " + value.people.joinToString(", ") { it.name },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThreadView(host: CodeHost, page: ThreadPage, run: Run, open: (Page) -> Unit) {
    val gl = host as? GitLabHost
    val bb = host as? BitbucketHost
    val az = host as? AzureHost
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val t = page.thread
    var state by remember { mutableStateOf(t.state) }
    var approval by remember { mutableStateOf<HostApproval?>(null) }
    val meta = host as? MetaHost
    var tags by remember(t.number) { mutableStateOf<HostMeta?>(null) }
    var tagsVersion by remember { mutableIntStateOf(0) }
    var editingTags by remember { mutableStateOf(false) }
    if (meta != null) LaunchedEffect(t.number, tagsVersion) { tags = runCatching { meta.meta(page.repo, page.changes, t.number) }.getOrNull() }
    val shownTags = tags
    var openThreads by remember(t.number) { mutableIntStateOf(0) }
    if (host is ReviewHost && page.changes) LaunchedEffect(t.number, version) {
        openThreads = runCatching { host.reviews(page.repo, t.number) }.getOrNull()?.count { it.resolvable && !it.resolved } ?: 0
    }
    val status = threadStatus(state, page.changes)
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f)) {
            Load(version, { host.notes(page.repo, page.changes, t.number) }) { notes ->
                LazyColumn(contentPadding = PaddingValues(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(t.title, style = MaterialTheme.typography.titleLarge) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(status.label, status.color, status.icon)
                            if (t.author.isNotBlank()) Text(t.author, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            approval?.takeIf { it.count > 0 }?.let { Mono("${it.count} approved") }
                        }
                    }
                    if (meta != null && shownTags != null && (shownTags.labels.isNotEmpty() || shownTags.people.isNotEmpty())) item {
                        MetaChips(meta, page.changes, shownTags) { editingTags = true }
                    }
                    item { MarkdownText(t.body.ifBlank { "No description." }) }
                    if (notes.isNotEmpty()) item { Text("Comments", style = MaterialTheme.typography.titleMedium) }
                    items(notes) { n ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(n.author, style = MaterialTheme.typography.titleSmall)
                                MarkdownText(n.body)
                            }
                        }
                    }
                }
            }
        }
        var asking by remember { mutableStateOf("") }
        var review by remember { mutableStateOf("") }
        if (bb != null) LaunchedEffect(t.number) { review = runCatching { bb.myReview(page.repo, t.number) }.getOrDefault("") }
        if (gl != null && page.changes) LaunchedEffect(t.number) { approval = runCatching { gl.approvals(page.repo, t.number) }.getOrNull() }
        if (bb != null && page.changes) LaunchedEffect(t.number, review) { approval = runCatching { HostApproval(bb.approvedCount(page.repo, t.number), false, true) }.getOrNull() }
        var vote by remember { mutableIntStateOf(0) }
        if (az != null && page.changes) LaunchedEffect(t.number) { vote = runCatching { az.myVote(page.repo, t.number) }.getOrDefault(0) }
        if (az != null && page.changes) LaunchedEffect(t.number, vote) { approval = runCatching { HostApproval(az.approvedCount(page.repo, t.number), vote >= 10, true) }.getOrNull() }
        val canAct = gl != null || bb != null || az != null
        if (canAct) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bb != null || (az != null && page.changes)) FilledTonalButton(onClick = { open(DiffPage(page.repo, t.number)) }) { Text(if (openThreads > 0) "View changes · $openThreads open" else "View changes") }
            if (meta != null && (meta.labelsName(page.changes) != null || meta.peopleName(page.changes) != null)) {
                OutlinedButton(enabled = tags != null, onClick = { editingTags = true }) {
                    Text(listOfNotNull(meta.labelsName(page.changes), meta.peopleName(page.changes)).joinToString(" & "))
                }
            }
            if (az != null && page.changes && state == "active") {
                val approved = vote >= 10
                val waiting = vote == -5
                FilledTonalButton(onClick = { run { val v = if (approved) 0 else 10; az.vote(page.repo, t.number, v); vote = v; if (approved) "Approval removed" else "Approved" } }) { Text(if (approved) "Unapprove" else "Approve") }
                OutlinedButton(onClick = { run { val v = if (waiting) 0 else -5; az.vote(page.repo, t.number, v); vote = v; if (waiting) "Request withdrawn" else "Waiting for the author" } }) { Text(if (waiting) "Withdraw request" else "Request changes") }
            }
            if (az != null && !page.changes) {
                var menu by remember { mutableStateOf(false) }
                var states by remember { mutableStateOf<List<String>>(emptyList()) }
                Box {
                    FilledTonalButton(onClick = { scope.launch { states = runCatching { az.itemStates(page.repo, t.todo) }.getOrDefault(emptyList()); menu = states.isNotEmpty() } }) { Text("State: $state") }
                    DropdownMenu(menu, { menu = false }) {
                        states.forEach { s -> DropdownMenuItem({ Text(s) }, { menu = false; run { az.setItemState(page.repo, t.number, s); state = s; "Moved to $s" } }) }
                    }
                }
            }
            if (az != null && !page.changes) OutlinedButton(onClick = { run { az.assignToMe(page.repo, t.number); "Assigned to you" } }) { Text("Assign to me") }
            if (az != null && page.changes && state == "abandoned") FilledTonalButton(onClick = { run { az.reactivate(page.repo, t.number); state = "active"; "Reopened" } }) { Text("Reopen") }
            if (bb != null && state == "open") {
                val approved = review == "approved"
                val requested = review == "changes_requested"
                FilledTonalButton(onClick = { run { bb.review(page.repo, t.number, "approve", !approved); review = if (approved) "" else "approved"; if (approved) "Approval removed" else "Approved" } }) { Text(if (approved) "Unapprove" else "Approve") }
                OutlinedButton(onClick = { run { bb.review(page.repo, t.number, "request-changes", !requested); review = if (requested) "" else "changes_requested"; if (requested) "Request withdrawn" else "Changes requested" } }) { Text(if (requested) "Withdraw request" else "Request changes") }
            }
            if (gl != null && page.changes) FilledTonalButton(onClick = { open(DiffPage(page.repo, t.number)) }) { Text(if (openThreads > 0) "View changes · $openThreads open" else "View changes") }
            if (page.changes && host is ReviewHost) OutlinedButton(onClick = { open(ChecksPage(page.repo, t.number)) }) { Text("Checks") }
            if (gl != null && page.changes && state == "opened") {
                val a = approval
                if (a != null && (a.canApprove || a.mine)) FilledTonalButton(onClick = { run { gl.approve(page.repo, t.number, !a.mine); approval = gl.approvals(page.repo, t.number); if (a.mine) "Approval removed" else "Approved" } }) {
                    Text(if (a.mine) "Unapprove" else "Approve")
                }
            }
            if (gl != null && state == "opened") OutlinedButton(onClick = { run { gl.assignToMe(page.repo, page.changes, t.number); "Assigned to you" } }) { Text("Assign to me") }
            if (gl != null) OutlinedButton(onClick = { run { gl.addTodo(page.repo, page.changes, t.number); "Added to your to-do list" } }) { Text("Add to-do") }
            if (gl != null && state == "opened") OutlinedButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, false); state = "closed"; "Closed" } }) { Text("Close") }
            if (gl != null && state == "closed") FilledTonalButton(onClick = { run { gl.setOpen(page.repo, page.changes, t.number, true); state = "opened"; "Reopened" } }) { Text("Reopen") }
            if (host is WriteHost && page.changes && (state == "opened" || state == "open" || state == "active")) Button(onClick = { asking = if (az != null) "Complete" else "Merge" }) { Text(if (az != null) "Complete" else "Merge") }
            if (bb != null && state == "open") OutlinedButton(onClick = { asking = "Decline" }) { Text("Decline", color = MaterialTheme.colorScheme.error) }
            if (az != null && page.changes && state == "active") OutlinedButton(onClick = { asking = "Abandon" }) { Text("Abandon", color = MaterialTheme.colorScheme.error) }
        }
        if ((asking == "Merge" || asking == "Complete") && page.changes && (gl != null || bb != null || az != null)) {
            var squash by remember { mutableStateOf(false) }
            var remove by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { asking = "" },
                title = { Text("$asking ${if (gl != null) "!" else "#"}${t.number}?") },
                text = {
                    Column {
                        Text(t.title, Modifier.padding(bottom = 8.dp))
                        Row(Modifier.fillMaxWidth().clickable { squash = !squash }, verticalAlignment = Alignment.CenterVertically) { Checkbox(squash, { squash = it }); Text("Squash commits") }
                        Row(Modifier.fillMaxWidth().clickable { remove = !remove }, verticalAlignment = Alignment.CenterVertically) { Checkbox(remove, { remove = it }); Text("Delete source branch") }
                    }
                },
                confirmButton = { TextButton(onClick = { asking = ""; run { if (gl != null) gl.mergeWith(page.repo, t.number, squash, remove) else if (bb != null) bb.mergeWith(page.repo, t.number, squash, remove) else az!!.mergeWith(page.repo, t.number, squash, remove); state = if (az != null) "completed" else "merged"; if (az != null) "Completed" else "Merged" } }) { Text(asking) } },
                dismissButton = { TextButton(onClick = { asking = "" }) { Text("Cancel") } },
            )
        } else if (asking.isNotEmpty()) {
            val merging = asking == "Merge" || asking == "Complete"
            Confirm("$asking #${t.number}?", t.title, asking, { asking = "" }) {
                run {
                    if (merging) (host as WriteHost).merge(page.repo, t.number) else if (az != null) az.abandon(page.repo, t.number) else bb!!.decline(page.repo, t.number)
                    state = if (az != null) (if (merging) "completed" else "abandoned") else if (merging) "merged" else "declined"
                    if (az != null) (if (merging) "Completed" else "Abandoned") else if (merging) "Merged" else "Declined"
                }
            }
        }
        if (editingTags && meta != null && shownTags != null) MetaSheet(meta, page.repo, page.changes, t.number, shownTags, run, { editingTags = false }) { tagsVersion++ }
        error?.let { Text(it, Modifier.padding(horizontal = ScreenPadding), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Composer(draft, { draft = it }, sending, formatting = az == null || page.changes) {
            sending = true
            error = null
            scope.launch {
                try {
                    host.comment(page.repo, page.changes, t.number, draft.trim())
                    draft = ""
                    version++
                } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.hostMessage("Couldn't send.") }
                sending = false
            }
        }
    }
}


// ---------- Releases and tags ----------

/**
 * GitLab shows releases with a Tags switch; Bitbucket and Azure DevOps show tags. The button makes a tag from the latest
 * commit of the branch in the pill above.
 */
@Composable
private fun ReleasesTab(tools: WriteHost, page: RepoPage, run: Run) {
    val repo = page.repo
    var version by remember { mutableIntStateOf(0) }
    var showTags by remember { mutableStateOf(!tools.hasReleases) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<HostTag?>(null) }
    var releasing by remember { mutableStateOf<HostTag?>(null) }
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (tools.hasReleases) Row(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!showTags, { showTags = false }, { Text("Releases") })
                FilterChip(showTags, { showTags = true }, { Text("Tags") })
            }
            if (!showTags) Load(version, { tools.releases(repo) }, Modifier.weight(1f)) { list ->
                if (list.isEmpty()) Empty(Ic.Tag, "No releases yet", "Make a tag, then create a release from it.")
                else LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 88.dp)) {
                    itemsIndexed(list) { i, r -> HostReleaseCard(r, latest = i == 0 && !r.upcoming) }
                }
            } else Load(version, { tools.tags(repo) }, Modifier.weight(1f)) { list ->
                if (list.isEmpty()) Empty(Ic.Tag, "No tags yet", "Tap + to tag the latest commit of ${page.ref}.")
                else LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 88.dp)) {
                    items(list) { t ->
                        var menu by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().rowRule().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(Ic.Tag), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(t.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (t.released) Tag("RELEASE", accent = StatusColors.Open)
                                }
                                if (t.message.isNotBlank()) Text(t.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val line = listOfNotNull(t.sha.take(8).ifBlank { null }, relativeTime(t.date).ifBlank { null }, t.author.ifBlank { null }).joinToString(" · ")
                                if (line.isNotEmpty()) Mono(line)
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(painterResource(Ic.MoreHoriz), "Tag options") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text("Copy tag name") }, { menu = false; copyText(context, "Tag", t.name) })
                                    if (tools.hasReleases && !t.released) DropdownMenuItem({ Text("Create release") }, { menu = false; releasing = t })
                                    DropdownMenuItem({ Text("Delete tag", color = MaterialTheme.colorScheme.error) }, { menu = false; deleting = t })
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { naming = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(ScreenPadding),
            containerColor = MaterialTheme.colorScheme.primary,
        ) { Icon(Icons.Default.Add, "New tag") }
    }
    deleting?.let { t ->
        Confirm("Delete tag?", "${t.name} will be deleted from ${repo.name}. Commits stay; only the tag goes.", "Delete", { deleting = null }) {
            run { tools.deleteTag(repo, t.name); version++; "Tag ${t.name} deleted" }
        }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("On the latest commit of ${page.ref}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(name, { name = it.trim() }, singleLine = true, shape = RoundedCornerShape(16.dp), label = { Text("Tag name") }, placeholder = { Text("v1.0.0") })
                    OutlinedTextField(message, { message = it }, shape = RoundedCornerShape(16.dp), label = { Text("Message (optional)") }, supportingText = { Text("A message makes an annotated tag") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotEmpty(), onClick = {
                    naming = false
                    run { tools.createTag(repo, name, page.ref, message.trim()); version++; showTags = true; "Tag $name created" }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
    releasing?.let { t ->
        var title by remember(t) { mutableStateOf(t.name) }
        var notes by remember(t) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { releasing = null },
            title = { Text("Release ${t.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(title, { title = it }, singleLine = true, shape = RoundedCornerShape(16.dp), label = { Text("Title") })
                    OutlinedTextField(notes, { notes = it }, shape = RoundedCornerShape(16.dp), label = { Text("Release notes") }, minLines = 4)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    releasing = null
                    run { tools.createRelease(repo, t.name, title.trim(), notes); version++; showTags = false; "Released ${t.name}" }
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { releasing = null }) { Text("Cancel") } },
        )
    }
}

/** A release in the same card the GitHub Releases tab uses: title, badges, tag and time, notes and downloads. */
@Composable
private fun HostReleaseCard(release: HostRelease, latest: Boolean) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by remember { mutableStateOf(false) }
    val body = release.body.trim()
    val long = body.length > 500
    val title = release.title.ifBlank { release.tag }
    Column(Modifier.fillMaxWidth().rowRule().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(Ic.Tag), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        ReleaseTags(release.tag, release.title, draft = false, prerelease = release.upcoming, latest = latest)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Mono(release.tag)
            Text(listOfNotNull(relativeTime(release.date).ifBlank { null }, release.author.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = muted)
        }
        if (body.isNotEmpty()) {
            MarkdownText(if (long && !expanded) body.take(500).trimEnd() + "…" else body)
            if (long) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show more") }
        }
        if (release.assets.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            release.assets.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { uri.openUri(a.url) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painterResource(Ic.Download), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(a.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- Compare ----------

/** Two branches, what the second has that the first lacks, and a one-tap way to open a merge or pull request for it. */
@Composable
private fun CompareScreen(tools: WriteHost, page: ComparePage, open: (Page) -> Unit) {
    val repo = page.repo
    var picking by remember { mutableIntStateOf(0) }
    var showDiff by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(false, { picking = 1 }, { Text("Base: ${page.from}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f, fill = false), leadingIcon = { Icon(painterResource(Ic.Branch), null, Modifier.size(16.dp)) })
            FilterChip(false, { picking = 2 }, { Text("Compare: ${page.to}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f, fill = false), leadingIcon = { Icon(painterResource(Ic.Branch), null, Modifier.size(16.dp)) })
            TextButton(onClick = { val t = page.from; page.from = page.to; page.to = t }) { Text("Swap") }
        }
        if (page.from == page.to) Empty(Ic.Branch, "Pick two branches", "Choose a different branch to compare with ${page.from}.")
        else Load(page.from to page.to, { tools.compare(repo, page.from, page.to) }, Modifier.weight(1f)) { c ->
            Column(Modifier.fillMaxSize()) {
                if (c.commits.isEmpty() && c.diff.isBlank()) Empty(Ic.Commit, "Nothing to compare", "${page.to} has nothing that ${page.from} lacks.")
                else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${c.commits.size} commit${if (c.commits.size == 1) "" else "s"} ahead of ${page.from}", Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Button(onClick = { open(NewPullPage(repo, page.to, page.from)) }) { Text("Open ${tools.changeName.removeSuffix("s").lowercase()}") }
                    }
                    PillTabs(listOf("Commits", "Changes"), if (showDiff) 1 else 0) { showDiff = it == 1 }
                    Box(Modifier.weight(1f)) {
                        if (showDiff) DiffText(c.diff)
                        else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) {
                            items(c.commits) { x -> CommitRow(x, if (x.id.isNotBlank()) ({ open(CommitPage(repo, x)) }) else null) }
                        }
                    }
                }
            }
        }
    }
    if (picking != 0) BranchSheet(tools, repo, if (picking == 1) page.from else page.to, { picking = 0 }) { if (picking == 1) page.from = it else page.to = it }
}

// ---------- Search ----------

/** One search pill for the repository: code, issues (or work items) and merge or pull requests, on every platform. */
@Composable
private fun SearchScreen(tools: WriteHost, page: SearchPage, open: (Page) -> Unit) {
    val repo = page.repo
    val scopes = listOfNotNull(0 to "Code", tools.issuesName?.let { 1 to it }, 2 to tools.changeName)
    var picked by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val kind = scopes[picked].first
    // Bitbucket indexes the main branch only, so its files are opened there.
    val fileRef = if (tools is BitbucketHost) repo.branch else page.ref
    Column(Modifier.fillMaxSize()) {
        SearchField(query, { query = it }, "Search ${scopes[picked].second.lowercase()} in ${repo.name}")
        if (scopes.size > 1) PillTabs(scopes.map { it.second }, picked) { picked = it }
        when {
            kind == 0 && q.length < 3 -> Empty(Ic.Code, "Search the code", "Type at least 3 characters to search ${fileRef}.")
            kind == 0 -> Load(q to fileRef, { delay(400); tools.searchCode(repo, q, page.ref) }, Modifier.weight(1f)) { hits ->
                if (hits.isEmpty()) Empty(Ic.Code, "No matches", "Nothing in $fileRef matches that.")
                else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) {
                    items(hits) { h ->
                        Column(Modifier.fillMaxWidth().rowRule().clickable { open(FilePage(repo, fileRef, h.path)) }.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FileTypeIcon(h.path.substringAfterLast('/'), false)
                                Text(h.path, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (h.line > 0) Mono("line ${h.line}")
                            if (h.snippet.isNotBlank()) Text(h.snippet, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            q.isEmpty() -> Empty(if (kind == 2) Ic.Pull else Ic.Issue, "Search ${scopes[picked].second.lowercase()}", "Type a word from the title.")
            else -> {
                val changes = kind == 2
                Load(Triple(q, changes, repo.id), { delay(400); tools.searchThreads(repo, changes, q) }, Modifier.weight(1f)) { list ->
                    if (list.isEmpty()) Empty(if (changes) Ic.Pull else Ic.Issue, "No matches", "Nothing here has that in its title.")
                    else LazyColumn(contentPadding = PaddingValues(horizontal = ScreenPadding)) {
                        items(list) { t -> ThreadRow(t, changes, false, { open(ThreadPage(repo, changes, t)) }) }
                    }
                }
            }
        }
    }
}
