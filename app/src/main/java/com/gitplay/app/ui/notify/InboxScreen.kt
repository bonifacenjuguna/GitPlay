@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.notify

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.components.status
import com.gitplay.app.ui.theme.StatusColors

@Composable
fun InboxScreen(vm: InboxViewModel, prefs: UserPrefs, actions: Actions) {
    val kind by vm.kind.collectAsStateWithLifecycle()
    val all by vm.all.collectAsStateWithLifecycle()
    val items by vm.visible.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val seenAt by prefs.inboxSeenAt.collectAsStateWithLifecycle()

    // Leaving through back marks everything as read; rotating or opening an item does not.
    val leave = { prefs.markInboxSeen(); actions.back() }
    BackHandler(onBack = leave)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = "Notifications",
                onBack = leave,
                actions = {
                    IconButton(onClick = prefs::markInboxSeen) { Icon(Icons.Default.Done, "Mark all as read") }
                    IconButton(onClick = actions.notifications) { Icon(Icons.Default.Settings, "Notification settings") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Type switcher. Each chip shows how many items it holds.
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InboxKind.entries.forEach { k ->
                    val count = if (k == InboxKind.ALL) all.size else all.count { k in it.kinds }
                    FilterChip(
                        selected = kind == k,
                        onClick = { vm.setKind(k) },
                        label = { Text(if (count > 0) "${k.label} $count" else k.label) },
                    )
                }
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
                    if (items.isEmpty() && !loading) {
                        item(key = "empty") {
                            MessageState(
                                icon = painterResource(Ic.BellOutline),
                                title = if (kind == InboxKind.ALL) "You’re all caught up" else "Nothing under ${kind.label}",
                                message = when (kind) {
                                    InboxKind.WORKFLOWS -> "Finished runs you watch appear here. Tap the bell on a running workflow in a repository’s Actions tab."
                                    InboxKind.REVIEWS -> "No pull requests are waiting for your review."
                                    InboxKind.ASSIGNED -> "Nothing is assigned to you right now."
                                    InboxKind.MENTIONS -> "Nobody has mentioned you in an open issue or pull request."
                                    InboxKind.ALL -> "Workflow results, review requests, assignments and mentions show up here."
                                },
                            )
                        }
                    }
                    items(items, key = { it.key }) { item ->
                        InboxRow(
                            item = item,
                            unread = item.atMillis > seenAt,
                            onClick = {
                                when (val t = item.target) {
                                    is InboxTarget.Run -> actions.run(t.owner, t.name, t.runId)
                                    is InboxTarget.Thread -> actions.thread(t.owner, t.name, t.number)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxRow(item: InboxItem, unread: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RectangleShape, color = Color.Transparent, modifier = Modifier.fillMaxWidth().rowRule()) {
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(22.dp).padding(top = 1.dp), contentAlignment = Alignment.Center) {
                val issue = item.issue
                when {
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
            if (unread) {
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
