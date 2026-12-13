package com.gitplay.app.ui.editor

import com.gitplay.app.ui.components.glass
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.navBarClearance
import com.gitplay.app.ui.downloads.Download
import com.gitplay.app.ui.downloads.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A starting point in Studio: what the file is called and what it begins with (see [starterFor]). */
private class Starter(val label: String, val file: String, val hint: String)

private val Starters = listOf(
    Starter("Note", "notes.txt", "Plain text"),
    Starter("Markdown", "README.md", "Headings, lists, links"),
    Starter("Web page", "index.html", "A page with the basics"),
    Starter("JSON", "data.json", "Structured data"),
    Starter("Script", "script.sh", "Shell, ready to run"),
    Starter("Python", "main.py", "A main() to start from"),
    Starter("Config", "config.yml", "YAML settings"),
)

/**
 * Studio: the editor's home, a tab inside Work next to Issues and Pull requests. Start a file from a template, or pick up
 * where you left off. Everything made here is saved in Downloads/GitPlay, so it also shows up in Downloads.
 */
@Composable
fun StudioPane(actions: Actions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var recent by remember { mutableStateOf<List<Download>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf<String?>(null) }

    // Coming back from the editor, the list shows what you just worked on.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    LaunchedEffect(refresh) {
        recent = withContext(Dispatchers.IO) { recentTextFiles(context, 12) }
        loaded = true
    }

    starting?.let { first ->
        NewFileDialog(initial = first, onDismiss = { starting = null }, onCreated = { uri -> starting = null; actions.textEditor(uri) })
    }

    // Create on the left, files on the right when there is room; one column on a phone.
    val create: LazyListScope.(Int) -> Unit = { columns ->
        item(key = "new") {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CreateTile("New file", "Saved on this phone", Ic.FilePlus, Modifier.weight(1f).fillMaxHeight()) { starting = "untitled.txt" }
                CreateTile("New project", "A GitHub repository", Ic.Add, Modifier.weight(1f).fillMaxHeight()) { actions.newRepo() }
            }
        }
        item(key = "startLabel") { SectionLabel("Templates") }
        items(Starters.chunked(columns), key = { it.first().file }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).glass(RoundedCornerShape(12.dp), tint = 0.5f)
                            .clickable(onClickLabel = "New ${s.label}") { starting = s.file }.heightIn(min = 52.dp).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FileTypeIcon(s.file, isDir = false, size = 24.dp)
                        Column {
                            Text(s.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(s.file, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    val files: LazyListScope.() -> Unit = {
        item(key = "recentLabel") { SectionLabel("Downloads/GitPlay") }
        if (loaded && recent.isEmpty()) {
            item(key = "empty") {
                Text(
                    "No files yet. Create one, or use “Open in Studio” on a repository file.",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
        items(recent, key = { it.uri }) { d ->
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable { actions.textEditor(d.uri) }.heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FileTypeIcon(d.name, isDir = false, size = 24.dp)
                    Text(d.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatSize(d.bytes), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                }
                HorizontalDivider(color = scheme.outlineVariant)
            }
        }
    }
    BoxWithConstraints(modifier) {
        val padding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 8.dp, bottom = navBarClearance())
        val gap = Arrangement.spacedBy(8.dp)
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.weight(1f), contentPadding = padding, verticalArrangement = gap) { create(2) }
                LazyColumn(Modifier.weight(1f), contentPadding = padding) { files() }
            }
        } else {
            val columns = if (maxWidth >= 300.dp) 2 else 1
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = gap) { create(columns); files() }
        }
    }
}

@Composable
private fun CreateTile(title: String, detail: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).glass(shape).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
    )
}

/** Text files in Downloads/GitPlay that still exist, most recently changed first. */
private fun recentTextFiles(context: Context, limit: Int): List<Download> =
    Downloads.list(context)
        .filter { isKnownText(it.name) }
        .filter { Downloads.exists(context, it) }
        .map { it to (Downloads.stamp(context, it).second.takeIf { t -> t > 0 } ?: it.at) }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }

/**
 * Asks for a name, creates the file with a starter for its type, and reports its Uri through [onCreated]. The dialog stays
 * up until the file exists; the caller closes it from [onCreated] or [onDismiss].
 */
@Composable
fun NewFileDialog(initial: String = "untitled.txt", onDismiss: () -> Unit, onCreated: (uri: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val names = remember { Downloads.list(context).map { it.name } }
    var busy by remember { mutableStateOf(false) }
    NameDialog(
        title = "New file",
        initial = initial,
        confirm = "Create",
        existing = names,
        ignore = null,
        onConfirm = { name ->
            if (!busy) scope.launch {
                busy = true
                val made = Downloads.createText(context, name, starterFor(name))
                if (made == null) {
                    Toast.makeText(context, "Couldn’t create the file.", Toast.LENGTH_SHORT).show()
                    onDismiss()
                } else {
                    onCreated(made.uri)
                }
            }
        },
        onDismiss = onDismiss,
    )
}

/**
 * Copies a repository file's text into Downloads/GitPlay and returns its Uri, ready for the editor. An existing file with the
 * same name is never overwritten: the copy gets "(copy)" in its name.
 */
suspend fun importForEditing(context: Context, name: String, text: String): String? {
    val taken = Downloads.list(context).map { it.name }
    val finalName = if (taken.any { it.equals(name, ignoreCase = true) }) copyName(name, taken) else name
    val ending = if (text.contains("\r\n")) LineEnding.CRLF else LineEnding.LF
    return Downloads.createText(context, finalName, normalizeNewlines(text), ending)?.uri
}
