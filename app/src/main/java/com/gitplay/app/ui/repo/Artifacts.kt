package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhArtifact
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.downloads.Downloads

/** One built file with its Download button. */
@Composable
internal fun ArtifactRow(owner: String, repo: String, artifact: GhArtifact) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(artifact.name, style = MaterialTheme.typography.titleSmall)
            Text(
                listOf(formatSize(artifact.size), relativeTime(artifact.createdAt), if (artifact.expired) "expired" else "")
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(enabled = !artifact.expired, onClick = { Downloads.startArtifact(context, owner, repo, artifact.id, artifact.name) }) {
            Text("Download")
        }
    }
}
