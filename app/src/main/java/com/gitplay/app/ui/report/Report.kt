package com.gitplay.app.ui.report

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.feedback.reportToDeveloper

/**
 * Something the person wants to report. [label] reads naturally after "Report" ("repository", "comment", "user", "gist").
 * [url] is the page on github.com where it lives; null means a general report from About. [author] is who wrote it, when known.
 */
data class ReportTarget(val label: String, val url: String? = null, val author: String? = null)

/**
 * GitPlay shows content straight from GitHub and can't remove any of it, so a report is handed to the people who can:
 * GitHub's own report form, opened with the link (and author) already filled in. The developer can be told as well.
 */
fun githubReportUrl(target: ReportTarget): String {
    val url = target.url?.takeIf { it.isNotBlank() } ?: return "https://github.com/contact/report-abuse"
    val author = target.author?.takeIf { it.isNotBlank() }?.let { "&report=${Uri.encode(it)}" }.orEmpty()
    return "https://github.com/contact/report-content?content_url=${Uri.encode(url)}$author"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(target: ReportTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (target.url == null) "Report content or abuse" else "Report this ${target.label}",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "Spam, harassment, malware, or anything illegal or harmful. GitPlay shows what GitHub serves and can’t remove it itself, " +
                    "so the report goes to GitHub’s own form" +
                    (if (target.url != null) ", with this link already filled in." else "."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { onDismiss(); uriHandler.openUri(githubReportUrl(target)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(painterResource(Ic.OpenNew), null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Report on GitHub")
            }
            OutlinedButton(
                onClick = { onDismiss(); reportToDeveloper(context, target.label, target.url) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Also tell the GitPlay developer") }
            target.author?.takeIf { it.isNotBlank() }?.let { author ->
                BlockList.load(context)
                OutlinedButton(
                    onClick = { BlockList.toggle(context, author); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (BlockList.isBlocked(author)) "Unblock @$author" else "Block @$author") }
            }
            Text(
                "If someone is in immediate danger, contact your local emergency services first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
