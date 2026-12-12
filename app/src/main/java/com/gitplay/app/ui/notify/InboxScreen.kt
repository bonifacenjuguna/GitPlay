@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.gitplay.app.ui.notify

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.InboxMarks
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.InboxItem
import com.gitplay.app.ui.InboxKind
import com.gitplay.app.ui.InboxTarget
import com.gitplay.app.ui.InboxViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.components.status
import com.gitplay.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

@Composable
fun InboxScreen(vm: InboxViewModel, prefs: UserPrefs, actions: Actions) {
    val kind by vm.kind.collectAsStateWithLifecycle()
    val all by vm.all.collectAsStateWithLifecycle()
    val shown by vm.visible.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val unreadOnly by vm.unreadOnly.collectAsStateWithLifecycle()
    val clearedCount by vm.clearedCount.collectAsStateWithLifecycle()
    val marks by prefs.inboxMarks.collectAsStateWithLifecycle()
    val markOnLeave by prefs.inboxMarkOnLeave.collectAsStateWithLifecycle()
    val markOnOpen by prefs.inboxMarkOnOpen.collectAsStateWithLifecycle()
    val groupByDay by prefs.inboxGroupByDay.collectAsStateWithLifecycle()

    val selection = rememberSelection()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val unreadCount = remember(all, marks) { all.count { marks.isUnread(it.key, it.atMillis) } }
    LaunchedEffect(shown) { selection.retain(shown.map { it.key }) }

    // Leaving through back marks everything as read (unless turned off in settings); opening an item does not.
    val leave = { if (markOnLeave) prefs.markInboxSeen(); actions.back() }
    BackHandler { if (selection.active) selection.clear() else leave() }

    fun say(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = if (undo != null) "Undo" else null)
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    /** Runs [change] and offers to put every mark back as it was. */
    fun withUndo(message: String, change: () -> Unit) {
        val before: InboxMarks = marks
        change()
        say(message) { prefs.restoreInboxMarks(before) }
    }

    fun markAllRead() {
        if (unreadCount == 0) { say("Everything is already read"); return }
        withUndo("Marked ${plural(unreadCount, "notification")} as read") { prefs.markInboxSeen() }
    }

    fun clearRead() {
        val read = all.filter { !marks.isUnread(it.key, it.atMillis) }
        if (read.isEmpty()) { say("No read notifications to clear"); return }
        withUndo("Cleared ${plural(read.size, "read notification")}") { prefs.clearInboxItems(read.map { it.stamp }) }
    }

    val picked = shown.filter { selection.has(it.key) }
    val anyUnreadPicked = picked.any { marks.isUnread(it.key, it.atMillis) }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all notifications?") },
            text = { Text("They only leave this list. Nothing changes on GitHub, and anything that gets a new update shows up again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    withUndo("Cleared ${plural(all.size, "notification")}") { prefs.clearInboxItems(all.map { it.stamp }) }
                }) { Text("Clear all") }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (selection.count == shown.size) selection.clear() else selection.selectAll(shown.map { it.key }) },
                    allSelected = selection.count == shown.size,
                ) {
                    IconButton(onClick = {
                        val stamps = picked.map { it.stamp }
                        if (anyUnreadPicked) prefs.markInboxRead(stamps) else prefs.markInboxUnread(stamps)
                        selection.clear()
                    }) {
                        Icon(
                            painterResource(if (anyUnreadPicked) Ic.DoneAll else Ic.Unread),
                            if (anyUnreadPicked) "Mark as read" else "Mark as unread",
                        )
                    }
                    IconButton(onClick = {
                        val stamps = picked.map { it.stamp }
                        selection.clear()
                        withUndo("Cleared ${plural(stamps.size, "notification")}") { prefs.clearInboxItems(stamps) }
                    }) { Icon(painterResource(Ic.ClearAll), "Clear from inbox") }
                }
            } else {
                BackTopBar(
                    title = "Notifications",
                    onBack = leave,
                    subtitle = when {
                        unreadCount > 0 -> "$unreadCount unread"
                        all.isNotEmpty() -> "All read"
                        else -> null
                    },
                    actions = {
                        IconButton(onClick = { markAllRead() }) { Icon(painterResource(Ic.DoneAll), "Mark all as read") }
                        IconButton(onClick = actions.notifications) { Icon(Icons.Default.Settings, "Notification settings") }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Unread only") },
                                leadingIcon = { Icon(painterResource(Ic.Unread), null, Modifier.size(20.dp)) },
                                trailingIcon = { if (unreadOnly) Icon(Icons.Default.Check, null, Modifier.size(20.dp)) },
                                onClick = { menu = false; vm.setUnreadOnly(!unreadOnly) },
                            )
                            DropdownMenuItem(
                                text = { Text("Clear read") },
                                leadingIcon = { Icon(painterResource(Ic.ClearAll), null, Modifier.size(20.dp)) },
                                onClick = { menu = false; clearRead() },
                            )
                            DropdownMenuItem(
                                text = { Text("Clear all") },
                                leadingIcon = { Icon(painterResource(Ic.ClearAll), null, Modifier.size(20.dp)) },
                                enabled = all.isNotEmpty(),
                                onClick = { menu = false; confirmClearAll = true },
                            )
                            if (clearedCount > 0) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Bring back $clearedCount cleared") },
                                    leadingIcon = { Icon(painterResource(Ic.History), null, Modifier.size(20.dp)) },
                                    onClick = { menu = false; withUndo("Brought back $clearedCount") { prefs.restoreClearedInbox() } },
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Unread, then the type switcher. Each chip shows how many items it holds.
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = unreadOnly,
                    onClick = { vm.setUnreadOnly(!unreadOnly) },
                    label = { Text(if (unreadCount > 0) "Unread $unreadCount" else "Unread") },
                )
                InboxKind.entries.forEach { k ->
                    val count = if (k == InboxKind.ALL) all.size else all.count { k in it.kinds }
                    FilterChip(
                        selected = kind == k,
                        onClick = { vm.setKind(k) },
                        label = { Text(if (count > 0) "${k.label} $count" else k.label) },
                    )
                }
            }
            val now = remember(shown) { System.currentTimeMillis() }
            val grouped: List<Pair<String?, List<InboxItem>>> = remember(shown, groupByDay) {
                if (!groupByDay) listOf<Pair<String?, List<InboxItem>>>(null to shown)
                else shown.groupBy { dayLabel(it.atMillis, now) }.map { (label, list) -> label to list }
            }
            GitPullToRefresh(isRefreshing = loading, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 4.dp)) {
                    if (error != null) {
                        item(key = "error") {
                            Text(
                                "Some items couldn’t load: $error Pull down to try again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    if (shown.isEmpty() && !loading) {
                        item(key = "empty") {
                            val restore = clearedCount > 0 && all.isEmpty()
                            MessageState(
                                icon = painterResource(Ic.BellOutline),
                                title = when {
                                    unreadOnly -> "Nothing unread"
                                    kind == InboxKind.ALL -> "You’re all caught up"
                                    else -> "Nothing under ${kind.label}"
                                },
                                message = when {
                                    unreadOnly -> "Everything here has been read. Turn off Unread to see it again."
                                    restore -> "You cleared $clearedCount ${if (clearedCount == 1) "notification" else "notifications"}. They can come back."
                                    else -> when (kind) {
                                        InboxKind.WORKFLOWS -> "Finished runs you watch appear here. Tap the bell on a running workflow in a repository’s Actions tab."
                                        InboxKind.REVIEWS -> "No pull requests are waiting for your review."
                                        InboxKind.ASSIGNED -> "Nothing is assigned to you right now."
                                        InboxKind.MENTIONS -> "Nobody has mentioned you in an open issue or pull request."
                                        InboxKind.ALL -> "Workflow results, review requests, assignments and mentions show up here."
                                    }
                                },
                                actionLabel = if (restore) "Bring back" else null,
                                onAction = if (restore) ({ prefs.restoreClearedInbox() }) else null,
                            )
                        }
                    }
                    grouped.forEach { (label, group) ->
                        if (label != null) {
                            item(key = "day-$label") {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 2.dp),
                                )
                            }
                        }
                        items(group, key = { it.key }) { item ->
                            InboxRow(
                                item = item,
                                unread = marks.isUnread(item.key, item.atMillis),
                                selecting = selection.active,
                                selected = selection.has(item.key),
                                onClick = {
                                    if (selection.active) {
                                        selection.toggle(item.key)
                                    } else {
                                        if (markOnOpen) prefs.markInboxRead(listOf(item.stamp))
                                        when (val t = item.target) {
                                            is InboxTarget.Run -> actions.run(t.owner, t.name, t.runId)
                                            is InboxTarget.Thread -> actions.thread(t.owner, t.name, t.number)
                                        }
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (selection.active) selection.toggle(item.key) else selection.start(item.key)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Today, Yesterday, This week, Earlier: newest first, so the headings come out in this order. */
private fun dayLabel(at: Long, now: Long): String = when {
    DateUtils.isToday(at) -> "Today"
    DateUtils.isToday(at + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    now - at < 7 * DateUtils.DAY_IN_MILLIS -> "This week"
    else -> "Earlier"
}

@Composable
private fun InboxRow(
    item: InboxItem,
    unread: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        shape = RectangleShape,
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth().rowRule().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(22.dp).padding(top = 1.dp), contentAlignment = Alignment.Center) {
                val issue = item.issue
                when {
                    selecting -> SelectMark(selected)
                    issue != null -> {
                        val st = remember(issue) { issue.status() }
                        Icon(painterResource(st.icon), st.label, Modifier.size(20.dp), tint = st.color)
                    }
                    item.conclusion == "success" -> Icon(Icons.Default.Check, "Passed", Modifier.size(22.dp), tint = StatusColors.Open)
                    item.conclusion in setOf("failure", "timed_out", "startup_failure") ->
                        Icon(Icons.Default.Close, "Failed", Modifier.size(22.dp), tint = StatusColors.Closed)
                    else -> Box(Modifier.size(10.dp).background(StatusColors.Draft, CircleShape))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.subtitle + " · " + DateUtils.getRelativeTimeSpanString(item.atMillis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (unread && !selecting) {
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .semantics { contentDescription = "Unread" },
                )
            }
        }
    }
}
