package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.locate
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhCodeItem
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.rowRule
import com.gitplay.app.ui.theme.MonoFont

private const val PREVIEW_LINES = 3
private const val MAX_LINES = 30

/** One file in the code results, with its matching lines. Tap a line to open the file right there. */
@Composable
fun CodeHit(hit: GhCodeItem, query: String, source: FileResult?, loading: Boolean, onOpen: (line: Int, needle: String) -> Unit) {
    val found = remember(source, query) { source?.text?.let { locate(it, query) } }
    val needle = found?.first.orEmpty()
    val lines = found?.second.orEmpty()
    var expanded by remember(query) { mutableStateOf(false) }
    val matchBg = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)

    Column(
        Modifier.fillMaxWidth().rowRule().padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(lines.firstOrNull()?.number ?: 0, needle) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FileTypeIcon(hit.name, isDir = false, size = 20.dp)
            Column(Modifier.weight(1f)) {
                Text(hit.name, style = MaterialTheme.typography.titleSmall)
                Mono(hit.path)
            }
            if (lines.isNotEmpty()) {
                Text(
                    "${lines.size}${if (source?.truncated == true) "+" else ""} ${if (lines.size == 1) "line" else "lines"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val fallback = hit.textMatches.firstOrNull()?.fragment?.trim().orEmpty()
        if (lines.isNotEmpty() || fallback.isNotEmpty()) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                if (lines.isEmpty()) {
                    Text(
                        fallback, style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont,
                        maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(10.dp),
                    )
                } else Column(Modifier.padding(vertical = 4.dp)) {
                    lines.take(if (expanded) MAX_LINES else PREVIEW_LINES).forEach { line ->
                        // Start a little before the match so it is visible on a narrow screen.
                        val from = (line.text.indexOf(needle, ignoreCase = true) - 16).coerceAtLeast(0)
                        val shown = (if (from > 0) "…" + line.text.substring(from) else line.text.trimStart()).take(200)
                        Row(Modifier.fillMaxWidth().clickable { onOpen(line.number, needle) }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                line.number.toString(), style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 44.dp),
                            )
                            Text(
                                buildAnnotatedString {
                                    append(shown)
                                    var at = shown.indexOf(needle, ignoreCase = true)
                                    while (at >= 0) {
                                        addStyle(SpanStyle(background = matchBg), at, at + needle.length)
                                        at = shown.indexOf(needle, at + needle.length, ignoreCase = true)
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (source?.truncated == true && lines.isEmpty()) {
            Text(
                "The match is past the part of this large file that GitPlay can show.",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (lines.size > PREVIEW_LINES) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Show less" else "Show ${minOf(lines.size, MAX_LINES) - PREVIEW_LINES} more")
            }
        }
    }
}
