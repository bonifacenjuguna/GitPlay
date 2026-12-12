@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.stats

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.DayStats
import com.gitplay.app.data.StatsRange
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.Selection
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import java.time.LocalDate

/** The cards that can be switched off, by tab. */
internal enum class StatsCard(val label: String) {
    CODE("Your code"), USAGE("Usage summary"), STREAKS("Streaks"), INSIGHTS("Insights"),
    TIME("Time in the app"), HEATMAP("Activity map"), VIEWS("What you look at"),
    QUOTA("Quota and forecast"), HOURLY("Requests per hour"), TRAFFIC("How the app talks to GitHub"),
    AREAS("Requests by area"), DEVICE("On this device"),
}

/** Every repository opened in the range: search, sort, and hold to select. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RepoRanking(repos: List<Pair<String, Int>>, selection: Selection, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var byName by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val shown = repos.filter { it.first.contains(query.trim(), ignoreCase = true) }
        .let { list -> if (byName) list.sortedBy { it.first } else list.sortedByDescending { it.second } }
    val total = repos.sumOf { it.second }.coerceAtLeast(1)

    SearchField(query, { query = it }, "Search repositories")
    Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !byName, onClick = { byName = false }, label = { Text("Most opened") })
        FilterChip(selected = byName, onClick = { byName = true }, label = { Text("Name") })
    }
    if (shown.isEmpty()) {
        Column(Modifier.padding(horizontal = ScreenPadding)) {
            Caption(if (repos.isEmpty()) "No repositories opened in this range. Per-day counting starts with this version; All shows the older totals." else "Nothing matches.")
        }
        return
    }
    Card {
        shown.forEach { (name, count) ->
            Row(
                Modifier.fillMaxWidth().combinedClickable(
                    onClick = { if (selection.active) selection.toggle(name) else onOpen(name) },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (selection.active) selection.toggle(name) else selection.start(name)
                    },
                ).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selection.active) SelectMark(selection.has(name))
                Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${count * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$count×", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(44.dp))
            }
        }
    }
}

/** Everything counted on one day. */
@Composable
internal fun DaySheet(date: LocalDate, day: DayStats, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Text(longDay(date), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
            val top = day.repoViews.maxByOrNull { it.value }
            val rows = listOfNotNull(
                "Time in the app" to duration(day.seconds),
                "Visits" to "${day.sessions}",
                "Screens opened" to "${day.views.values.sum()}",
                "Changes made" to "${day.writes}",
                "Quota used" to plural(day.requests, "request"),
                "Served free" to "${day.saved}",
                "Errors" to "${day.errors}",
                "Downloaded" to formatSize(day.bytes),
                top?.let { "Top repository" to "${it.key} (${it.value}×)" },
            )
            SettingsGroup {
                rows.forEach { (label, value) -> row { SettingRow(title = label, subtitle = value) } }
            }
        }
    }
}

@Composable
internal fun StatsSettings(
    range: StatsRange,
    onRange: (StatsRange) -> Unit,
    hidden: Set<String>,
    onShown: (StatsCard, Boolean) -> Unit,
    paused: Boolean,
    onPaused: (Boolean) -> Unit,
    onExport: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Statistics settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
            SettingsGroup(title = "Range") {
                row {
                    ChoiceBlock {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatsRange.entries.forEach { r -> FilterChip(selected = r == range, onClick = { onRange(r) }, label = { Text(r.label) }) }
                        }
                    }
                }
            }
            SettingsGroup(title = "Counting", footer = "Kept on this phone only, for up to 400 days.") {
                row { SwitchSetting("Pause counting", "No time, screens or requests are recorded", paused, onChange = onPaused) }
                row { SettingRow(title = "Export as CSV", subtitle = "One line per day, saved where you choose", onClick = onExport) }
                row { SettingRow(title = "Reset statistics", titleColor = MaterialTheme.colorScheme.error, onClick = onReset) }
            }
            SettingsGroup(title = "Cards") {
                StatsCard.entries.forEach { c -> row { SwitchSetting(c.label, null, c.name !in hidden, onChange = { onShown(c, it) }) } }
            }
        }
    }
}
