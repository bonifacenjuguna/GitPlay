package com.gitplay.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** "about 2 min left", or null when the speed isn't known yet or nothing is left. */
fun etaLabel(remainingBytes: Long, bytesPerSecond: Long): String? {
    if (bytesPerSecond <= 0 || remainingBytes <= 0) return null
    val s = remainingBytes / bytesPerSecond
    return when {
        s < 5 -> "a few seconds left"
        s < 60 -> "${s}s left"
        s < 3600 -> "${s / 60} min left"
        else -> "${s / 3600} h ${(s % 3600) / 60} min left"
    }
}

/** "62% · 34.2 MB of 55.1 MB · 1.2 MB/s · 17s left". Without a total (streamed ZIPs) it is just the size so far. */
fun transferLine(done: Long, total: Long, bytesPerSecond: Long): String {
    val parts = mutableListOf<String>()
    parts += if (total > 0) "${(done * 100 / total).coerceIn(0, 100)}% · ${formatSize(done)} of ${formatSize(total)}" else formatSize(done)
    if (bytesPerSecond > 0) parts += "${formatSize(bytesPerSecond)}/s"
    if (total > 0) etaLabel(total - done, bytesPerSecond)?.let { parts += it }
    return parts.joinToString(" · ")
}

/**
 * One file moving to or from the phone: icon, name, a thin progress line and a status line. Flat, with no box,
 * so a list of them reads as a list. Used for downloads, uploads and the upload list under a release.
 */
@Composable
fun TransferRow(
    fileName: String,
    title: String,
    status: String,
    fraction: Float?,
    active: Boolean,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val shown by animateFloatAsState(fraction ?: 0f, label = "transfer progress")
    Row(
        modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FileTypeIcon(fileName, isDir = false, size = 28.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (active) {
                val bar = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                if (fraction != null) LinearProgressIndicator(progress = { shown }, modifier = bar)
                else LinearProgressIndicator(modifier = bar)
            }
            Text(
                status,
                style = MaterialTheme.typography.labelMedium,
                color = if (error) scheme.error else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
}
