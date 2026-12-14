package com.gitplay.app.ui.space

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.SpaceOrg
import com.gitplay.app.data.agoText
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.WorkKind
import com.gitplay.app.ui.WorkRole
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MenuTopBar
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SectionHeader
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.downloads.ActiveDownloadsButton
import com.gitplay.app.ui.home.WorkGraph
import com.gitplay.app.ui.home.fitHeight

/**
 * Home inside an organization. One screen, no scrolling (like Personal Home): who you are here, the same three work
 * counters limited to the organization, a pulse line, up to three failing runs, and three quick actions.
 * A number it could not get is a dash; there is never an error page unless nothing at all could be reached.
 */
@Composable
fun PulseScreen(
    vm: MainViewModel,
    pulse: PulseViewModel,
    org: SpaceOrg,
    myLogin: String,
    actions: Actions,
    onMenu: (() -> Unit)?,
    onOpenWork: (WorkKind, WorkRole) -> Unit,
    onNewRepo: () -> Unit,
    onInvite: () -> Unit,
    onTeams: () -> Unit,
) {
    val ui by pulse.ui.collectAsStateWithLifecycle()
    val counts by vm.spaceCounts.collectAsStateWithLifecycle()
    val finishedRuns by vm.prefs.recentRuns.collectAsStateWithLifecycle()
    val inboxMarks by vm.prefs.inboxMarks.collectAsStateWithLifecycle()
    val unreadRuns = remember(finishedRuns, inboxMarks) {
        finishedRuns.count { inboxMarks.isUnread("run-${it.runId}", it.at) && !inboxMarks.isCleared("run-${it.runId}", it.at) }
    }
    LaunchedEffect(pulse.org) { pulse.refresh() }
    val owner = org.role == "admin"
    val now = System.currentTimeMillis()

    Column(Modifier.fillMaxSize()) {
        MenuTopBar(
            title = org.login,
            onMenu = onMenu,
            actions = {
                ActiveDownloadsButton(onClick = actions.downloads)
                IconButton(onClick = actions.inbox) {
                    BadgedBox(badge = { if (unreadRuns > 0) Badge { Text(if (unreadRuns > 9) "9+" else unreadRuns.toString()) } }) {
                        Icon(
                            painterResource(Ic.BellOutline),
                            if (unreadRuns > 0) "Notifications, $unreadRuns unread" else "Notifications",
                        )
                    }
                }
            },
        )
        GitPullToRefresh(isRefreshing = ui.refreshing, onRefresh = { pulse.refresh(manual = true) }, modifier = Modifier.weight(1f)) {
            if (ui.unreachable && !ui.loading) {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Couldn’t reach GitHub", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Your numbers will appear when the connection is back.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                    )
                    OutlinedButton(onClick = { pulse.refresh(manual = true) }) { Text("Retry") }
                }
            } else BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = navBarClearance())) {
                val height = maxHeight
                val density = LocalDensity.current
                val factor = (maxHeight / 560.dp).coerceIn(0.72f, 1f)
                val scaled = Density(density.density * factor, density.fontScale)
                Box(Modifier.verticalScroll(rememberScrollState()).height(height)) {
                    CompositionLocalProvider(LocalDensity provides scaled) {
                        Column(Modifier.fitHeight()) {
                            // Who you are here.
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                                Text(
                                    ui.detail?.name?.takeIf { it.isNotBlank() } ?: org.login,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        append("Viewing as @").append(myLogin)
                                        org.roleLabel?.let { append(" · ").append(it) }
                                        ui.memberCount?.let { append(" · ").append(if (it == 1) "1 person" else "$it people") }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "Your comments and commits here are still yours.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            WorkGraph(counts.assigned, counts.pulls, counts.reviews, onOpenWork)

                            // The pulse of the whole organization.
                            SectionHeader("Pulse")
                            Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                PulseStat(ui.openPulls, "open PRs")
                                PulseStat(ui.openIssues, "open issues")
                                PulseStat(ui.memberCount, "people")
                            }

                            if (!ui.attentionHidden) {
                                SectionHeader("Needs attention")
                                if (ui.attention.isEmpty()) {
                                    Text(
                                        if (ui.attentionKnown) "All clear. Nothing needs you in ${org.login}." else "Checking…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                                    )
                                } else ui.attention.forEach { row ->
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                            .clickable { actions.run(row.owner, row.name, row.runId) }
                                            .padding(horizontal = 24.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(row.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                row.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            "Failed · " + agoText(row.atMs, now),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(start = 8.dp),
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(onClick = onNewRepo, modifier = Modifier.weight(1f).heightIn(min = 48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                    Text("New repo", maxLines = 1)
                                }
                                if (owner) OutlinedButton(onClick = onInvite, modifier = Modifier.weight(1f).heightIn(min = 48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                    Text("Invite", maxLines = 1)
                                }
                                OutlinedButton(onClick = onTeams, modifier = Modifier.weight(1f).heightIn(min = 48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                    Text("Teams", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulseStat(value: Int?, label: String) {
    Column {
        Text(
            value?.let { compactCount(it) } ?: "–",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
