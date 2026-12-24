@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.CommitViewModel
import com.gitplay.app.ui.PageState
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.StatusColors

/** One commit in a list: first line of the message, author and age. */
@Composable
fun CommitRow(commit: GhCommit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().rowRule(),
        shape = androidx.compose.ui.graphics.RectangleShape,
        color = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(commit.author?.avatarUrl.orEmpty(), 32.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    commit.commit.message.lineSequence().firstOrNull().orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${commit.author?.login ?: commit.commit.author?.name ?: "unknown"} · ${relativeTime(commit.commit.author?.date)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Mono(commit.sha.take(7))
        }
    }
}

/** A self-contained, scrollable, paged list of commits (used in sheets). */
@Composable
fun CommitList(
    state: PageState<GhCommit>,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** When given, every older commit offers to bring that version back. */
    onRestore: ((String) -> Unit)? = null,
) {
    when {
        state.loading || !state.loaded -> SkeletonList(rows = 4, modifier = modifier)
        state.error != null && state.items.isEmpty() -> ErrorState(state.error, onRetry, modifier)
        state.items.isEmpty() -> MessageState(painterResource(Ic.History), "No commits", "Nothing has touched this yet.", modifier)
        else -> LazyColumn(
            modifier,
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.items, key = { it.sha }) { c ->
                Column {
                    CommitRow(c, onClick = { onOpen(c.sha) })
                    // The newest one is what the file holds now.
                    if (onRestore != null && c.sha != state.items.first().sha) {
                        TextButton(onClick = { onRestore(c.sha) }) { Text("Restore this version") }
                    }
                }
            }
            pagerFooter(state, onMore, onRetry)
        }
    }
}

@Composable
fun CommitScreen(vm: CommitViewModel, owner: String, name: String, actions: Actions) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val webUrl = "https://github.com/$owner/$name/commit/${vm.sha}"
    val gitHub = (context.applicationContext as com.gitplay.app.GitPlayApp).container.gitHub
    var history by remember { mutableStateOf(false) }
    var canWrite by remember { mutableStateOf(false) }
    LaunchedEffect(owner, name) { canWrite = gitHub.canWrite(owner, name) }
    val loaded = (state as? UiState.Success)?.data
    if (history && loaded != null) {
        com.gitplay.app.ui.history.HistoryDialog(gitHub, owner, name, vm.sha, loaded.commit.message, onDismiss = { history = false }) { note ->
            history = false
            android.widget.Toast.makeText(context, note, android.widget.Toast.LENGTH_LONG).show()
            actions.back()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = "Commit ${vm.sha.take(7)}",
                subtitle = "$owner/$name",
                onBack = actions.back,
                actions = {
                    if (canWrite && loaded != null) TextButton(onClick = { history = true }) { Text("Edit") }
                    IconButton(onClick = { copyText(context, "Commit SHA", vm.sha) }) { Icon(painterResource(Ic.Copy), "Copy SHA") }
                    IconButton(onClick = { uriHandler.openUri(webUrl) }) { Icon(painterResource(Ic.OpenNew), "Open on GitHub") }
                },
            )
        },
    ) { padding ->
        when (val s = state) {
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening commit…")
            is UiState.Error -> ErrorState(s.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> {
                val c = s.data
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        val title = c.commit.message.lineSequence().firstOrNull().orEmpty()
                        val body = c.commit.message.substringAfter('\n', "").trim()
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(title, style = MaterialTheme.typography.titleLarge)
                            if (body.isNotEmpty()) Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Avatar(c.author?.avatarUrl.orEmpty(), 28.dp)
                                Text(
                                    "${c.author?.login ?: c.commit.author?.name ?: "unknown"} committed ${relativeTime(c.commit.author?.date)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            c.stats?.let { st ->
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text("${c.files.size} files", style = MaterialTheme.typography.labelLarge)
                                    Text("+${st.additions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                                    Text("−${st.deletions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    items(c.files, key = { it.filename }) { file ->
                        FileChangeCard(
                            file,
                            initiallyExpanded = c.files.size == 1,
                            onOpenFull = { actions.diff("Commit ${vm.sha.take(7)}", "$owner/$name", c.files, c.files.indexOf(file)) },
                        )
                    }
                }
            }
        }
    }
}
