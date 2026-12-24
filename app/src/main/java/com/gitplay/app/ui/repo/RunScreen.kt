@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhJob
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.data.model.GhStep
import com.gitplay.app.notify.FailedJob
import com.gitplay.app.notify.failedJobs
import com.gitplay.app.notify.formatDuration
import com.gitplay.app.notify.isFinished
import com.gitplay.app.notify.line
import com.gitplay.app.notify.runDurationMillis
import com.gitplay.app.notify.stepDurationMillis
import com.gitplay.app.notify.workflowLabel
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.RunViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.StatusPill
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.notify.WatchController
import com.gitplay.app.ui.theme.StatusColors
import kotlinx.coroutines.delay

private val FAILED_CONCLUSIONS = setOf("failure", "timed_out", "startup_failure")

/**
 * One workflow run: what happened, which job failed and at which step.
 * This is where a failure notification lands.
 */
@Composable
fun RunScreen(vm: RunViewModel, watch: WatchController, actions: Actions) {
    val runState by vm.run.collectAsStateWithLifecycle()
    val jobsState by vm.jobs.collectAsStateWithLifecycle()
    val artifacts by vm.artifacts.collectAsStateWithLifecycle()
    val watched by watch.prefs.watchedRuns.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val run = (runState as? UiState.Success)?.data
    val webUrl = run?.htmlUrl?.ifBlank { null } ?: "https://github.com/${vm.owner}/${vm.name}/actions/runs/${vm.runId}"
    val running = run != null && !run.isFinished
    val busy by vm.busy.collectAsStateWithLifecycle()
    val canWrite by vm.canWrite.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete this run?") },
            text = { Text("Its logs and artifacts are deleted too. This can’t be undone.") },
            confirmButton = {
                TextButton(onClick = { askDelete = false; vm.delete(onDone = actions.back) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val isWatched = watched.any { it.runId == vm.runId }

    // While the run is in progress and the screen is showing, look again every few seconds (unchanged answers are free).
    LaunchedEffect(running) {
        if (running) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(4_000)
                    vm.refreshQuietly()
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                title = run?.let { workflowLabel(it) } ?: "Workflow run",
                subtitle = "${vm.owner}/${vm.name}",
                onBack = actions.back,
                actions = {
                    if (running && run != null) {
                        IconButton(onClick = { watch.toggleRun(vm.owner, vm.name, run) }) {
                            Icon(
                                painterResource(if (isWatched) Ic.BellFilled else Ic.BellOutline),
                                contentDescription = if (isWatched) "Stop watching" else "Watch this run",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(onClick = { uriHandler.openUri(webUrl) }) { Icon(painterResource(Ic.OpenNew), "Open on GitHub") }
                    if (run != null && canWrite) {
                        IconButton(onClick = { menu = true }, enabled = !busy) { Icon(Icons.Default.MoreVert, "Run actions") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (running) {
                                DropdownMenuItem(text = { Text("Cancel run") }, onClick = { menu = false; vm.cancel() })
                            } else {
                                DropdownMenuItem(text = { Text("Re-run all jobs") }, onClick = { menu = false; vm.rerun(false) })
                                if (run.conclusion in FAILED_CONCLUSIONS) {
                                    DropdownMenuItem(text = { Text("Re-run failed jobs") }, onClick = { menu = false; vm.rerun(true) })
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete run", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; askDelete = true },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (val s = runState) {
            UiState.Loading -> LoadingState(Modifier.padding(padding), label = "Opening run…")
            is UiState.Error -> MessageState(
                icon = rememberVectorPainter(Icons.Default.Warning),
                title = "Couldn’t load this run",
                message = s.message,
                modifier = Modifier.padding(padding),
                actionLabel = "Open on GitHub",
                onAction = { uriHandler.openUri(webUrl) },
                tint = MaterialTheme.colorScheme.error,
            )
            is UiState.Success -> {
                val failures = (jobsState as? UiState.Success)?.data?.let(::failedJobs).orEmpty()
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                ) {
                    item(key = "header") { RunHeader(s.data, failures) }
                    if (artifacts.isNotEmpty() || s.data.isFinished) {
                        item(key = "artifacts") {
                            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                Text("Artifacts", style = MaterialTheme.typography.titleMedium)
                                if (artifacts.isEmpty()) {
                                    Text(
                                        "This run saved no files. To keep an APK, add an actions/upload-artifact step to the workflow.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                artifacts.forEach { ArtifactRow(vm.owner, vm.name, it) }
                            }
                        }
                    }
                    item(key = "jobs-title") {
                        Text("Jobs", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                    }
                    when (val j = jobsState) {
                        UiState.Loading -> item(key = "jobs-loading") {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            }
                        }
                        is UiState.Error -> item(key = "jobs-error") {
                            // Jobs can be unavailable (expired, no access): GitHub's own page is the fallback.
                            MessageState(
                                icon = rememberVectorPainter(Icons.Default.Warning),
                                title = "Couldn’t load the jobs",
                                message = j.message,
                                actionLabel = "Open on GitHub",
                                onAction = { uriHandler.openUri(webUrl) },
                                tint = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = vm::load, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
                        }
                        is UiState.Success -> {
                            if (j.data.isEmpty()) {
                                item(key = "jobs-empty") {
                                    Text(
                                        "No jobs yet. They appear once GitHub starts the run.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 12.dp),
                                    )
                                }
                            } else {
                                val ordered = j.data.sortedBy { job ->
                                    when {
                                        job.conclusion in FAILED_CONCLUSIONS -> 0
                                        job.status == "in_progress" -> 1
                                        else -> 2
                                    }
                                }
                                items(ordered.size, key = { ordered[it].id }) { JobBlock(ordered[it]) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunHeader(run: GhRun, failures: List<FailedJob>) {
    val color = runColor(run)
    Column(Modifier.fillMaxWidth().rowRule().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            run.displayTitle?.takeIf { it.isNotBlank() } ?: run.name.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusPill(runLabel(run), color, Ic.Play)
            val took = if (run.isFinished) runDurationMillis(run)?.let { "Took ${formatDuration(it)}" } else null
            val started = if (!run.isFinished) relativeTime(run.runStartedAt ?: run.createdAt).ifBlank { null }?.let { "Started $it" } else null
            (took ?: started)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            listOfNotNull(
                run.headBranch,
                run.event.ifBlank { null },
                run.actor?.login?.let { "by $it" },
                if (run.runAttempt > 1) "attempt ${run.runAttempt}" else null,
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (failures.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                failures.forEach {
                    Text(
                        "Failed: ${it.line()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusColors.Closed,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun JobBlock(job: GhJob) {
    val failed = job.conclusion in FAILED_CONCLUSIONS
    var expanded by rememberSaveable(job.id) { mutableStateOf(failed || job.status == "in_progress") }
    Column(Modifier.fillMaxWidth().rowRule()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .heightIn(min = 56.dp)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StateGlyph(job.status, job.conclusion, 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(job.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    stateText(job.status, job.conclusion, stepDurationMillis(job.startedAt, job.completedAt)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (failed) StatusColors.Closed else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (job.steps.isNotEmpty()) {
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide steps" else "Show steps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (expanded && job.steps.isNotEmpty()) {
            Column(Modifier.padding(start = 34.dp, bottom = 10.dp)) { job.steps.forEach { StepRow(it) } }
        }
    }
}

@Composable
private fun StepRow(step: GhStep) {
    val failed = step.conclusion in FAILED_CONCLUSIONS
    Row(
        Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StateGlyph(step.status, step.conclusion, 16.dp)
        Text(
            step.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                failed -> StatusColors.Closed
                step.conclusion == "skipped" -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
            fontWeight = if (failed) FontWeight.SemiBold else FontWeight.Normal,
        )
        stepDurationMillis(step.startedAt, step.completedAt)?.takeIf { it >= 1000 }?.let {
            Text(formatDuration(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A small status mark: ✓ passed, ✕ failed, spinner running, ring queued, dot skipped or cancelled. */
@Composable
private fun StateGlyph(status: String?, conclusion: String?, size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when {
            status == "in_progress" ->
                CircularProgressIndicator(Modifier.size(size - 4.dp), strokeWidth = 2.dp, color = StatusColors.Pending)
            status != "completed" ->
                Box(Modifier.size(size - 8.dp).border(2.dp, StatusColors.Pending, CircleShape))
            conclusion == "success" ->
                Icon(Icons.Default.Check, "Passed", Modifier.size(size), tint = StatusColors.Open)
            conclusion in FAILED_CONCLUSIONS ->
                Icon(Icons.Default.Close, "Failed", Modifier.size(size), tint = StatusColors.Closed)
            else ->
                Box(Modifier.size(size - 10.dp).background(StatusColors.Draft, CircleShape))
        }
    }
}

private fun stateText(status: String?, conclusion: String?, durationMillis: Long?): String {
    val label = when {
        status == "in_progress" -> "Running"
        status != "completed" -> "Queued"
        conclusion == "success" -> "Passed"
        conclusion == "failure" -> "Failed"
        conclusion == "timed_out" -> "Timed out"
        conclusion == "startup_failure" -> "Failed to start"
        conclusion == "cancelled" -> "Cancelled"
        conclusion == "skipped" -> "Skipped"
        else -> (conclusion ?: "Done").replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
    return if (durationMillis != null && durationMillis >= 1000) "$label · ${formatDuration(durationMillis)}" else label
}
