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
    val recents by vm.prefs.recents.collectAsStateWithLifecycle()
    val watching by vm.prefs.watchedRuns.collectAsStateWithLifecycle()
    val finishedRuns by vm.prefs.recentRuns.collectAsStateWithLifecycle()
    val inboxMarks by vm.prefs.inboxMarks.collectAsStateWithLifecycle()
    val unreadRuns = remember(finishedRuns, inboxMarks) {
        finishedRuns.count { inboxMarks.isUnread("run-${it.runId}", it.at) && !inboxMarks.isCleared("run-${it.runId}", it.at) }
    }
    val bookmarks by vm.prefs.bookmarks.collectAsStateWithLifecycle()
    val updatedAt by vm.lastUpdated.collectAsStateWithLifecycle()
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
    val synced = if (updatedAt == 0L) null else remember(updatedAt) {
        if (System.currentTimeMillis() - updatedAt < 10_000) "synced just now"
        else "synced " + android.text.format.DateUtils.getRelativeTimeSpanString(
            updatedAt, System.currentTimeMillis(), android.text.format.DateUtils.SECOND_IN_MILLIS,
            android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString().lowercase()
    }
    val shortcuts = remember(actions) {
        listOf(
            QuickAction("New repo", Ic.Add) { actions.newRepo() },
            QuickAction("Bookmarks", Ic.BookmarkOutline) { actions.bookmarks() },
            QuickAction("Starred", Ic.StarOutline) { actions.starred() },
            QuickAction("Recent", Ic.History) { actions.recent() },
            QuickAction("Gists", Ic.Code) { actions.gists() },
        )
    }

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
                else -> LazyColumn(contentPadding = PaddingValues(bottom = navBarClearance())) {
                    // A real search field (not a bare icon): it reads as "type here", and opens Explore.
                    item { SearchPill(onClick = onSearch) }

                    item {
                        HeroCard(
                            avatar = user?.avatarUrl,
                            greeting = greeting(),
                            name = user?.name ?: user?.login ?: "Welcome",
                            summary = summary,
                            synced = synced,
                            onProfile = user?.let { u -> { actions.user(u.login) } },
                        )
                    }

                    item { QuickActions(shortcuts) }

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

                    item {
                        Box(Modifier.padding(top = 10.dp)) {
                            AttentionTiles(counts.assigned, counts.pulls, counts.reviews, onOpenWork)
                        }
                    }

                    item { FeedbackCard(actions.feedback) }

                    // Continue where you left off
                    val byName = repoState.repos.associateBy { it.fullName.lowercase() }
                    if (recents.isNotEmpty()) {
                        item {
                            SectionHeader("Continue where you left off", action = { SeeAll(actions.recent) })
                        }
                        item { RepoCarousel(recents.take(CAROUSEL_MAX), byName, actions) }
                    }

                    // Saved for later
                    if (bookmarks.isNotEmpty()) {
                        item {
                            SectionHeader("Bookmarks", action = { SeeAll(actions.bookmarks) })
                        }
                        item { RepoCarousel(bookmarks.take(CAROUSEL_MAX), byName, actions) }
                    }

                    // Your repositories, most recently active first
                    // Continue is what you opened; this is what changed. Anything already shown above is left out,
                    // so the two lists never repeat each other.
                    val opened = recents.take(CAROUSEL_MAX).map { it.lowercase() }.toSet()
                    val active = repoState.repos
                        .filter { it.fullName.lowercase() !in opened }
                        .sortedByDescending { it.lastActivity ?: "" }.take(3)
                    if (active.isNotEmpty()) {
                        item { SectionHeader("Recently active", action = { SeeAll(onOpenRepos, "All repos") }) }
                        items(active, key = { "active-${it.id}" }) { repo ->
                            Box(Modifier.padding(horizontal = ScreenPadding)) {
                                RepoCard(repo, onClick = { actions.repo(repo.owner.login, repo.name) })
                            }
                        }
                    }

                    // Language mix and totals live in Statistics now.
                    if (repoState.repos.isEmpty() && !repoState.loading && repoState.error == null) {
                        item { EmptyRepositories(access = access) }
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

private const val CAROUSEL_MAX = 8

@Composable
private fun SeeAll(onClick: () -> Unit, label: String = "See all") {
    TextButton(onClick = onClick) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

/** Horizontal cards for repositories known by name. One card is shown full width, several scroll sideways. */
@Composable
private fun RepoCarousel(names: List<String>, known: Map<String, GhRepo>, actions: Actions) {
    if (names.size == 1) {
        val repo = known[names[0].lowercase()] ?: stubRepo(names[0])
        Box(Modifier.padding(horizontal = ScreenPadding)) {
            RepoTile(repo, onClick = { actions.repo(repo.owner.login, repo.name) }, modifier = Modifier.fillMaxWidth())
        }
    } else LazyRow(
        contentPadding = PaddingValues(horizontal = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(names, key = { it.lowercase() }) { full ->
            val repo = known[full.lowercase()] ?: stubRepo(full)
            RepoTile(repo, onClick = { actions.repo(repo.owner.login, repo.name) })
        }
    }
}
