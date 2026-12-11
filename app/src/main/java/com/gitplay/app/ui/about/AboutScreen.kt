package com.gitplay.app.ui.about

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gitplay.app.BuildConfig
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.installUrl

/**
 * Where feedback goes. Leave empty to let the user pick any app from the share sheet,
 * or put your address here to open their mail app addressed to you.
 */
private const val FEEDBACK_EMAIL = ""

private class ChangelogSection(val title: String, val lines: List<String>)

/** Reads assets/CHANGELOG.md: "## heading" starts a release, every other non-empty line is one paragraph. */
private fun parseChangelog(text: String): List<ChangelogSection> {
    val out = mutableListOf<ChangelogSection>()
    var title: String? = null
    var lines = mutableListOf<String>()
    fun flush() { title?.let { out += ChangelogSection(it, lines) }; lines = mutableListOf() }
    text.lines().forEach { raw ->
        val line = raw.trim()
        when {
            line.startsWith("## ") -> { flush(); title = line.removePrefix("## ").trim() }
            line.isEmpty() || line.startsWith("# ") -> Unit
            else -> lines += line.removePrefix("- ").removePrefix("* ")
        }
    }
    flush()
    return out
}

@Composable
fun AboutScreen(onBack: () -> Unit, onRepositoryAccess: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val changelog = remember {
        runCatching {
            context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        }.map(::parseChangelog).getOrDefault(emptyList())
    }
    var showOlder by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("About", onBack) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(painterResource(Ic.Logo), null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurface)
                Text("GitPlay", style = MaterialTheme.typography.headlineSmall)
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Heading("What’s new")
            val shown = if (showOlder) changelog else changelog.take(1)
            shown.forEach { section ->
                Column(Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(section.title, style = MaterialTheme.typography.titleSmall)
                    section.lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (changelog.isEmpty()) {
                Text("No release notes yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = ScreenPadding))
            }
            if (changelog.size > 1) {
                TextButton(onClick = { showOlder = !showOlder }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (showOlder) "Hide older versions" else "Show older versions")
                }
            }

            Heading("Beta feedback")
            Row("Send feedback", "Something broken, or an idea? Your device and app version are added for you", Ic.Send) {
                sendFeedback(context)
            }

            Heading("GitHub")
            Row("Repository access", "Choose which repositories GitPlay can see", Ic.OpenNew) {
                onRepositoryAccess()
                uriHandler.openUri(installUrl())
            }
            Row("Open GitHub", "github.com in your browser", Ic.OpenNew) { uriHandler.openUri("https://github.com") }

            Text(
                "Your GitHub token is stored encrypted with the Android Keystore. GitPlay has no analytics or ads; " +
                    "it only talks to GitHub. Statistics stay on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 20.dp),
            )
        }
    }
}

@Composable
private fun Heading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun Row(title: String, subtitle: String, icon: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

private fun sendFeedback(context: android.content.Context) {
    val subject = "GitPlay feedback (${BuildConfig.VERSION_NAME})"
    val body = "\n\n—\nGitPlay ${BuildConfig.VERSION_NAME}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n${Build.MANUFACTURER} ${Build.MODEL}"
    val intent = if (FEEDBACK_EMAIL.isNotBlank()) {
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    } else {
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            },
            "Send feedback",
        )
    }
    runCatching { context.startActivity(intent) }
}
