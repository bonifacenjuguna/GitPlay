@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.home

import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.WorkKind
import com.gitplay.app.ui.WorkRole
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.EmptyRepositories
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LanguageBar
import com.gitplay.app.ui.components.MenuTopBar
import com.gitplay.app.ui.components.RepoTile
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SectionHeader
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.components.stubRepo
import com.gitplay.app.ui.theme.brandBrush
import java.util.Calendar

private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 5 -> "Working late"
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun DashboardScreen(
    vm: MainViewModel,
    actions: Actions,
    onMenu: (() -> Unit)?,
    onOpenWork: (WorkKind, WorkRole) -> Unit,
    onSearch: () -> Unit,
) {
    val userState by vm.user.collectAsStateWithLifecycle()
    val repoState by vm.repos.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val recents by vm.prefs.recents.collectAsStateWithLifecycle()
    val watching by vm.prefs.watchedRuns.collectAsStateWithLifecycle()
    val finishedRuns by vm.prefs.recentRuns.collectAsStateWithLifecycle()
    val seenAt by vm.prefs.inboxSeenAt.collectAsStateWithLifecycle()
    val unreadRuns = remember(finishedRuns, seenAt) { finishedRuns.count { it.at > seenAt } }
    val user = (userState as? UiState.Success)?.data

    Column(Modifier.fillMaxSize()) {
        MenuTopBar(
            title = "GitPlay",
            onMenu = onMenu,
            actions = {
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
        GitPullToRefresh(isRefreshing = repoState.refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
            when {
                user == null && repoState.repos.isEmpty() && (userState is UiState.Error || repoState.error != null) ->
                    ErrorState(
                        message = (userState as? UiState.Error)?.message ?: repoState.error.orEmpty(),
                        onRetry = vm::refresh,
                        modifier = Modifier.align(Alignment.Center),
                    )
                user == null && repoState.loading -> SkeletonList(rows = 4)
                else -> LazyColumn(contentPadding = PaddingValues(bottom = navBarClearance())) {
                    // A real search field (not a bare icon): it reads as "type here", and opens Explore.
                    item { SearchPill(onClick = onSearch) }

                    // Identity header: plain, left-aligned, no gradient slab
                    item {
                        val stars = repoState.repos.sumOf { it.stars }
                        Row(
                            Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (user != null) Avatar(user.avatarUrl, 52.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(greeting(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    user?.name ?: user?.login ?: "Welcome",
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 1,
                                )
                                Text(
                                    "${repoState.repos.size} repositories · ${compactCount(stars)} stars earned",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Runs the user is watching right now
                    if (watching.isNotEmpty()) {
                        item { SectionHeader("Running now") }
                        items(watching, key = { "watch-${it.runId}" }) { w ->
                            Surface(
                                onClick = { actions.run(w.owner, w.repo, w.runId) },
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                color = Color.Transparent,
                                modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().rowRule(),
                            ) {
                                Row(
                                    Modifier.padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(w.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(
                                                w.fullName,
                                                w.branch,
                                                if (w.jobsTotal > 0) "${w.jobsDone}/${w.jobsTotal} jobs" else null,
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Attention: one ruled strip instead of three tiles
                    item { SectionHeader("Needs your attention") }
                    item {
                        Row(
                            Modifier
                                .padding(horizontal = ScreenPadding)
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                        ) {
                            AttentionCell("Assigned issues", counts.assigned, Ic.Issue, Modifier.weight(1f)) {
                                onOpenWork(WorkKind.ISSUES, WorkRole.ASSIGNED)
                            }
                            VerticalRule()
                            AttentionCell("Open PRs", counts.pulls, Ic.Pull, Modifier.weight(1f)) {
                                onOpenWork(WorkKind.PULLS, WorkRole.CREATED)
                            }
                            VerticalRule()
                            AttentionCell("To review", counts.reviews, Ic.Eye, Modifier.weight(1f)) {
                                onOpenWork(WorkKind.PULLS, WorkRole.REVIEW)
                            }
                        }
                    }

                    // Continue
                    if (recents.isNotEmpty()) {
                        item { SectionHeader("Continue where you left off") }
                        item {
                            val byName = remember(repoState.repos) { repoState.repos.associateBy { it.fullName.lowercase() } }
                            if (recents.size == 1) {
                                val repo = byName[recents[0].lowercase()] ?: stubRepo(recents[0])
                                Box(Modifier.padding(horizontal = ScreenPadding)) {
                                    RepoTile(repo, onClick = { actions.repo(repo.owner.login, repo.name) }, modifier = Modifier.fillMaxWidth())
                                }
                            } else LazyRow(
                                contentPadding = PaddingValues(horizontal = ScreenPadding),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(recents, key = { it }) { full ->
                                    val repo = byName[full.lowercase()] ?: stubRepo(full)
                                    RepoTile(repo, onClick = { actions.repo(repo.owner.login, repo.name) })
                                }
                            }
                        }
                    }

                    // Insights
                    if (repoState.repos.isNotEmpty()) {
                        item { SectionHeader("Your code at a glance") }
                        item {
                            val repos = repoState.repos
                            val languages = remember(repos) {
                                repos.mapNotNull { it.language }.groupingBy { it }.eachCount().map { it.key to it.value.toLong() }
                            }
                            Box(Modifier.padding(horizontal = ScreenPadding).fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                    StatStrip(
                                        listOf(
                                            compactCount(repos.size) to "Repos",
                                            compactCount(repos.sumOf { it.stars }) to "Stars",
                                            compactCount(repos.sumOf { it.forks }) to "Forks",
                                            compactCount(user?.followers ?: 0) to "Followers",
                                        )
                                    )
                                    if (languages.isNotEmpty()) LanguageBar(languages)
                                }
                            }
                        }
                    } else if (!repoState.loading && repoState.error == null) {
                        item { EmptyRepositories() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth().heightIn(min = 52.dp).liquidGlass(CircleShape, 40.dp, rememberAmbient()),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Search repositories and people",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AttentionCell(label: String, count: Int?, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                count?.toString() ?: "–",
                style = MaterialTheme.typography.titleLarge,
                color = if ((count ?: 0) > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
private fun VerticalRule() {
    Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}
