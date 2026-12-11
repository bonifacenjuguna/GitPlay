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
import androidx.compose.foundation.layout.fillMaxWidth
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
fun FileChangeCard(file: GhFileChange, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false) {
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
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                DiffBody(file.patch)
            }
        }
    }
}

@Composable
private fun DiffBody(patch: String?) {
    if (patch.isNullOrEmpty()) {
        Text(
            "No preview available. The file is binary, renamed without edits, or too large for GitHub to diff.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
        )
        return
    }
    val lines = remember(patch) { patch.lines() }
    var showAll by remember(patch) { mutableStateOf(false) }
    val visible = if (showAll || lines.size <= INITIAL_LINES) lines else lines.take(INITIAL_LINES)
    val addBg = StatusColors.Open.copy(alpha = 0.16f)
    val delBg = StatusColors.Closed.copy(alpha = 0.16f)
    val hunkBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)

    Column {
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Column(Modifier.width(IntrinsicSize.Max)) {
                visible.forEach { line ->
                    val (bg, fg) = when {
                        line.startsWith("@@") -> hunkBg to MaterialTheme.colorScheme.primary
                        line.startsWith("+") -> addBg to MaterialTheme.colorScheme.onSurface
                        line.startsWith("-") -> delBg to MaterialTheme.colorScheme.onSurface
                        else -> Color.Transparent to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        if (line.isEmpty()) " " else line,
                        fontFamily = MonoFont,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = fg,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 10.dp),
                    )
                }
            }
        }
        if (!showAll && lines.size > INITIAL_LINES) {
            TextButton(onClick = { showAll = true }, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("Show ${lines.size - INITIAL_LINES} more lines")
            }
        } else {
            Spacer(Modifier.size(6.dp))
        }
    }
}
