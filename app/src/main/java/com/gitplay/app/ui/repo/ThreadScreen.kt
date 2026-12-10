@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.ThreadViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.StatusColors

/** An issue or pull request: description, conversation, and (for pull requests) the changed files. */
@Composable
fun ThreadScreen(vm: ThreadViewModel, owner: String, name: String, actions: Actions) {
    val issueState by vm.issue.collectAsStateWithLifecycle()
    val pull by vm.pull.collectAsStateWithLifecycle()
    val comments by vm.comments.state.collectAsStateWithLifecycle()
    val files by vm.files.state.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    val rawBase = "https://raw.githubusercontent.com/$owner/$name/HEAD/"

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tab) { if (tab == 1) vm.files.ensureLoaded() }

    val issue = (issueState as? UiState.Success)?.data
    val isPull = issue?.isPull == true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                title = "${if (isPull) "Pull request" else "Issue"} #${vm.number}",
                subtitle = "$owner/$name",
                onBack = actions.back,
                actions = {
                    IconButton(onClick = { uriHandler.openUri(issue?.htmlUrl?.ifBlank { null } ?: "https://github.com/$owner/$name/issues/${vm.number}") }) {
                        Icon(painterResource(Ic.OpenNew), "Open on GitHub")
                    }
                },
            )
        },
        bottomBar = {
            if (issue != null && tab == 0) {
                CommentComposer(
                    draft = draft,
                    onDraft = { draft = it },
                    sending = sending,
                    onSend = { vm.comment(draft) { draft = "" } },
                )
            }
        },
    ) { padding ->
        when (val s = issueState) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(s.message, vm::reloadAll, Modifier.padding(padding))
            is UiState.Success -> {
                val i = s.data
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { ThreadHeader(i, pull, onToggle = vm::toggleOpen, onUser = actions.user) }
                    if (i.isPull) {
                        item {
                            PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Conversation") })
                                Tab(
                                    selected = tab == 1,
                                    onClick = { tab = 1 },
                                    text = { Text("Files${pull?.changedFiles?.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()}") },
                                )
                            }
                        }
                    }
                    if (tab == 0 || !i.isPull) {
                        item {
                            Bubble(i.user?.login, i.user?.avatarUrl.orEmpty(), i.createdAt, "Author", onUser = actions.user) {
                                if (i.body.isNullOrBlank()) {
                                    Text("No description provided.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else MarkdownText(i.body, rawBase = rawBase)
                            }
                        }
                        if (comments.items.isEmpty()) {
                            item {
                                when {
                                    comments.loading || !comments.loaded -> LinearProgressIndicator(Modifier.fillMaxWidth())
                                    comments.error != null -> Text(comments.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                                    else -> Text(
                                        "No comments yet. Start the conversation below.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        items(comments.items, key = { it.id }) { c -> CommentBubble(c, rawBase, actions.user) }
                        pagerFooter(comments, vm.comments::loadMore, vm.comments::loadMore)
                    } else {
                        if (files.items.isEmpty()) {
                            item {
                                when {
                                    files.loading || !files.loaded -> SkeletonList(rows = 3)
                                    files.error != null -> ErrorState(files.error.orEmpty(), vm.files::refresh)
                                    else -> Text("No changed files.", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        items(files.items, key = { "f${it.filename}" }) { f -> FileChangeCard(f, initiallyExpanded = files.items.size == 1) }
                        pagerFooter(files, vm.files::loadMore, vm.files::loadMore)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadHeader(issue: GhIssue, pull: GhPull?, onToggle: () -> Unit, onUser: (String) -> Unit) {
    val status = issue.status()
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(issue.title, style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill(status.label, status.color, status.icon)
            val head = pull?.head
            val base = pull?.base
            if (issue.isPull && head != null && base != null) {
                Mono("${head.ref} → ${base.ref}")
            }
            issue.user?.login?.let { login ->
                Text(
                    "@$login · ${relativeTime(issue.createdAt)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickableNoRipple { onUser(login) },
                )
            }
        }
        if (issue.labels.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                issue.labels.forEach { LabelChip(it) }
            }
        }
        if (pull != null && issue.isPull) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("${pull.commits} commits", style = MaterialTheme.typography.labelLarge)
                Text("+${pull.additions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                Text("−${pull.deletions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!issue.isMerged) {
            OutlinedButton(onClick = onToggle) { Text(if (issue.isOpen) "Close ${if (issue.isPull) "pull request" else "issue"}" else "Reopen") }
        }
    }
}

@Composable
private fun Bubble(
    login: String?,
    avatar: String,
    createdAt: String?,
    badge: String?,
    onUser: (String) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = androidx.compose.ui.graphics.RectangleShape, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth().rowRule()) {
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(avatar, 28.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        login ?: "ghost",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = if (login != null) Modifier.clickableNoRipple { onUser(login) } else Modifier,
                    )
                    Text(relativeTime(createdAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (badge != null) Tag(badge.uppercase())
            }
            content()
        }
    }
}

@Composable
private fun CommentBubble(c: GhComment, rawBase: String, onUser: (String) -> Unit) {
    val badge = when (c.authorAssociation) {
        "OWNER" -> "Owner"
        "MEMBER" -> "Member"
        "COLLABORATOR" -> "Collaborator"
        "CONTRIBUTOR" -> "Contributor"
        else -> null
    }
    Bubble(c.user?.login, c.user?.avatarUrl.orEmpty(), c.createdAt, badge, onUser) {
        MarkdownText(c.body, rawBase = rawBase)
    }
}

@Composable
private fun CommentComposer(draft: String, onDraft: (String) -> Unit, sending: Boolean, onSend: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraft,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Add a comment") },
                maxLines = 5,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            )
            FilledIconButton(onClick = onSend, enabled = draft.isNotBlank() && !sending) {
                if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(painterResource(Ic.Send), "Send comment")
            }
        }
    }
}
