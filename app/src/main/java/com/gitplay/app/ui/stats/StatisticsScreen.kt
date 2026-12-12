@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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

private val RANGES = listOf(7, 14, 30)

// ---------- Screen ----------

@Composable
fun StatisticsScreen(vm: StatsViewModel, actions: Actions, main: com.gitplay.app.ui.MainViewModel) {
    val myRepos by main.repos.collectAsStateWithLifecycle()
    val me = (main.user.collectAsStateWithLifecycle().value as? UiState.Success)?.data
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val rate by vm.rate.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val watchChecks by vm.watchChecks.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val n = RANGES[range]

    LaunchedEffect(Unit) {
        while (true) {
            delay(3_000)
            vm.refresh()
        }
    }

    val days = remember(snap, n) { snap.lastDays(n) }
    val sum = remember(days) { days.map { it.second }.total() }
    val heat = remember(snap) { snap.lastDays(16 * 7) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Statistics", actions.back) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Your repositories: language mix and totals (moved here from Home).
            if (myRepos.repos.isNotEmpty()) {
                Group("Your code", "From your repositories")
                val repos = myRepos.repos
                val languages = remember(repos) {
                    repos.mapNotNull { it.language }.groupingBy { it }.eachCount().map { it.key to it.value.toLong() }
                }
                com.gitplay.app.ui.home.CodeCard(languages, repos.size, repos.sumOf { it.stars }, repos.sumOf { it.forks }, me?.followers ?: 0)
            }

            // Range switch drives the "You" half of the screen.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) {
                RANGES.forEachIndexed { i, d ->
                    SegmentedButton(
                        selected = range == i,
                        onClick = { range = i },
                        shape = SegmentedButtonDefaults.itemShape(i, RANGES.size),
                        label = { Text("$d days") },
                    )
                }
            }

            // ----- Overview -----
            Group("Your usage", "Counted on this device only")
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Tile(duration(sum.seconds), "In the app")
                    Tile("${sum.sessions}", if (sum.sessions == 1) "Visit" else "Visits")
                    Tile("${sum.views["repo"] ?: 0}", "Repos opened")
                    Tile("${sum.writes}", "Changes made")
                }
            }
            Streaks(snap)

            Card {
                val active = days.count { it.second.active }
                val perDay = sum.seconds / n
                val best = days.maxByOrNull { it.second.seconds }
                CardTitle("Time in the app", "${duration(perDay)} a day on average")
                BarChart(
                    values = days.map { it.second.seconds / 60f },
                    labels = days.map { shortDay(it.first, n) },
                    describe = { i -> "${longDay(days[i].first)} · ${duration(days[i].second.seconds)}" },
                )
                if (best != null && best.second.seconds > 0) {
                    Caption("Busiest day: ${longDay(best.first)}, ${duration(best.second.seconds)}. Active $active of $n days.")
                }
            }

            Card {
                CardTitle("Activity", "Last 16 weeks")
                Heatmap(heat)
            }

            Card {
                CardTitle("What you look at", "Screens opened in the last $n days")
                val rows = VIEW_LABELS.map { (k, label) -> label to (sum.views[k] ?: 0) }.sortedByDescending { it.second }
                val max = rows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                if (rows.all { it.second == 0 }) Caption("Nothing yet. Open a repository and it will show up here.")
                else rows.forEach { (label, count) -> BarRow(label, count, max) }
            }

            Card {
                CardTitle("Most opened repositories", "All time")
                if (snap.repos.isEmpty()) {
                    Caption("Repositories you open will be ranked here.")
                } else {
                    val top = snap.repos.take(5)
                    top.forEachIndexed { i, (name, count) ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                val (o, r) = name.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                                actions.repo(o, r)
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("$count×", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // ----- GitHub API -----
            Group("GitHub API", "What your usage costs GitHub quota")
            QuotaCard(rate, onRefresh = vm::loadRate)

            Card {
                CardTitle("Requests per hour", "Last 24 hours · ${snap.hourly.sum()} total")
                LineChart(snap.hourly)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Caption("24h ago"); Caption("12h"); Caption("Now")
                }
                val checks = watchChecks.count { it > System.currentTimeMillis() - 3_600_000L }
                if (checks > 0) {
                    Caption("Run watching made $checks check${if (checks == 1) "" else "s"} in the last hour. Checks that find nothing new don’t use your quota.")
                }
            }

            Card {
                val cost = sum.requests
                val free = sum.saved
                val hit = if (cost + free > 0) free * 100 / (cost + free) else 0
                CardTitle("How the app talks to GitHub", "Last $n days")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Tile("$cost", "Quota used")
                    Tile("$hit%", "Served free")
                    Tile("${sum.errors}", "Errors")
                    Tile(if (cost > 0) "${sum.latencyMs / cost} ms" else "–", "Avg. speed")
                }
                Spacer(Modifier.height(4.dp))
                Caption("“Served free” means the answer came from the on-device cache or GitHub said nothing changed, so it cost no quota. Data downloaded ≈ ${formatSize(sum.bytes)}.")
            }

            Card {
                CardTitle("Requests by area", "Last $n days")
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

            // ----- Device -----
            Group("On this device", null)
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Tile(formatSize(cacheBytes), "Cached responses")
                    Tile(sinceLabel(snap.firstUse), "Counting since")
                }
                Spacer(Modifier.height(4.dp))
                Caption("Statistics never leave your phone. GitPlay has no analytics.")
                TextButton(onClick = { confirmReset = true }) { Text("Reset statistics") }
            }
        }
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

private val VIEW_LABELS = listOf(
    "repo" to "Repositories", "file" to "Files", "thread" to "Issues & PRs", "commit" to "Commits",
    "run" to "Workflow runs", "user" to "Profiles", "gist" to "Gists",
)

// ---------- Streaks ----------

@Composable
private fun Streaks(snap: StatsSnapshot) {
    val all = remember(snap) { snap.lastDays(120).reversed() } // today first
    val current = remember(all) {
        val skipToday = if (all.firstOrNull()?.second?.active == true) 0 else 1
        all.drop(skipToday).takeWhile { it.second.active }.size
    }
    val longest = remember(all) {
        var best = 0; var run = 0
        all.forEach { if (it.second.active) { run++; if (run > best) best = run } else run = 0 }
        best
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Pill("Current streak", if (current == 1) "1 day" else "$current days", Modifier.weight(1f))
        Pill("Longest streak", if (longest == 1) "1 day" else "$longest days", Modifier.weight(1f))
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
private fun Heatmap(days: List<Pair<LocalDate, DayStats>>) {
    if (days.isEmpty()) return
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val start = days.first().first
    val offset = start.dayOfWeek.value - 1 // Monday first
    val cols = (offset + days.size + 6) / 7
    val max = (days.maxOfOrNull { it.second.seconds } ?: 0L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().aspectRatio(cols / 7f)) {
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
private fun Card(content: @Composable () -> Unit) {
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
private fun Caption(text: String) {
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

private fun duration(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m"
    else -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
}

private fun shortDay(d: LocalDate, span: Int): String =
    if (span <= 7) d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    else d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

private fun longDay(d: LocalDate): String =
    if (d == LocalDate.now()) "Today" else d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

private fun sinceLabel(epoch: Long): String =
    java.time.Instant.ofEpochMilli(epoch).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
