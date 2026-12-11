package com.gitplay.app.ui.about

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gitplay.app.BuildConfig
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.installUrl
import com.gitplay.app.ui.settings.NavSetting
import com.gitplay.app.ui.settings.NoteRow
import com.gitplay.app.ui.settings.SettingRow
import com.gitplay.app.ui.settings.SettingsGroup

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
            AppHeader()

            SettingsGroup("What’s new") {
                if (changelog.isEmpty()) {
                    row { NoteRow("No release notes yet.") }
                } else {
                    row {
                        Column(Modifier.fillMaxWidth().animateContentSize()) {
                            val shown = if (showOlder) changelog else changelog.take(1)
                            shown.forEachIndexed { index, section ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = ScreenPadding),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                    )
                                }
                                ReleaseBlock(section)
                            }
                        }
                    }
                    if (changelog.size > 1) {
                        row {
                            TextButton(onClick = { showOlder = !showOlder }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (showOlder) "Hide older versions" else "Show older versions")
                            }
                        }
                    }
                }
            }

            SettingsGroup("Beta feedback") {
                row {
                    SettingRow(
                        title = "Send feedback",
                        subtitle = "Something broken, or an idea? Your device and app version are added for you",
                        onClick = { sendFeedback(context) },
                        trailing = {
                            Icon(painterResource(Ic.Send), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                    )
                }
            }

            SettingsGroup("GitHub") {
                row {
                    NavSetting("Repository access", "Choose which repositories GitPlay can see", external = true) {
                        onRepositoryAccess()
                        uriHandler.openUri(installUrl())
                    }
                }
                row {
                    NavSetting("Open GitHub", "github.com in your browser", external = true) {
                        uriHandler.openUri("https://github.com")
                    }
                }
            }

            SettingsGroup("Privacy") {
                row {
                    SettingRow(
                        title = "Your data stays yours",
                        subtitle = "Your GitHub token is stored encrypted with the Android Keystore. GitPlay has no analytics or ads; " +
                            "it only talks to GitHub. Statistics stay on this device.",
                        leading = {
                            Icon(Icons.Default.Lock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppHeader() {
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier.size(88.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Ic.Logo), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("GitPlay", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One release: its name, then each note as a bullet with a short lead-in set in bold when it has one. */
@Composable
private fun ReleaseBlock(section: ChangelogSection) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(section.title, style = MaterialTheme.typography.titleSmall)
        section.lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .size(5.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                )
                Text(
                    noteText(line),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Auto refresh: Home, Work …" becomes a bold "Auto refresh" followed by the rest. */
@Composable
private fun noteText(line: String): androidx.compose.ui.text.AnnotatedString {
    val ink = MaterialTheme.colorScheme.onSurface
    return buildAnnotatedString {
    val split = line.indexOf(": ")
    val lead = if (split in 1..28) line.substring(0, split) else null
    if (lead != null && lead.none { it in ",.()`" }) {
        withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = ink)) { append(lead) }
        append(line.substring(split))
    } else {
        append(line)
    }
    }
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
