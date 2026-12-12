@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.gitplay.app.data.StatsRange
import com.gitplay.app.data.UsageStats
import com.gitplay.app.data.busiestWeekday
import com.gitplay.app.data.chartBuckets
import com.gitplay.app.data.daysIn
import com.gitplay.app.data.peakHour
import com.gitplay.app.data.percentChange
import com.gitplay.app.data.previous
import com.gitplay.app.data.quotaRunsOutIn
import com.gitplay.app.data.statsCsv
import com.gitplay.app.data.streaks
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.shareText
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.DayStats
import com.gitplay.app.data.StatsSnapshot
import com.gitplay.app.data.UiState
import com.gitplay.app.data.lastDays
import com.gitplay.app.data.model.GhRate
import com.gitplay.app.data.model.GhRateLimit
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.data.total
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---------- State ----------

class StatsViewModel(private val container: AppContainer) : ViewModel() {
    private val _snapshot = MutableStateFlow(container.stats.snapshot())
    val snapshot: StateFlow<StatsSnapshot> = _snapshot.asStateFlow()
    private val _rate = MutableStateFlow<UiState<GhRateLimit>>(UiState.Loading)
    val rate: StateFlow<UiState<GhRateLimit>> = _rate.asStateFlow()
    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    /** When the background run watcher asked GitHub something (last hour). */
    val watchChecks: StateFlow<List<Long>> = container.prefs.watchRequests

    init {
        loadRate()
        refresh()
    }

    val prefs get() = container.prefs
    private val _paused = MutableStateFlow(container.stats.paused)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    fun setPaused(on: Boolean) { container.stats.pause(on); _paused.value = on; refresh() }

    fun removeRepos(keys: Set<String>): UsageStats.RemovedRepos = container.stats.removeRepos(keys).also { refresh() }
    fun restoreRepos(removed: UsageStats.RemovedRepos) { container.stats.restoreRepos(removed); refresh() }

    /** Re-reads the local counters. Cheap; the screen calls it every few seconds while it is open. */
    fun refresh() {
        _snapshot.value = container.stats.snapshot()
        viewModelScope.launch(Dispatchers.IO) { _cacheBytes.value = container.cacheSize() }
    }

    /** GitHub's own quota numbers. Asking for them is free: /rate_limit does not count against the limit. */
    fun loadRate() {
        viewModelScope.launch {
            _rate.value = UiState.Loading
            _rate.value = safeCall { container.gitHub.rateLimit() }.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.toUserMessage()) },
            )
        }
    }

    fun reset() {
        container.stats.reset()
        refresh()
    }
}

private val TABS = listOf("Overview", "Activity", "Repos", "API")

// ---------- Screen ----------

@Composable
fun StatisticsScreen(vm: StatsViewModel, actions: Actions, main: com.gitplay.app.ui.MainViewModel) {
    val myRepos by main.repos.collectAsStateWithLifecycle()
    val me = (main.user.collectAsStateWithLifecycle().value as? UiState.Success)?.data
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val rate by vm.rate.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val watchChecks by vm.watchChecks.collectAsStateWithLifecycle()
    val range by vm.prefs.statsRange.collectAsStateWithLifecycle()
    val hidden by vm.prefs.hiddenStats.collectAsStateWithLifecycle()
    val paused by vm.paused.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val selection = rememberSelection()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var openDay by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(3_000)
            vm.refresh()
        }
    }

    val days = remember(snap, range) { snap.daysIn(range) }
    val sum = remember(days) { days.map { it.second }.total() }
    val before = remember(snap, range) { snap.previous(range) }
    val heat = remember(snap) { snap.lastDays(16 * 7) }
    // "All" uses the running totals, which also cover time before repositories were counted per day.
    val repos = if (range == StatsRange.ALL) snap.repos else sum.repoViews.entries.sortedByDescending { it.value }.map { it.key to it.value }
    val names = repos.map { it.first }
    LaunchedEffect(names) { selection.retain(names) }
    BackHandler(enabled = selection.active) { selection.clear() }
    fun shown(card: StatsCard) = card.name !in hidden

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val text = statsCsv(vm.snapshot.value.daysIn(StatsRange.ALL))
            val saved = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            snackbar.showSnackbar(if (saved) "Statistics exported" else "Couldn’t save the file")
        }
    }

    fun openRepo(name: String) {
        actions.repo(name.substringBefore('/'), name.substringAfter('/'))
    }

    fun shareSummary() {
        val top = repos.take(3).joinToString("\n") { "• ${it.first} (${it.second}×)" }
        val period = if (range == StatsRange.ALL) "all time" else range.label.lowercase()
        shareText(
            context,
            "My GitPlay, $period: ${duration(sum.seconds)} in the app, ${plural(sum.sessions, "visit")}, " +
                "${plural(sum.writes, "change")} made, ${streaks(snap.daysIn(StatsRange.ALL)).current}-day streak." +
                if (top.isEmpty()) "" else "\n$top",
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val everything = selection.count == names.size
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (everything) selection.clear() else selection.selectAll(names) },
                    allSelected = everything,
                ) {
                    IconButton(onClick = {
                        val added = vm.prefs.addBookmarks(names.filter { selection.has(it) })
                        selection.clear()
                        scope.launch { snackbar.showSnackbar(if (added == 0) "Already bookmarked" else "Bookmarked $added") }
                    }) { Icon(painterResource(Ic.Bookmark), "Bookmark") }
                    IconButton(onClick = {
                        shareText(context, names.filter { selection.has(it) }.joinToString("\n") { "https://github.com/$it" })
                        selection.clear()
                    }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = {
                        val removed = vm.removeRepos(selection.keys)
                        val count = selection.count
                        selection.clear()
                        scope.launch {
                            val result = snackbar.showSnackbar(
                                "Removed ${plural(count, "repository", "repositories")} from statistics", "Undo",
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) vm.restoreRepos(removed)
                        }
                    }) { Icon(Icons.Default.Delete, "Remove from statistics") }
                }
            } else {
                BackTopBar(
                    "Statistics", actions.back,
                    subtitle = if (paused) "Counting is paused" else "Counted on this phone",
                    actions = {
                        IconButton(onClick = { shareSummary() }) { Icon(painterResource(Ic.Share), "Share summary") }
                        IconButton(onClick = { settings = true }) { Icon(painterResource(Ic.Filter), "Settings") }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                TABS.forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { selection.clear(); tab = i }, text = { Text(label) })
                }
            }
            // Each tab keeps its own scroll position.
            key(tab) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatsRange.entries.forEach { r ->
                            FilterChip(selected = r == range, onClick = { selection.clear(); vm.prefs.setStatsRange(r) }, label = { Text(r.label) })
                        }
                    }
                    when (tab) {
                        0 -> {
                            if (shown(StatsCard.USAGE)) Card {
                                CardTitle("Your usage", if (before != null) "Compared with the ${range.label.lowercase()} before" else range.label)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Trend(duration(sum.seconds), "In the app", percentChange(sum.seconds, before?.seconds))
                                    Trend("${sum.sessions}", "Visits", percentChange(sum.sessions.toLong(), before?.sessions?.toLong()))
                                    Trend("${sum.views["repo"] ?: 0}", "Repos", percentChange((sum.views["repo"] ?: 0).toLong(), before?.views?.get("repo")?.toLong()))
                                    Trend("${sum.writes}", "Changes", percentChange(sum.writes.toLong(), before?.writes?.toLong()))
                                }
                            }
                            if (shown(StatsCard.STREAKS)) Streaks(snap)
                            if (shown(StatsCard.INSIGHTS)) Insights(days, sum)
                            if (shown(StatsCard.CODE) && myRepos.repos.isNotEmpty()) {
                                Group("Your code", "From your repositories")
                                val mine = myRepos.repos
                                val languages = remember(mine) {
                                    mine.mapNotNull { it.language }.groupingBy { it }.eachCount().map { it.key to it.value.toLong() }
                                }
                                com.gitplay.app.ui.home.CodeCard(languages, mine.size, mine.sumOf { it.stars }, mine.sumOf { it.forks }, me?.followers ?: 0)
                            }
                        }
                        1 -> {
                            if (shown(StatsCard.TIME)) Card {
                                val active = days.count { it.second.active }
                                CardTitle("Time in the app", "${duration(sum.seconds / days.size)} a day on average")
                                if (range == StatsRange.TODAY) {
                                    val hours = (0..23).map { (sum.byHour[it.toString()] ?: 0).toFloat() }
                                    BarChart(hours, (0..23).map { "$it:00" }, describe = { i -> "$i:00 · ${hours[i].toInt()} visits and screens" })
                                } else {
                                    val bars = chartBuckets(days)
                                    val weekly = bars.size < days.size
                                    BarChart(
                                        values = bars.map { it.second / 60f },
                                        labels = bars.map { shortDay(it.first, days.size) },
                                        describe = { i -> "${if (weekly) "Week of " else ""}${longDay(bars[i].first)} · ${duration(bars[i].second)}" },
                                    )
                                    Caption("Active $active of ${days.size} days.")
                                }
                            }
                            if (shown(StatsCard.HEATMAP)) Card {
                                CardTitle("Activity", "Last 16 weeks · tap a day for details")
                                Heatmap(heat) { openDay = it }
                            }
                            if (shown(StatsCard.VIEWS)) Card {
                                CardTitle("What you look at", "Screens opened · ${range.label}")
                                val rows = VIEW_LABELS.map { (k, label) -> label to (sum.views[k] ?: 0) }.sortedByDescending { it.second }
                                val max = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                                if (rows.all { it.second == 0 }) Caption("Nothing yet. Open a repository and it will show up here.")
                                else rows.forEach { (label, count) -> BarRow(label, count, max) }
                            }
                        }
                        2 -> RepoRanking(repos, selection, ::openRepo)
                        else -> {
                            if (shown(StatsCard.QUOTA)) {
                                QuotaCard(rate, onRefresh = vm::loadRate)
                                Forecast(rate)
                            }
                            if (shown(StatsCard.HOURLY)) Card {
                                CardTitle("Requests per hour", "Last 24 hours · ${snap.hourly.sum()} total")
                                LineChart(snap.hourly)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Caption("24h ago"); Caption("12h"); Caption("Now")
                                }
                                val checks = watchChecks.count { it > System.currentTimeMillis() - 3_600_000L }
                                if (checks > 0) {
                                    Caption("Run watching made ${plural(checks, "check")} in the last hour. Checks that find nothing new don’t use your quota.")
                                }
                            }
                            if (shown(StatsCard.TRAFFIC)) Card {
                                val cost = sum.requests
                                val free = sum.saved
                                val hit = if (cost + free > 0) free * 100 / (cost + free) else 0
                                CardTitle("How the app talks to GitHub", range.label)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Tile("$cost", "Quota used")
                                    Tile("$hit%", "Served free")
                                    Tile("${sum.errors}", "Errors")
                                    Tile(if (cost > 0) "${sum.latencyMs / cost} ms" else "–", "Avg. speed")
                                }
                                Caption("“Served free” came from the on-device cache or was unchanged, so it cost no quota. Downloaded ≈ ${formatSize(sum.bytes)}.")
                            }
                            if (shown(StatsCard.AREAS)) Card {
                                CardTitle("Requests by area", range.label)
                                val total = sum.areas.values.sum().coerceAtLeast(1)
                                val rows = sum.areas.entries.sortedByDescending { it.value }
                                if (rows.isEmpty()) Caption("No requests yet.")
                                else {
                                    TableHeader("Area", "Requests", "Share")
                                    rows.forEachIndexed { i, (area, count) ->
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (i == 0) 0.12f else 0.06f))
                                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(area, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                            Text("$count", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
                                            Text("${count * 100 / total}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
                                        }
                                    }
                                }
                            }
                            if (shown(StatsCard.DEVICE)) Card {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    Tile(formatSize(cacheBytes), "Cached responses")
                                    Tile(sinceLabel(snap.firstUse), "Counting since")
                                }
                                Caption("Statistics never leave your phone. GitPlay has no analytics.")
                            }
                        }
                    }
                }
            }
        }
    }

    openDay?.let { date -> DaySheet(date, snap.days[date] ?: DayStats()) { openDay = null } }
    if (settings) {
        StatsSettings(
            range = range, onRange = vm.prefs::setStatsRange,
            hidden = hidden, onShown = { card, on -> vm.prefs.setStatsCardShown(card.name, on) },
            paused = paused, onPaused = vm::setPaused,
            onExport = { settings = false; export.launch("gitplay-statistics-${LocalDate.now()}.csv") },
            onReset = { settings = false; confirmReset = true },
            onDismiss = { settings = false },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset statistics?") },
            text = { Text("Your time in the app, screens opened and request counts will start again from zero. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; vm.reset() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/** A number with how it moved since the period before. */
@Composable
private fun Trend(value: String, label: String, change: Int?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Tile(value, label)
        if (change != null) {
            Text(
                if (change > 0) "▲ $change%" else if (change < 0) "▼ ${-change}%" else "Same",
                style = MaterialTheme.typography.labelSmall,
                color = if (change > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Insights(days: List<Pair<LocalDate, DayStats>>, sum: DayStats) {
    val active = days.count { it.second.active }
    val lines = listOfNotNull(
        // One week or less has a single sample per weekday, which says nothing about habits.
        if (days.size > 7) busiestWeekday(days)?.let { (day, seconds) ->
            "${day.getDisplayName(TextStyle.FULL, Locale.getDefault())} is your busiest day, about ${duration(seconds)}."
        } else null,
        peakHour(sum.byHour)?.let { "You are most active around $it:00." },
        VIEW_LABELS.filter { (sum.views[it.first] ?: 0) > 0 }.maxByOrNull { sum.views[it.first] ?: 0 }
            ?.let { "You open ${it.second} more than anything else." },
        sum.areas.maxByOrNull { it.value }?.let { "${it.key} uses the most quota." },
        if (active > 0) "On days you use GitPlay, you spend about ${duration(sum.seconds / active)}." else null,
    )
    Card {
        CardTitle("Insights", "Worked out from your own numbers")
        if (lines.isEmpty()) Caption("Use the app a little and patterns will show up here.")
        else lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Forecast(state: UiState<GhRateLimit>) {
    val core = (state as? UiState.Success)?.data?.resources?.core ?: return
    val seconds = quotaRunsOutIn(core.limit, core.remaining, core.reset, System.currentTimeMillis() / 1000)
    Card {
        CardTitle("Forecast", "At this hour’s pace")
        Text(
            if (seconds == null) "Your quota should last until it refills."
            else "Core quota could run out in about ${duration(seconds)}, before it refills.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (seconds == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
    }
}

private val VIEW_LABELS = listOf(
    "repo" to "Repositories", "file" to "Files", "thread" to "Issues & PRs", "commit" to "Commits",
    "run" to "Workflow runs", "user" to "Profiles", "gist" to "Gists",
)

// ---------- Streaks ----------

@Composable
private fun Streaks(snap: StatsSnapshot) {
    val s = remember(snap) { streaks(snap.daysIn(StatsRange.ALL)) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Pill("Current streak", plural(s.current, "day"), Modifier.weight(1f))
        Pill("Longest streak", plural(s.longest, "day"), Modifier.weight(1f))
    }
}

@Composable
private fun Pill(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.liquidGlass(RoundedCornerShape(20.dp), 20.dp, rememberAmbient()).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Quota ----------

@Composable
private fun QuotaCard(state: UiState<GhRateLimit>, onRefresh: () -> Unit) {
    Card {
        when (state) {
            UiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is UiState.Error -> {
                Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRefresh) { Text("Try again") }
            }
            is UiState.Success -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Gauge("Core", state.data.resources.core)
                    Gauge("Search", state.data.resources.search)
                }
                Caption("Core covers repositories, files, issues and everything else. Search has its own, smaller allowance. Both refill every hour.")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
    }
}

@Composable
private fun Gauge(label: String, rate: GhRate) {
    val remaining = rate.remaining.coerceAtLeast(0)
    val fraction = if (rate.limit > 0) remaining.toFloat() / rate.limit else 0f
    val minutes = ((rate.reset * 1000 - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
    val color = if (fraction < 0.2f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Ring(fraction, 112.dp, 10.dp, color) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$remaining", style = MaterialTheme.typography.titleLarge)
                Text("of ${rate.limit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(
            if (rate.limit > 0) "Resets in $minutes min" else "Unavailable",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------- Charts (plain Canvas, no extra dependencies) ----------

@Composable
private fun Ring(fraction: Float, size: Dp, stroke: Dp, color: Color, content: @Composable () -> Unit) {
    val shown = grown(fraction.coerceIn(0f, 1f), 700)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val box = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, tl, box, style = Stroke(s, cap = StrokeCap.Round))
            if (shown > 0f) drawArc(color, -90f, 360f * shown, false, tl, box, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Tap a bar to read its value. The latest bar is selected to begin with. */
@Composable
private fun BarChart(values: List<Float>, labels: List<String>, describe: (Int) -> String, height: Dp = 120.dp) {
    if (values.isEmpty()) return
    var selected by remember(values.size) { mutableIntStateOf(values.lastIndex) }
    val grow = grown(1f, 600)
    val primary = MaterialTheme.colorScheme.primary
    val stub = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Text(describe(selected.coerceIn(0, values.lastIndex)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(
        Modifier.fillMaxWidth().height(height).pointerInput(values.size) {
            detectTapGestures { o -> selected = ((o.x / size.width) * values.size).toInt().coerceIn(0, values.lastIndex) }
        },
    ) {
        val gap = if (values.size > 20) 3.dp.toPx() else 6.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val x = i * (w + gap)
            val h = (size.height * (v / max) * grow).coerceAtLeast(3.dp.toPx())
            val on = v > 0f
            drawRoundRect(
                color = if (!on) stub else if (i == selected) primary else primary.copy(alpha = 0.45f),
                topLeft = Offset(x, size.height - h), size = Size(w, h), cornerRadius = CornerRadius(w.coerceAtMost(8.dp.toPx()) / 2),
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val first = labels.first(); val last = labels.last()
        Caption(first)
        if (labels.size > 6) Caption(labels[labels.size / 2])
        Caption(last)
    }
}

@Composable
private fun LineChart(values: List<Int>, height: Dp = 96.dp) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1).toFloat()
    val progress = grown(1f, 700)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val pad = 6.dp.toPx()
        val h = size.height - pad * 2
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        drawLine(grid, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), 1.dp.toPx())
        drawLine(grid, Offset(0f, pad), Offset(size.width, pad), 1.dp.toPx())
        val pts = values.mapIndexed { i, v -> Offset(i * step, pad + h - h * (v / max) * progress) }
        val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val fill = Path().apply {
            addPath(line)
            lineTo(pts.last().x, size.height - pad); lineTo(pts.first().x, size.height - pad); close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(primary, 3.5.dp.toPx(), pts.last())
    }
}

@Composable
private fun Heatmap(days: List<Pair<LocalDate, DayStats>>, onDay: (LocalDate) -> Unit) {
    if (days.isEmpty()) return
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val start = days.first().first
    val offset = start.dayOfWeek.value - 1 // Monday first
    val cols = (offset + days.size + 6) / 7
    val max = (days.maxOfOrNull { it.second.seconds } ?: 0L).coerceAtLeast(1L)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(cols / 7f).pointerInput(days.last().first) {
            detectTapGestures { o ->
                val step = (size.width + 3.dp.toPx()) / cols
                val row = (o.y / step).toInt()
                if (row in 0..6) days.getOrNull((o.x / step).toInt() * 7 + row - offset)?.let { onDay(it.first) }
            }
        },
    ) {
        val gap = 3.dp.toPx()
        val cell = (size.width - gap * (cols - 1)) / cols
        days.forEachIndexed { i, (_, s) ->
            val idx = offset + i
            val col = idx / 7; val row = idx % 7
            val level = if (s.seconds <= 0L && !s.active) 0f else 0.25f + 0.75f * (s.seconds.toFloat() / max)
            drawRoundRect(
                color = if (level == 0f) empty else primary.copy(alpha = level.coerceIn(0.25f, 1f)),
                topLeft = Offset(col * (cell + gap), row * (cell + gap)),
                size = Size(cell, cell), cornerRadius = CornerRadius(cell * 0.28f),
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Caption("Less")
        Spacer(Modifier.width(6.dp))
        listOf(0.07f, 0.3f, 0.55f, 0.8f, 1f).forEach { a ->
            Box(Modifier.padding(horizontal = 2.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(if (a < 0.1f) empty else primary.copy(alpha = a)))
        }
        Spacer(Modifier.width(6.dp))
        Caption("More")
    }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int) {
    val frac = grown(value.toFloat() / max, 500)
    Column(Modifier.padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("$value", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac.coerceIn(0f, 1f)).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

// ---------- Building blocks ----------

/** Animates from 0 to [target] the first time the chart appears. */
@Composable
private fun grown(target: Float, ms: Int = 600): Float {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { go = true }
    val v by animateFloatAsState(if (go) target else 0f, tween(ms), label = "grow")
    return v
}

@Composable
private fun Group(title: String, subtitle: String?) {
    Column(Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (subtitle != null) Caption(subtitle)
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = ScreenPadding).fillMaxWidth()
            .liquidGlass(RoundedCornerShape(24.dp), 24.dp, rememberAmbient()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun CardTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Tile(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
internal fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TableHeader(a: String, b: String, c: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(a, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(b, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
        Text(c, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
    }
}

// ---------- Formatting ----------

internal fun duration(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m"
    else -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
}

private fun shortDay(d: LocalDate, span: Int): String =
    if (span <= 7) d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    else d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

internal fun longDay(d: LocalDate): String =
    if (d == LocalDate.now()) "Today" else d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

private fun sinceLabel(epoch: Long): String =
    java.time.Instant.ofEpochMilli(epoch).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
