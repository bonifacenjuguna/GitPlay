package com.gitplay.app.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.locate
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhCodeItem
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.CodePanel
import com.gitplay.app.ui.code.codeTextStyle
import com.gitplay.app.ui.code.highlightCode
import com.gitplay.app.ui.code.rememberCodeColors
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
            val code = rememberCodeColors()
            val lang = remember(hit.name) { CodeLangs.of(hit.name) }
            val style = remember(code) { codeTextStyle(12f, code.text) }
            val numberStyle = remember(code) { codeTextStyle(12f, code.lineNumber).copy(textAlign = TextAlign.End) }
            CodePanel(Modifier.fillMaxWidth(), code) {
                if (lines.isEmpty()) {
                    Text(
                        highlightCode(fallback, lang, code), style = style,
                        maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(10.dp),
                    )
                } else {
                    val shownLines = lines.take(if (expanded) MAX_LINES else PREVIEW_LINES)
                    shownLines.forEachIndexed { i, line ->
                        // Start a little before the match so it is visible on a narrow screen.
                        val from = (line.text.indexOf(needle, ignoreCase = true) - 16).coerceAtLeast(0)
                        val shown = (if (from > 0) "…" + line.text.substring(from) else line.text.trimStart()).take(200)
                        val coloured = highlightCode(shown, lang, code)
                        val withMatch = buildAnnotatedString {
                            append(coloured)
                            var at = shown.indexOf(needle, ignoreCase = true)
                            while (at >= 0) {
                                addStyle(SpanStyle(background = code.match), at, at + needle.length)
                                at = shown.indexOf(needle, at + needle.length, ignoreCase = true)
                            }
                        }
                        if (i > 0) HorizontalDivider(color = code.border.copy(alpha = 0.5f))
                        Row(Modifier.fillMaxWidth().clickable { onOpen(line.number, needle) }) {
                            Text(
                                line.number.toString(), style = numberStyle,
                                modifier = Modifier.width(48.dp).background(code.gutter).padding(vertical = 7.dp, horizontal = 8.dp),
                            )
                            Text(
                                withMatch, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 7.dp),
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
