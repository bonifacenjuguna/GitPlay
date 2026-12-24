package com.gitplay.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.gitplay.app.ui.code.CODE_CHAR_WIDTH_EM
import com.gitplay.app.ui.code.CodeColors
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.PatchKind
import com.gitplay.app.ui.code.PatchLine
import com.gitplay.app.ui.code.codeTextStyle
import com.gitplay.app.ui.code.highlightEachLine
import com.gitplay.app.ui.code.parsePatch
import com.gitplay.app.ui.code.rememberCodeColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.ui.theme.StatusColors

private const val INITIAL_LINES = 300

private fun statusColor(status: String): Color = when (status) {
    "added" -> StatusColors.Open
    "removed" -> StatusColors.Closed
    "renamed", "copied" -> StatusColors.Merged
    else -> Color(0xFF1B6BFF)
}

private fun statusLetter(status: String): String = when (status) {
    "added" -> "A"
    "removed" -> "D"
    "renamed" -> "R"
    "copied" -> "C"
    else -> "M"
}

/** One changed file: a collapsible header and, when expanded, its unified diff with coloured lines. */
@Composable
fun FileChangeCard(file: GhFileChange, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false, onOpenFull: (() -> Unit)? = null) {
    var expanded by remember(file.filename) { mutableStateOf(initiallyExpanded) }
    Surface(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        onClick = { expanded = !expanded },
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val color = statusColor(file.status)
                // File-type icon with a small status badge (A / M / D / R) in the corner, like VS Code's source control view.
                Box(Modifier.size(26.dp)) {
                    FileTypeIcon(file.filename, isDir = false, modifier = Modifier.align(Alignment.TopStart), size = 22.dp)
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(13.dp).clip(CircleShape).background(color),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(statusLetter(file.status), color = Color.White, fontSize = 8.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        file.filename.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val folder = file.filename.substringBeforeLast('/', "")
                    val sub = when {
                        file.previousFilename != null -> "from ${file.previousFilename}"
                        folder.isNotEmpty() -> folder
                        else -> null
                    }
                    if (sub != null) {
                        Text(
                            sub,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFont,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (file.additions > 0) Text("+${file.additions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                if (file.deletions > 0) Text("−${file.deletions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
                if (onOpenFull != null && !file.patch.isNullOrEmpty()) {
                    androidx.compose.material3.IconButton(onClick = onOpenFull, modifier = Modifier.size(32.dp)) {
                        androidx.compose.material3.Icon(
                            androidx.compose.ui.res.painterResource(Ic.Fullscreen), "Open full screen",
                            Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                DiffBody(file.patch, file.filename)
            }
        }
    }
}

/** The unified diff of one file with coloured lines and pinned line numbers. [initialLines] caps what is drawn until "Show more". */
@Composable
internal fun DiffBody(patch: String?, fileName: String, fontSize: Float = 12f, initialLines: Int = INITIAL_LINES) {
    val code = rememberCodeColors()
    if (patch.isNullOrEmpty()) {
        Text(
            "No preview available. The file is binary, renamed without edits, or too large for GitHub to diff.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
        )
        return
    }
    val lang = remember(fileName) { CodeLangs.of(fileName) }
    val parsed = remember(patch) { parsePatch(patch) }
    var showAll by remember(patch) { mutableStateOf(false) }
    val visible = if (showAll || parsed.size <= initialLines) parsed else parsed.take(initialLines)

    // Colour the code of every shown line (not the +/- marker), reading the lines as one document.
    val rows = remember(visible, lang, code) {
        val isCode = { l: PatchLine -> l.kind == PatchKind.ADD || l.kind == PatchKind.DEL || l.kind == PatchKind.CONTEXT }
        val coloured = highlightEachLine(visible.filter(isCode).map { it.text }, lang, code)
        var next = 0
        visible.map { l -> l to (if (isCode(l)) coloured[next++] else null) }
    }

    val style = remember(code, fontSize) { codeTextStyle(fontSize, code.text) }
    // Smaller digits on the same line height as the code, so every row stays one even band.
    val numberStyle = remember(code, fontSize) { codeTextStyle(fontSize, code.lineNumber).copy(fontSize = (fontSize - 1.5f).sp, textAlign = TextAlign.End) }
    val density = LocalDensity.current
    val digits = remember(parsed) { (parsed.maxOfOrNull { maxOf(it.oldNo, it.newNo) } ?: 0).toString().length.coerceAtLeast(2) }
    val numberWidth = with(density) { ((fontSize - 1.5f) * CODE_CHAR_WIDTH_EM).sp.toDp() } * digits + 12.dp
    val scroll = rememberScrollState()
    val wrap = com.gitplay.app.ui.code.rememberWrapLines()

    // Solid versions of the tinted gutters, so code scrolling underneath never shows through the pinned numbers.
    val addGutter = remember(code) { code.addGutter.compositeOver(code.gutter) }
    val delGutter = remember(code) { code.delGutter.compositeOver(code.gutter) }

    Column(Modifier.fillMaxWidth().background(code.bg)) {
        DiffBody(wrap, scroll) {
            rows.forEach { (line, text) ->
                DiffLineRow(line, text, code, style, numberStyle, numberWidth, scroll, addGutter, delGutter, wrap)
            }
        }
        if (!showAll && parsed.size > initialLines) {
            HorizontalDivider(color = code.border)
            Text(
                "Show ${parsed.size - initialLines} more lines",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().background(code.chrome).clickable { showAll = true }.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * A run of already-parsed diff lines, for code review. Tapping a code line calls [onLineClick]. [all] is every line of the
 * file, so the line-number gutter has the same width in each run of it.
 */
@Composable
internal fun DiffLines(lines: List<PatchLine>, all: List<PatchLine>, fileName: String, fontSize: Float = 12f, onLineClick: ((PatchLine) -> Unit)? = null) {
    val code = rememberCodeColors()
    val lang = remember(fileName) { CodeLangs.of(fileName) }
    val rows = remember(lines, lang, code) {
        val isCode = { l: PatchLine -> l.kind == PatchKind.ADD || l.kind == PatchKind.DEL || l.kind == PatchKind.CONTEXT }
        val coloured = highlightEachLine(lines.filter(isCode).map { it.text }, lang, code)
        var next = 0
        lines.map { l -> l to (if (isCode(l)) coloured[next++] else null) }
    }
    val style = remember(code, fontSize) { codeTextStyle(fontSize, code.text) }
    val numberStyle = remember(code, fontSize) { codeTextStyle(fontSize, code.lineNumber).copy(fontSize = (fontSize - 1.5f).sp, textAlign = TextAlign.End) }
    val density = LocalDensity.current
    val digits = remember(all) { (all.maxOfOrNull { maxOf(it.oldNo, it.newNo) } ?: 0).toString().length.coerceAtLeast(2) }
    val numberWidth = with(density) { ((fontSize - 1.5f) * CODE_CHAR_WIDTH_EM).sp.toDp() } * digits + 12.dp
    val scroll = rememberScrollState()
    val wrap = com.gitplay.app.ui.code.rememberWrapLines()
    val addGutter = remember(code) { code.addGutter.compositeOver(code.gutter) }
    val delGutter = remember(code) { code.delGutter.compositeOver(code.gutter) }
    Column(Modifier.fillMaxWidth().background(code.bg)) {
        DiffBody(wrap, scroll) {
            rows.forEach { (line, text) ->
                val tap = if (onLineClick != null && line.kind != PatchKind.HUNK && line.kind != PatchKind.NOTE) ({ onLineClick(line) }) else null
                DiffLineRow(line, text, code, style, numberStyle, numberWidth, scroll, addGutter, delGutter, wrap, tap)
            }
        }
    }
}

/** Wrapped lines fill the width; unwrapped ones share one sideways scroll. */
@Composable
private fun DiffBody(wrap: Boolean, scroll: androidx.compose.foundation.ScrollState, rows: @Composable () -> Unit) {
    if (wrap) {
        Column(Modifier.fillMaxWidth()) { rows() }
    } else {
        Box(Modifier.horizontalScroll(scroll)) {
            Column(Modifier.width(IntrinsicSize.Max)) { rows() }
        }
    }
}

@Composable
private fun DiffLineRow(
    line: PatchLine,
    text: AnnotatedString?,
    code: CodeColors,
    style: androidx.compose.ui.text.TextStyle,
    numberStyle: androidx.compose.ui.text.TextStyle,
    numberWidth: androidx.compose.ui.unit.Dp,
    scroll: androidx.compose.foundation.ScrollState,
    addGutter: Color,
    delGutter: Color,
    wrap: Boolean,
    onClick: (() -> Unit)? = null,
) {
    val rowBg: Color
    val gutterBg: Color
    val sign: String
    val signColor: Color
    when (line.kind) {
        PatchKind.ADD -> { rowBg = code.addBg; gutterBg = addGutter; sign = "+"; signColor = code.addInk }
        PatchKind.DEL -> { rowBg = code.delBg; gutterBg = delGutter; sign = "\u2212"; signColor = code.delInk }
        PatchKind.HUNK -> { rowBg = code.hunkBg; gutterBg = code.gutter; sign = ""; signColor = code.hunkInk }
        else -> { rowBg = Color.Transparent; gutterBg = code.gutter; sign = " "; signColor = code.lineNumber }
    }
    Row(Modifier.fillMaxWidth().background(rowBg).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        // Pinned: the offset cancels out the horizontal scroll, so numbers and sign stay in view.
        Row(Modifier.offset { IntOffset(if (wrap) 0 else scroll.value, 0) }.zIndex(1f).background(gutterBg)) {
            if (line.kind == PatchKind.HUNK || line.kind == PatchKind.NOTE) {
                Text("", Modifier.width(numberWidth * 2 + 18.dp), style = style)
            } else {
                Text(if (line.oldNo > 0) line.oldNo.toString() else "", Modifier.width(numberWidth).padding(end = 6.dp), style = numberStyle, softWrap = false)
                Text(if (line.newNo > 0) line.newNo.toString() else "", Modifier.width(numberWidth).padding(end = 6.dp), style = numberStyle, softWrap = false)
                Text(sign, Modifier.width(18.dp), style = style.copy(color = signColor, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, softWrap = false)
            }
        }
        when (line.kind) {
            PatchKind.HUNK -> Text(line.text, style = style.copy(color = code.hunkInk), softWrap = wrap, modifier = Modifier.padding(horizontal = 10.dp))
            PatchKind.NOTE -> Text(line.text, style = style.copy(color = code.lineNumber, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), softWrap = false, modifier = Modifier.padding(horizontal = 10.dp))
            else -> Text(text ?: AnnotatedString(line.text.ifEmpty { " " }), style = style, softWrap = wrap, modifier = (if (wrap) Modifier.weight(1f) else Modifier).padding(start = 6.dp, end = 14.dp))
        }
    }
}
