@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import com.gitplay.app.ui.report.BlockList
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import com.gitplay.app.data.model.GhReview

/** An issue or pull request: description, conversation, and (for pull requests) the changed files. */
@Composable
fun ThreadScreen(vm: ThreadViewModel, owner: String, name: String, me: String?, actions: Actions, autoRefreshSeconds: Int = 0) {
    val issueState by vm.issue.collectAsStateWithLifecycle()
    val pull by vm.pull.collectAsStateWithLifecycle()
    val comments by vm.comments.state.collectAsStateWithLifecycle()
    val files by vm.files.state.collectAsStateWithLifecycle()
    val sending by vm.sending.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    val repo by vm.repo.collectAsStateWithLifecycle()
    val reviews by vm.reviews.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<ThreadSheet?>(null) }
    var editingComment by remember { mutableStateOf<GhComment?>(null) }
    var deletingComment by remember { mutableStateOf<GhComment?>(null) }
    var reportTarget by remember { mutableStateOf<com.gitplay.app.ui.report.ReportTarget?>(null) }
    var confirmDraft by remember { mutableStateOf(false) }
    val rawBase = "https://raw.githubusercontent.com/$owner/$name/HEAD/"

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(tab) { if (tab == 1) vm.files.ensureLoaded() }
    // New comments, reviews and status changes appear on their own while this screen is open. A draft is never touched.
    AutoRefresh(autoRefreshSeconds) { vm.refreshQuietly() }

    val issue = (issueState as? UiState.Success)?.data
    val isPull = issue?.isPull == true
    val canWrite = repo?.canWrite == true
    val isAuthor = me != null && issue?.user?.login.equals(me, ignoreCase = true)
    val canManage = canWrite || isAuthor
    BlockList.load(androidx.compose.ui.platform.LocalContext.current)
    reportTarget?.let { com.gitplay.app.ui.report.ReportSheet(it) { reportTarget = null } }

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
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening…")
            is UiState.Error -> ErrorState(s.message, vm::reloadAll, Modifier.padding(padding))
            is UiState.Success -> {
                val i = s.data
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        ThreadHeader(
                            issue = i, pull = pull, reviews = reviews, busy = busy,
                            canManage = canManage, canWrite = canWrite, isAuthor = isAuthor,
                            onEdit = { sheet = ThreadSheet.EDIT }, onToggle = vm::toggleOpen,
                            onNotPlanned = vm::closeAsNotPlanned,
                            onMerge = { sheet = ThreadSheet.MERGE }, onReview = { sheet = ThreadSheet.REVIEW },
                            onUpdate = vm::updateBranch, onUser = actions.user,
                            onReady = { vm.setDraft(false) }, onConvertToDraft = { confirmDraft = true },
                        )
                    }
                    if (i.isPull) {
                        if (canWrite && pull?.state == "closed") {
                            item { PullUndo(vm, pull, canWrite, busy, onReverted = { actions.thread(owner, name, it) }) }
                        }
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
                            Bubble(
                                i.user?.login, i.user?.avatarUrl.orEmpty(), i.createdAt, "Author", onUser = actions.user,
                                menu = if (canManage || !isAuthor) ({
                                    BubbleMenu(
                                        onEdit = if (canManage) ({ sheet = ThreadSheet.EDIT }) else null,
                                        onDelete = null,
                                        onReport = if (!isAuthor) ({ reportTarget = com.gitplay.app.ui.report.ReportTarget(if (isPull) "pull request" else "issue", i.htmlUrl.ifBlank { null }, i.user?.login) }) else null,
                                    )
                                }) else null,
                            ) {
                                if (i.body.isNullOrBlank()) {
                                    Text("No description provided.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else MarkdownText(i.body, rawBase = rawBase)
                                if (me != null) ReactionBar(i.reactions, onReact = { vm.react(null, it, me) })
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
                        items(comments.items.filterNot { BlockList.isBlocked(it.user?.login) }, key = { it.id }) { c ->
                            val mine = me != null && c.user?.login.equals(me, ignoreCase = true)
                            CommentBubble(
                                c, rawBase, actions.user,
                                menu = {
                                    BubbleMenu(
                                        onEdit = if (mine) ({ editingComment = c }) else null,
                                        onDelete = if (mine || canWrite) ({ deletingComment = c }) else null,
                                        onReport = if (!mine) ({ reportTarget = com.gitplay.app.ui.report.ReportTarget("comment", c.htmlUrl.ifBlank { null }, c.user?.login) }) else null,
                                    )
                                },
                                reactions = if (me != null) ({ ReactionBar(c.reactions, onReact = { vm.react(c.id, it, me) }) }) else null,
                            )
                        }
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
                        items(files.items, key = { "f${it.filename}" }) { f ->
                            FileChangeCard(
                                f,
                                initiallyExpanded = files.items.size == 1,
                                onOpenFull = { actions.diff("Pull request #${vm.number}", "$owner/$name", files.items, files.items.indexOf(f)) },
                            )
                        }
                        pagerFooter(files, vm.files::loadMore, vm.files::loadMore)
                    }
                }
            }
        }
    }

    when (sheet) {
        ThreadSheet.EDIT -> issue?.let { EditThreadSheet(vm, it, canTriage = canWrite, onDismiss = { sheet = null }) }
        ThreadSheet.MERGE -> MergeSheet(vm, repo, pull, onDismiss = { sheet = null })
        ThreadSheet.REVIEW -> ReviewSheet(vm, onDismiss = { sheet = null })
        null -> Unit
    }
    if (confirmDraft) {
        AlertDialog(
            onDismissRequest = { confirmDraft = false },
            title = { Text("Convert to draft?") },
            text = { Text("It can’t be merged while it is a draft. You can mark it ready for review again at any time.") },
            confirmButton = { TextButton(onClick = { confirmDraft = false; vm.setDraft(true) }) { Text("Convert") } },
            dismissButton = { TextButton(onClick = { confirmDraft = false }) { Text("Cancel") } },
        )
    }
    editingComment?.let { c ->
        var text by remember(c.id) { mutableStateOf(c.body) }
        AlertDialog(
            onDismissRequest = { editingComment = null },
            title = { Text("Edit comment") },
            text = { OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)) },
            confirmButton = { TextButton(onClick = { vm.editComment(c.id, text) { editingComment = null } }, enabled = text.isNotBlank() && !busy) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editingComment = null }) { Text("Cancel") } },
        )
    }
    deletingComment?.let { c ->
        AlertDialog(
            onDismissRequest = { deletingComment = null },
            title = { Text("Delete this comment?") },
            text = { Text("This can’t be undone.") },
            confirmButton = { TextButton(onClick = { vm.deleteComment(c.id); deletingComment = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingComment = null }) { Text("Cancel") } },
        )
    }
}

private enum class ThreadSheet { EDIT, MERGE, REVIEW }

@Composable
private fun BubbleMenu(onEdit: (() -> Unit)?, onDelete: (() -> Unit)?, onReport: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onEdit != null) DropdownMenuItem(text = { Text("Edit") }, onClick = { open = false; onEdit() })
            if (onDelete != null) DropdownMenuItem(text = { Text("Delete") }, onClick = { open = false; onDelete() })
            if (onReport != null) DropdownMenuItem(text = { Text("Report") }, onClick = { open = false; onReport() })
        }
    }
}

@Composable
private fun ThreadHeader(
    issue: GhIssue, pull: GhPull?, reviews: List<GhReview>, busy: Boolean,
    canManage: Boolean, canWrite: Boolean, isAuthor: Boolean,
    onEdit: () -> Unit, onToggle: () -> Unit, onNotPlanned: () -> Unit,
    onMerge: () -> Unit, onReview: () -> Unit, onUpdate: () -> Unit, onUser: (String) -> Unit,
    onReady: () -> Unit, onConvertToDraft: () -> Unit,
) {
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
        if (issue.assignees.isNotEmpty()) {
            Text(
                "Assigned to " + issue.assignees.joinToString(", ") { "@${it.login}" },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pull != null && issue.isPull) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("${pull.commits} commits", style = MaterialTheme.typography.labelLarge)
                Text("+${pull.additions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                Text("−${pull.deletions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
            }
            val latest = reviews.filter { it.state == "APPROVED" || it.state == "CHANGES_REQUESTED" }
                .groupBy { it.user?.login.orEmpty() }.mapValues { it.value.last() }.values
            if (latest.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    latest.forEach { r ->
                        val ok = r.state == "APPROVED"
                        Text(
                            (if (ok) "✓ " else "✕ ") + "@${r.user?.login.orEmpty()} " + (if (ok) "approved" else "requested changes"),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ok) StatusColors.Open else StatusColors.Closed,
                        )
                    }
                }
            }
        }
        if (!issue.isMerged) {
            var closeMenu by remember { mutableStateOf(false) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (issue.isPull && issue.isOpen && canWrite && !issue.draft) {
                    Button(onClick = onMerge, enabled = !busy) { Text("Merge") }
                }
                if (canManage) {
                    OutlinedButton(onClick = onEdit, enabled = !busy) {
                        Icon(Icons.Default.Edit, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                }
                if (issue.isPull && issue.isOpen && !isAuthor) {
                    OutlinedButton(onClick = onReview, enabled = !busy) { Text("Review") }
                }
                if (issue.isPull && issue.isOpen && canWrite && pull?.mergeableState == "behind") {
                    OutlinedButton(onClick = onUpdate, enabled = !busy) { Text("Update branch") }
                }
                if (issue.isPull && issue.isOpen && !issue.draft && canManage) {
                    OutlinedButton(onClick = onConvertToDraft, enabled = !busy) {
                        Icon(painterResource(Ic.PullDraft), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Convert to draft")
                    }
                }
                if (canManage) {
                    if (issue.isOpen && !issue.isPull) {
                        Box {
                            OutlinedButton(onClick = { closeMenu = true }, enabled = !busy) { Text("Close issue") }
                            DropdownMenu(expanded = closeMenu, onDismissRequest = { closeMenu = false }) {
                                DropdownMenuItem(text = { Text("Close as completed") }, onClick = { closeMenu = false; onToggle() })
                                DropdownMenuItem(text = { Text("Close as not planned") }, onClick = { closeMenu = false; onNotPlanned() })
                            }
                        }
                    } else {
                        OutlinedButton(onClick = onToggle, enabled = !busy) {
                            Text(if (issue.isOpen) "Close pull request" else "Reopen")
                        }
                    }
                }
            }
            if (issue.isPull && issue.draft && issue.isOpen) {
                DraftCard(canMark = canManage, busy = busy, onReady = onReady)
            }
        }
    }
}

/** Shown on a draft pull request: says why Merge is missing and offers the one step that fixes it. */
@Composable
private fun DraftCard(canMark: Boolean, busy: Boolean, onReady: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(Ic.PullDraft), null, Modifier.size(22.dp), tint = StatusColors.Draft)
                Column(Modifier.weight(1f)) {
                    Text("Draft pull request", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (canMark) "It can’t be merged yet. Reviewers are notified when you mark it ready."
                        else "It can’t be merged until the author marks it ready for review.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canMark) {
                Button(onClick = onReady, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else {
                        Icon(painterResource(Ic.PullReady), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ready for review")
                    }
                }
            }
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
    menu: (@Composable () -> Unit)? = null,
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
                menu?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun CommentBubble(
    c: GhComment, rawBase: String, onUser: (String) -> Unit,
    menu: (@Composable () -> Unit)? = null,
    reactions: (@Composable () -> Unit)? = null,
) {
    val badge = when (c.authorAssociation) {
        "OWNER" -> "Owner"
        "MEMBER" -> "Member"
        "COLLABORATOR" -> "Collaborator"
        "CONTRIBUTOR" -> "Contributor"
        else -> null
    }
    Bubble(c.user?.login, c.user?.avatarUrl.orEmpty(), c.createdAt, badge, onUser, menu) {
        MarkdownText(c.body, rawBase = rawBase)
        reactions?.invoke()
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
