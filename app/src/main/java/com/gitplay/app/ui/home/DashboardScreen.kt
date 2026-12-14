@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.home

import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.TextButton
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.plural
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
import com.gitplay.app.ui.downloads.ActiveDownloadsButton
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
    onOpenRepos: () -> Unit,
) {
    val userState by vm.user.collectAsStateWithLifecycle()
    val repoState by vm.repos.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val watching by vm.prefs.watchedRuns.collectAsStateWithLifecycle()
    val finishedRuns by vm.prefs.recentRuns.collectAsStateWithLifecycle()
    val inboxMarks by vm.prefs.inboxMarks.collectAsStateWithLifecycle()
    val unreadRuns = remember(finishedRuns, inboxMarks) {
        finishedRuns.count { inboxMarks.isUnread("run-${it.runId}", it.at) && !inboxMarks.isCleared("run-${it.runId}", it.at) }
    }
    val user = (userState as? UiState.Success)?.data

    // What needs you right now, in one line.
    val summary = remember(counts) {
        val a = counts.assigned
        val p = counts.pulls
        val r = counts.reviews
        if (a == null && p == null && r == null) null
        else buildList {
            r?.takeIf { it > 0 }?.let { add("${plural(it, "review")} waiting") }
            a?.takeIf { it > 0 }?.let { add("${plural(it, "issue")} assigned") }
            p?.takeIf { it > 0 }?.let { add(plural(it, "open PR")) }
        }.joinToString(" · ").ifEmpty { "You’re all caught up" }
    }
    val needsYou = (counts.reviews ?: 0) + (counts.assigned ?: 0) > 0
    Column(Modifier.fillMaxSize()) {
        MenuTopBar(
            title = "GitPlay",
            onMenu = onMenu,
            actions = {
                // Only while something is downloading: a quiet arrow, no words or numbers. Tap opens Downloads.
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
        GitPullToRefresh(isRefreshing = repoState.refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
            when {
                user == null && repoState.repos.isEmpty() && (userState is UiState.Error || repoState.error != null) ->
                    ErrorState(
                        message = (userState as? UiState.Error)?.message ?: repoState.error.orEmpty(),
                        onRetry = vm::refresh,
                        modifier = Modifier.align(Alignment.Center),
                    )
                user == null && repoState.loading -> SkeletonList(rows = 4)
                // Home never scrolls: the page is exactly as tall as the space, and shrinks to fit if it must.
                // The scroll modifier is only there so pull-to-refresh still receives the gesture.
                else -> BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = navBarClearance())) {
                    val wide = maxWidth > maxHeight
                    val height = maxHeight
                    // Shrink type and spacing together on short screens, so the layout still fills the full width.
                    val density = LocalDensity.current
                    val factor = (maxHeight / (if (wide) 290.dp else 560.dp)).coerceIn(0.72f, 1f)
                    val scaled = Density(density.density * factor, density.fontScale)
                    val work: @Composable () -> Unit = {
                        HomeGreeting(
                            avatar = user?.avatarUrl,
                            greeting = greeting(),
                            name = user?.name ?: user?.login ?: "Welcome",
                            status = summary.orEmpty(),
                            onProfile = user?.let { u -> { actions.user(u.login) } },
                        )
                        WorkGraph(counts.assigned, counts.pulls, counts.reviews, onOpenWork)
                        watching.firstOrNull()?.let { w ->
                            TextButton(
                                onClick = { actions.run(w.owner, w.repo, w.runId) },
                                modifier = Modifier.padding(horizontal = ScreenPadding),
                            ) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    "  Running: ${w.label}" + if (watching.size > 1) " (+${watching.size - 1})" else "",
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    val code: @Composable () -> Unit = {
                        val mine = repoState.repos
                        if (mine.isNotEmpty()) {
                            val languages = remember(mine) {
                                mine.mapNotNull { it.language }.groupingBy { it }.eachCount().map { it.key to it.value.toLong() }
                            }
                            if (!wide) Text(
                                "Your code", style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                            )
                            CodeCard(languages, mine.size, mine.sumOf { it.stars }, mine.sumOf { it.forks }, user?.followers ?: 0)
                        } else if (!repoState.loading && repoState.error == null) {
                            EmptyRepositories(access = access)
                        }
                    }
                    Box(Modifier.verticalScroll(rememberScrollState()).height(height)) {
                        CompositionLocalProvider(LocalDensity provides scaled) {
                            val actionPills: @Composable () -> Unit = {
                                HomeActions(onRecent = { actions.recent() }, onNewRepo = { actions.newRepo() })
                            }
                            if (wide) {
                                Row(Modifier.fitHeight().padding(horizontal = 8.dp)) {
                                    Column(Modifier.weight(1f)) { SearchPill(onClick = onSearch); work() }
                                    Column(Modifier.weight(1f)) { FeedbackCard(actions.feedback); code(); actionPills() }
                                }
                            } else {
                                Column(Modifier.fitHeight()) {
                                    SearchPill(onClick = onSearch)
                                    work()
                                    Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
                                    FeedbackCard(actions.feedback)
                                    code()
                                    Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
                                    actionPills()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Fills the available height, and scales the content down evenly when it is naturally taller than that. */
internal fun Modifier.fitHeight(): Modifier = layout { measurable, constraints ->
    val page = measurable.measure(constraints.copy(minHeight = constraints.maxHeight, maxHeight = Constraints.Infinity))
    val scale = minOf(1f, constraints.maxHeight.toFloat() / page.height.coerceAtLeast(1))
    layout(page.width, constraints.maxHeight) {
        page.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth().heightIn(min = 46.dp).liquidGlass(CircleShape, 40.dp, rememberAmbient()),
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

