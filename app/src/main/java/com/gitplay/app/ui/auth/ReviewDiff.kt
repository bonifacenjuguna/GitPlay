@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.HostAnchor
import com.gitplay.app.data.HostCheck
import com.gitplay.app.data.HostRepo
import com.gitplay.app.data.HostReview
import com.gitplay.app.data.HostRun
import com.gitplay.app.data.ReviewHost
import com.gitplay.app.ui.code.PatchKind
import com.gitplay.app.ui.code.PatchLine
import com.gitplay.app.ui.code.parsePatch
import com.gitplay.app.ui.components.DiffLines
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatusPill
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.ui.theme.StatusColors
import kotlin.coroutines.cancellation.CancellationException

/** Runs a change and shows its result in the snackbar, the same as the rest of the host screens. */
internal typealias ReviewRun = (suspend () -> String) -> Unit

private const val FIRST_LINES = 300

/** One file of a merge or pull request diff, with its lines parsed. [oldPath] differs from [path] on a renamed file. */
internal class FileDiff(val path: String, val oldPath: String, val lines: List<PatchLine>) {
    val added = lines.count { it.kind == PatchKind.ADD }
    val removed = lines.count { it.kind == PatchKind.DEL }
}

private val headerStarts = listOf("index ", "--- ", "+++ ", "new file", "deleted file", "similarity", "rename ", "old mode", "new mode", "Binary files")

/**
 * Splits a unified diff into its files. Every platform's diff arrives with "diff --git a/old b/new" headers (the Azure DevOps
 * one is built with them), and the lines between a header and its first hunk are dropped.
 */
internal fun splitFiles(diff: String): List<FileDiff> {
    val files = mutableListOf<FileDiff>()
    var path = ""
    var oldPath = ""
    var body = StringBuilder()
    var open = false
    var inHunks = false
    fun flush() {
        if (open) files += FileDiff(path, oldPath, parsePatch(body.toString().trimEnd('\n')))
        body = StringBuilder()
    }
    for (line in diff.lineSequence()) {
        when {
            line.startsWith("diff --git ") -> {
                flush()
                open = true
                inHunks = false
                val rest = line.removePrefix("diff --git ")
                path = rest.substringAfter(" b/", rest).trim()
                oldPath = rest.removePrefix("a/").substringBefore(" b/").trim()
            }
            !open -> Unit
            line.startsWith("@@") -> { inHunks = true; body.append(line).append('\n') }
            !inHunks && headerStarts.any { line.startsWith(it) } -> Unit
            else -> body.append(line).append('\n')
        }
    }
    flush()
    return files
}

private fun anchorOf(f: FileDiff, l: PatchLine) = when (l.kind) {
    PatchKind.DEL -> HostAnchor(f.path, l.oldNo, true, f.oldPath)
    PatchKind.CONTEXT -> HostAnchor(f.path, l.newNo, false, f.oldPath, l.oldNo)
    else -> HostAnchor(f.path, l.newNo, false, f.oldPath)
}

private fun owns(f: FileDiff, a: HostAnchor) = a.path == f.path || a.path == f.oldPath

private fun threadsAt(f: FileDiff, l: PatchLine, all: List<HostReview>): List<HostReview> {
    if (l.kind == PatchKind.HUNK || l.kind == PatchKind.NOTE) return emptyList()
    return all.filter { r ->
        val a = r.anchor ?: return@filter false
        owns(f, a) && if (l.kind == PatchKind.DEL) a.old && a.line == l.oldNo else !a.old && a.line == l.newNo
    }
}

/**
 * The changes of a merge or pull request with review on top: tap a line to comment on it, threads sit under the line they
 * belong to, and each can be replied to, resolved and reopened. [loadDiff] is the platform's own diff call.
 */
@Composable
internal fun ReviewDiffScreen(host: ReviewHost, repo: HostRepo, number: String, loadDiff: suspend () -> String, run: ReviewRun) {
    var tries by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf<Result<List<FileDiff>>?>(null) }
    var reviews by remember { mutableStateOf<List<HostReview>>(emptyList()) }
    var composing by remember { mutableStateOf<Pair<FileDiff, PatchLine>?>(null) }
    LaunchedEffect(tries) {
        files = try { Result.success(splitFiles(loadDiff())) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    // A failure here only hides the threads; the diff itself still shows.
    LaunchedEffect(tries, version) {
        try { reviews = host.reviews(repo, number) } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    val result = files
    GitPullToRefresh(result == null, { files = null; tries++ }, Modifier.fillMaxSize()) {
        when {
            result == null -> SkeletonList()
            result.isFailure -> ErrorState(result.exceptionOrNull()?.message ?: "Couldn't load the changes.", { files = null; tries++ }, Modifier.align(Alignment.Center))
            result.getOrThrow().isEmpty() -> MessageState(painterResource(Ic.Code), "No changes", "There are no file changes to show.", Modifier.align(Alignment.Center))
            else -> {
                val list = result.getOrThrow()
                val open = reviews.count { it.anchor != null && it.resolvable && !it.resolved }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(
                            buildString {
                                append("${list.size} file${if (list.size == 1) "" else "s"} changed")
                                if (open > 0) append(" · $open open thread${if (open == 1) "" else "s"}")
                            },
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("Tap a line to comment on it.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                    }
                    items(list) { f -> FileReview(f, reviews, host, repo, number, run, { version++ }) { l -> composing = f to l } }
                }
            }
        }
    }
    composing?.let { (f, l) ->
        LineCommentSheet(f, l, { composing = null }) { text ->
            run { host.commentOnLine(repo, number, anchorOf(f, l), text); composing = null; version++; "Comment added" }
        }
    }
}

@Composable
private fun FileReview(
    f: FileDiff, reviews: List<HostReview>, host: ReviewHost, repo: HostRepo, number: String, run: ReviewRun,
    changed: () -> Unit, onLine: (PatchLine) -> Unit,
) {
    val mine = remember(reviews, f) { reviews.filter { r -> r.anchor?.let { owns(f, it) } == true } }
    var expanded by remember(f.path) { mutableStateOf(mine.isNotEmpty()) }
    var showAll by remember(f.path) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLow, border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f))) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(f.path.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val folder = f.path.substringBeforeLast('/', "")
                    if (folder.isNotEmpty()) Text(folder, style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (mine.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(painterResource(Ic.Chat), null, Modifier.size(14.dp), tint = scheme.primary)
                    Text("${mine.size}", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
                if (f.added > 0) Text("+${f.added}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                if (f.removed > 0) Text("\u2212${f.removed}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
            }
            if (expanded) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                if (f.lines.isEmpty()) Text("No preview available. The file is binary, renamed without edits, or too large to diff.", Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                val shown = if (showAll || f.lines.size <= FIRST_LINES) f.lines else f.lines.take(FIRST_LINES)
                // Cut the lines after each one that has a thread, so the thread sits right under it.
                val segments = remember(shown, mine) {
                    val out = ArrayList<Pair<List<PatchLine>, List<HostReview>>>()
                    var chunk = ArrayList<PatchLine>()
                    shown.forEach { l ->
                        chunk.add(l)
                        val here = threadsAt(f, l, mine)
                        if (here.isNotEmpty()) { out.add(chunk to here); chunk = ArrayList() }
                    }
                    if (chunk.isNotEmpty()) out.add(chunk to emptyList())
                    out
                }
                segments.forEach { (lines, threads) ->
                    DiffLines(lines, f.lines, f.path, onLineClick = onLine)
                    threads.forEach { r -> ThreadCard(r, host, repo, number, run, changed) }
                }
                val placed = segments.flatMap { it.second }.map { it.id }.toSet()
                if (!showAll && f.lines.size > FIRST_LINES) {
                    Text("Show ${f.lines.size - FIRST_LINES} more lines", Modifier.fillMaxWidth().clickable { showAll = true }.padding(14.dp), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
                // Threads whose line is no longer in the diff (the code moved on) stay reachable here.
                val loose = mine.filter { r -> r.id !in placed && f.lines.none { threadsAt(f, it, listOf(r)).isNotEmpty() } }
                if (loose.isNotEmpty()) {
                    Text("On lines that changed since", Modifier.padding(start = 12.dp, top = 10.dp), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    loose.forEach { r -> ThreadCard(r, host, repo, number, run, changed) }
                }
            }
        }
    }
}

/** A review thread: its messages, a reply box, and resolve or reopen. A resolved thread folds down to one line. */
@Composable
internal fun ThreadCard(r: HostReview, host: ReviewHost, repo: HostRepo, number: String, run: ReviewRun, changed: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var open by remember(r.id, r.resolved) { mutableStateOf(!r.resolved) }
    var replying by remember(r.id) { mutableStateOf(false) }
    var draft by remember(r.id) { mutableStateOf("") }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), shape = RoundedCornerShape(14.dp), color = scheme.surface, border = BorderStroke(1.dp, scheme.outlineVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.resolved) Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill("Resolved", StatusColors.Merged, Ic.CheckCircle)
                Text("${r.comments.size} comment${if (r.comments.size == 1) "" else "s"}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Text(if (open) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
            }
            if (open) {
                r.comments.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.author, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (c.date.isNotBlank()) Mono(c.date)
                    }
                    MarkdownText(c.body)
                }
                if (replying) {
                    OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), label = { Text("Reply") }, minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = draft.isNotBlank(), onClick = { val text = draft.trim(); run { host.reply(repo, number, r.id, text); draft = ""; replying = false; changed(); "Reply sent" } }) { Text("Send") }
                        TextButton(onClick = { replying = false }) { Text("Cancel") }
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { replying = true }) { Text("Reply") }
                    if (r.resolvable) TextButton(onClick = { run { host.setResolved(repo, number, r.id, !r.resolved); changed(); if (r.resolved) "Thread reopened" else "Thread resolved" } }) {
                        Text(if (r.resolved) "Unresolve" else "Resolve")
                    }
                }
            }
        }
    }
}

@Composable
private fun LineCommentSheet(f: FileDiff, l: PatchLine, dismiss: () -> Unit, send: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val number = if (l.kind == PatchKind.DEL) l.oldNo else l.newNo
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = ScreenPadding).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Comment on line $number", style = MaterialTheme.typography.titleMedium)
            Mono("${f.path}${if (l.kind == PatchKind.DEL) " · removed line" else ""}")
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(l.text.ifBlank { " " }, Modifier.fillMaxWidth().padding(10.dp), style = MaterialTheme.typography.bodySmall, fontFamily = MonoFont, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), label = { Text("Comment") }, minLines = 3)
            Button(enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = { send(text.trim()) }) { Text("Comment") }
        }
    }
}

private fun checkRun(c: HostCheck) = HostRun(c.name, c.status.lowercase(), c.detail, "", c.name)

/**
 * Pipeline jobs, build policies and statuses of a merge or pull request, with the overall result first. Each row opens its
 * page in the browser when it has one.
 */
@Composable
internal fun ChecksList(host: ReviewHost, repo: HostRepo, number: String, openUrl: (String) -> Unit, state: (HostRun) -> com.gitplay.app.ui.components.ThreadStatus) {
    var tries by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Result<List<HostCheck>>?>(null) }
    LaunchedEffect(tries) {
        result = try { Result.success(host.checks(repo, number)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val r = result
    GitPullToRefresh(r == null, { result = null; tries++ }, Modifier.fillMaxSize()) {
        when {
            r == null -> SkeletonList()
            r.isFailure -> ErrorState(r.exceptionOrNull()?.message ?: "Couldn't load the checks.", { result = null; tries++ }, Modifier.align(Alignment.Center))
            r.getOrThrow().isEmpty() -> MessageState(painterResource(Ic.Play), "No checks", "No pipeline, build policy or status has reported on this yet.", Modifier.align(Alignment.Center))
            else -> {
                val list = r.getOrThrow()
                val failed = list.count { "fail" in it.status.lowercase() || "error" in it.status.lowercase() }
                val running = list.count { checkRun(it).running }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp)) {
                    item {
                        Text(
                            when {
                                failed > 0 -> "$failed of ${list.size} failing"
                                running > 0 -> "$running of ${list.size} still running"
                                else -> "All ${list.size} passing"
                            },
                            Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium,
                            color = if (failed > 0) StatusColors.Closed else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    items(list) { c ->
                        val s = state(checkRun(c))
                        Column(Modifier.fillMaxWidth().then(if (c.url.startsWith("http")) Modifier.clickable { openUrl(c.url) } else Modifier).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(s.label, s.color, s.icon)
                                if (c.detail.isNotBlank()) Mono(c.detail, Modifier.weight(1f, fill = false))
                            }
                            Text(c.name.ifBlank { "Check" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    item { Spacer(Modifier.size(12.dp)) }
                }
            }
        }
    }
}
