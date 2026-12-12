@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.settings

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.CheckFrequency
import com.gitplay.app.data.RepoScope
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.notify.RunNotifier
import com.gitplay.app.notify.RunWatcher
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.notify.openSystemNotificationSettings
import com.gitplay.app.ui.notify.rememberNotificationGate
import com.gitplay.app.ui.theme.StatusColors
import java.util.Calendar

/**
 * Everything about workflow notifications in one place: what is being watched, what is worth a ping,
 * when to stay quiet, how often to look, and a shortcut to Android's own per-channel sound settings.
 */
@Composable
fun NotificationSettingsScreen(prefs: UserPrefs, onBack: () -> Unit, actions: Actions) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val gate = rememberNotificationGate(prefs)
    gate.Dialogs()

    val master by prefs.notificationsEnabled.collectAsStateWithLifecycle()
    val watched by prefs.watchedRuns.collectAsStateWithLifecycle()
    val repos by prefs.notifyRepos.collectAsStateWithLifecycle()
    val scope by prefs.repoScope.collectAsStateWithLifecycle()
    val muted by prefs.mutedRepos.collectAsStateWithLifecycle()
    val filter by prefs.notifyFilter.collectAsStateWithLifecycle()
    val quiet by prefs.quietHours.collectAsStateWithLifecycle()
    val live by prefs.liveProgress.collectAsStateWithLifecycle()
    val frequency by prefs.checkFrequency.collectAsStateWithLifecycle()
    val recent by prefs.recentRuns.collectAsStateWithLifecycle()
    val markOnOpen by prefs.inboxMarkOnOpen.collectAsStateWithLifecycle()
    val markOnLeave by prefs.inboxMarkOnLeave.collectAsStateWithLifecycle()
    val groupByDay by prefs.inboxGroupByDay.collectAsStateWithLifecycle()
    val inboxMarks by prefs.inboxMarks.collectAsStateWithLifecycle()
    var blocked by remember { mutableStateOf(!RunNotifier.canPost(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { blocked = !RunNotifier.canPost(context) }
    var pickTime by remember { mutableStateOf<TimeField?>(null) }
    var testSent by remember { mutableStateOf<Boolean?>(null) }

    fun sync() = RunWatcher.sync(appContext)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Notifications", onBack, subtitle = "Workflow runs") },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            // Master switch
            SettingsGroup {
                row {
                    SwitchSetting(
                        "Workflow notifications",
                        if (master) "On" else "Off · the bell and repo switches have no effect",
                        master,
                        onChange = { on ->
                            if (on) gate.ensurePermission { prefs.setNotificationsEnabled(true); sync() }
                            else { prefs.setNotificationsEnabled(false); sync() }
                        },
                    )
                }
                if (blocked) {
                    row {
                        NavSetting(
                            "Android is blocking notifications",
                            subtitle = "Allow them for GitPlay in system settings",
                            external = true,
                            titleColor = MaterialTheme.colorScheme.error,
                        ) { openSystemNotificationSettings(context) }
                    }
                }
            }

            // What is being watched
            SettingsGroup("Watching now") {
                if (watched.isEmpty()) {
                    row { NoteRow("Nothing yet. Tap the bell on a queued or running workflow in a repository’s Actions tab.") }
                } else {
                    watched.forEach { w ->
                        row {
                            SettingRow(
                                title = w.label,
                                subtitle = listOfNotNull(
                                    w.fullName,
                                    w.branch,
                                    if (w.status == "in_progress") "Running" else "Queued",
                                    if (w.auto) "via repo switch" else null,
                                ).joinToString(" · "),
                                onClick = { actions.run(w.owner, w.repo, w.runId) },
                                trailing = {
                                    IconButton(onClick = { prefs.unwatch(w.runId); sync() }) {
                                        Icon(painterResource(Ic.BellFilled), "Stop watching ${w.label}", tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            SettingsGroup("Repositories") {
                if (repos.isEmpty()) {
                    row {
                        NoteRow("Switch on “Notify me for this repo” at the top of a repository’s Actions tab and every new run there is watched for you.")
                    }
                } else {
                    repos.keys.sorted().forEach { full ->
                        row {
                            SettingRow(
                                title = full,
                                subtitle = "Every new run",
                                onClick = { actions.repo(full.substringBefore('/'), full.substringAfter('/')) },
                                trailing = {
                                    IconButton(onClick = { prefs.setRepoNotify(full, false); sync() }) {
                                        Icon(Icons.Default.Close, "Stop notifying for $full")
                                    }
                                },
                            )
                        }
                    }
                }
            }

            SettingsGroup(
                "All repositories at once",
                footer = when (scope) {
                    RepoScope.OFF -> "Turn on to be told about runs in many repositories without switching each one on."
                    RepoScope.MINE -> "Every new run in repositories you own. Checked about every 15 minutes."
                    RepoScope.ALL -> "Every new run in repositories you can access, including organisations. Checked about every 15 minutes."
                } + if (scope != RepoScope.OFF) " Covers your 40 most recently updated repositories; forks and archived ones are skipped." else "",
            ) {
                row {
                    ChoiceBlock {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            RepoScope.entries.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = scope == option,
                                    onClick = {
                                        if (option == RepoScope.OFF) { prefs.setRepoScope(option); sync() }
                                        else gate.require { prefs.setRepoScope(option); sync() }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, RepoScope.entries.size),
                                    label = { Text(when (option) { RepoScope.OFF -> "Off"; RepoScope.MINE -> "My repos"; RepoScope.ALL -> "All" }, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
                if (scope != RepoScope.OFF) {
                    muted.sorted().forEach { full ->
                        row {
                            SettingRow(
                                title = full,
                                subtitle = "Muted",
                                trailing = { TextButton(onClick = { prefs.unmuteRepo(full); sync() }) { Text("Unmute") } },
                            )
                        }
                    }
                }
            }

            if (watched.isNotEmpty() || repos.isNotEmpty() || scope != RepoScope.OFF) {
                SettingsGroup {
                    row {
                        SettingRow(
                            title = "Stop all notifications for runs",
                            subtitle = "Clears watched runs, repository switches and this scope",
                            titleColor = MaterialTheme.colorScheme.error,
                            onClick = { prefs.stopAllWatching(); sync() },
                        )
                    }
                }
            }

            // Preferences
            SettingsGroup(
                "What’s worth a notification",
                footer = "For repositories you switched on. Runs you watch with the bell always notify you.",
            ) {
                row {
                    ChoiceBlock {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResultChip("Passed", filter.succeeded) { prefs.setNotifyFilter(filter.copy(succeeded = !filter.succeeded)) }
                            ResultChip("Failed", filter.failed) { prefs.setNotifyFilter(filter.copy(failed = !filter.failed)) }
                            ResultChip("Cancelled", filter.cancelled) { prefs.setNotifyFilter(filter.copy(cancelled = !filter.cancelled)) }
                        }
                    }
                }
                row {
                    SwitchSetting(
                        "Only runs I trigger",
                        "Skip runs started by teammates, bots and schedules",
                        filter.onlyMine,
                        onChange = { prefs.setNotifyFilter(filter.copy(onlyMine = it)) },
                    )
                }
            }

            SettingsGroup("While a run is going") {
                row {
                    SwitchSetting(
                        "Live progress notification",
                        "A quiet notification with “2 of 5 jobs done” until the run finishes",
                        live,
                        onChange = { prefs.setLiveProgress(it); sync() },
                    )
                }
            }

            SettingsGroup(
                "Inbox",
                footer = "Clearing only hides things in GitPlay. Nothing changes on GitHub, and an item that gets a new update shows up again.",
            ) {
                row {
                    SwitchSetting(
                        "Mark as read when opened",
                        "Opening a notification marks just that one",
                        markOnOpen,
                        onChange = prefs::setInboxMarkOnOpen,
                    )
                }
                row {
                    SwitchSetting(
                        "Mark all as read when I leave",
                        "Going back from the inbox clears every unread dot",
                        markOnLeave,
                        onChange = prefs::setInboxMarkOnLeave,
                    )
                }
                row {
                    SwitchSetting(
                        "Group by day",
                        "Today, Yesterday, This week and Earlier headings",
                        groupByDay,
                        onChange = prefs::setInboxGroupByDay,
                    )
                }
                row {
                    SettingRow(
                        title = "Mark everything as read",
                        titleColor = MaterialTheme.colorScheme.primary,
                        onClick = prefs::markInboxSeen,
                    )
                }
                if (inboxMarks.cleared.isNotEmpty()) {
                    row {
                        SettingRow(
                            title = "Bring back cleared notifications",
                            titleColor = MaterialTheme.colorScheme.primary,
                            onClick = prefs::restoreClearedInbox,
                        )
                    }
                }
            }

            SettingsGroup("Quiet hours") {
                row {
                    SwitchSetting(
                        "Silence notifications at set times",
                        "Finished runs still arrive, just without sound or vibration",
                        quiet.enabled,
                        onChange = { prefs.setQuietHours(quiet.copy(enabled = it)) },
                    )
                }
                if (quiet.enabled) {
                    row { NavSetting("From", value = formatMinute(context, quiet.startMinute)) { pickTime = TimeField.START } }
                    row { NavSetting("Until", value = formatMinute(context, quiet.endMinute)) { pickTime = TimeField.END } }
                }
            }

            SettingsGroup(
                "How often to check",
                footer = "GitPlay only checks while something you watch is unfinished. Longer gaps save battery and rate limit. " +
                    "Android may delay checks further when the phone is idle.",
            ) {
                row {
                    ChoiceBlock {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            CheckFrequency.entries.forEachIndexed { index, f ->
                                SegmentedButton(
                                    selected = frequency == f,
                                    onClick = { prefs.setCheckFrequency(f) },
                                    shape = SegmentedButtonDefaults.itemShape(index, CheckFrequency.entries.size),
                                    label = { Text(f.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
            }

            SettingsGroup("Sound & vibration") {
                row {
                    NavSetting("Failed runs", "Choose sound, vibration and lock-screen look in Android", external = true) {
                        openSystemNotificationSettings(context, RunNotifier.CH_FAILED)
                    }
                }
                row {
                    NavSetting("Finished runs", "Passed, cancelled and needs-approval runs", external = true) {
                        openSystemNotificationSettings(context, RunNotifier.CH_FINISHED)
                    }
                }
                row {
                    SettingRow(
                        title = "Send a test notification",
                        subtitle = when (testSent) {
                            true -> "Sent. Check your notification shade."
                            false -> "Android is blocking notifications"
                            null -> "See what a finished run looks like"
                        },
                        onClick = { gate.require { testSent = RunNotifier.postTest(context) } },
                    )
                }
            }

            if (recent.isNotEmpty()) {
                SettingsGroup("Recently notified") {
                    recent.forEach { r ->
                        row {
                            SettingRow(
                                title = r.label,
                                subtitle = listOfNotNull(
                                    "${r.owner}/${r.repo}",
                                    r.branch,
                                    DateUtils.getRelativeTimeSpanString(r.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                                ).joinToString(" · "),
                                onClick = { actions.run(r.owner, r.repo, r.runId) },
                                leading = { ResultMark(r.conclusion) },
                            )
                        }
                    }
                    row {
                        SettingRow(
                            title = "Clear list",
                            titleColor = MaterialTheme.colorScheme.primary,
                            onClick = prefs::clearRecentRuns,
                        )
                    }
                }
            }
        }
    }

    pickTime?.let { field ->
        TimeDialog(
            title = if (field == TimeField.START) "Quiet hours start" else "Quiet hours end",
            initialMinute = if (field == TimeField.START) quiet.startMinute else quiet.endMinute,
            onDismiss = { pickTime = null },
            onConfirm = { minute ->
                prefs.setQuietHours(if (field == TimeField.START) quiet.copy(startMinute = minute) else quiet.copy(endMinute = minute))
                pickTime = null
            },
        )
    }
}

private enum class TimeField { START, END }

@Composable
private fun ResultChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}

@Composable
private fun ResultMark(conclusion: String) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        when (conclusion) {
            "success" -> Icon(Icons.Default.Check, "Passed", Modifier.size(22.dp), tint = StatusColors.Open)
            "failure", "timed_out", "startup_failure" -> Icon(Icons.Default.Close, "Failed", Modifier.size(22.dp), tint = StatusColors.Closed)
            else -> Box(Modifier.size(10.dp).background(StatusColors.Draft, CircleShape))
        }
    }
}

@Composable
private fun TimeDialog(title: String, initialMinute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun formatMinute(context: Context, minuteOfDay: Int): String {
    val c = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        set(Calendar.MINUTE, minuteOfDay % 60)
    }
    return android.text.format.DateFormat.getTimeFormat(context).format(c.time)
}
