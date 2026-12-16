@file:OptIn(ExperimentalLayoutApi::class)

package com.gitplay.app.ui.about

import com.gitplay.app.ui.report.BlockList
import androidx.compose.material3.AlertDialog
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.WEB_BASE_URL
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.installUrl
import com.gitplay.app.ui.feedback.DEVELOPER_NAME
import com.gitplay.app.ui.feedback.FEEDBACK_EMAIL
import com.gitplay.app.ui.feedback.emailDeveloper
import com.gitplay.app.ui.report.ReportSheet
import com.gitplay.app.ui.report.ReportTarget
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How many notes of a release show before "Show all". */
private const val PREVIEW_NOTES = 3

private class ChangelogSection(val title: String, val lines: List<String>, val date: String? = null)

/** "2026-12-13" as "13 Dec 2026". */
private fun formatDate(iso: String): String? =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)) }.getOrNull()

/**
 * Reads the generated release-*.md assets (latest release only). Edit web/releases/app.md or web.md, never the assets.
 * "## heading" is the version, every other non-empty line is one note.
 */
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
fun AboutScreen(onBack: () -> Unit, onRepositoryAccess: () -> Unit, onFeedback: () -> Unit) {
    val context = LocalContext.current
    val blockScope = androidx.compose.runtime.rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var reportOpen by remember { mutableStateOf(false) }
    if (reportOpen) ReportSheet(ReportTarget("content or abuse")) { reportOpen = false }
    val releases = remember {
        listOf("App" to "release-app.md", "Website" to "release-web.md").mapNotNull { (label, file) ->
            runCatching { context.assets.open(file).bufferedReader().use { it.readText() } }
                .map(::parseChangelog).getOrNull()?.firstOrNull()
                ?.let {
                    ChangelogSection(
                        "$label ${it.title.substringBefore(" ")}",
                        it.lines,
                        formatDate(it.title.substringAfter("— ", "")),
                    )
                }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("About", onBack) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppHeader(releases.getOrNull(1)?.title)

            Column {
                SectionTitle("GitHub")
                Row(
                    Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LinkTile(
                        "Repository access", "Choose which repositories GitPlay can see", Ic.Eye,
                        Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        onRepositoryAccess()
                        uriHandler.openUri(installUrl())
                    }
                    LinkTile(
                        "Open GitHub", "github.com in your browser", Ic.GitHub,
                        Modifier.weight(1f).fillMaxHeight(),
                    ) { uriHandler.openUri("https://github.com") }
                }
            }

            Column {
                SectionTitle("Help and feedback")
                FeedbackCard(onPost = onFeedback, onEmail = { emailDeveloper(context) })
            }

            Column {
                SectionTitle("What’s new")
                WhatsNew(releases.take(1)) { uriHandler.openUri("$WEB_BASE_URL/versions") }
            }

            Column {
                SectionTitle("Safety")
                LinkTile(
                    "Report content", "Spam, abuse, malware or anything illegal", Ic.Shield,
                    Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
                ) { reportOpen = true }
                Text(
                    "You can also report or block from the ⋮ menu on a profile or comment. Reports go to GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ScreenPadding + 4.dp, vertical = 8.dp),
                )
                BlockList.load(context)
                BlockList.all().forEach { login ->
                    TextButton(onClick = { blockScope.launch { BlockList.toggleOnGitHub(context, login) } }, modifier = Modifier.padding(horizontal = ScreenPadding)) { Text("Unblock @$login") }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Privacy and legal")
                PrivacyCard()
                var licences by remember { mutableStateOf(false) }
                Surface(
                    Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        fun web(path: String) = uriHandler.openUri("$WEB_BASE_URL/$path")
                        LegalRow(Ic.Lock, "Privacy Policy") { web("privacy") }
                        LegalRow(Ic.File, "Terms of Use") { web("terms") }
                        LegalRow(Ic.Shield, "Data deletion") { web("delete-data") }
                        LegalRow(Ic.Code, "Open-source notices") { licences = true }
                    }
                }
                if (licences) AlertDialog(
                    onDismissRequest = { licences = false },
                    title = { Text("Open-source notices") },
                    text = {
                        val notices = remember { context.assets.open("notices.txt").bufferedReader().use { it.readText() } }
                        Text(notices, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
                    },
                    confirmButton = { TextButton(onClick = { licences = false }) { Text("Close") } },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Developer")
                LinkTile(
                    DEVELOPER_NAME, FEEDBACK_EMAIL, Ic.Mail,
                    Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
                ) { emailDeveloper(context) }
                UnofficialCard()
            }
        }
    }
}

@Composable
private fun LegalRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text("›", style = MaterialTheme.typography.titleMedium)
    }
}

/** Plain disclosure that this is not GitHub's app. Sits right under the header so nobody has to look for it. */
@Composable
private fun UnofficialCard() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(Ic.Shield), null, Modifier.size(20.dp), tint = scheme.onSurface) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Unofficial Git app", style = MaterialTheme.typography.titleSmall)
                Text(
                    "GitPlay is made by an independent developer. It isn’t made, endorsed, sponsored or approved by GitHub, GitLab, Atlassian or Microsoft. " +
                        "Their names and logos are trademarks of their owners, used here only to say which services GitPlay connects to.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = ScreenPadding + 4.dp, end = ScreenPadding, top = 8.dp, bottom = 8.dp),
    )
}

/** The app icon, the versions, and what the app is. */
@Composable
private fun AppHeader(website: String?) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).padding(top = 8.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // The same look as the launcher icon: a light tile with the dark mark, in both themes.
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.graphics.Color.White)
                        .border(1.dp, scheme.onSurface.copy(alpha = .10f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(Ic.Logo), null, Modifier.size(42.dp), tint = androidx.compose.ui.graphics.Color(0xFF111113))
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("GitPlay", style = MaterialTheme.typography.headlineMedium)
                    Tag("App v${BuildConfig.VERSION_NAME}", accent = scheme.primary)
                    website?.let { Tag(it) }
                }
            }
            Text(
                "GitHub in your pocket: browse, edit and upload, and keep an eye on your workflow runs.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Text("Unofficial Git app", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
    }
}

/** The one loud thing on the page: it is a beta, and feedback is the most useful thing a tester can give. */
@Composable
private fun FeedbackCard(onPost: () -> Unit, onEmail: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(scheme.onPrimaryContainer.copy(alpha = .12f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(Ic.Feedback), null, Modifier.size(22.dp)) }
                Text("We’re still in beta", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Something broken, or an idea? Post it on our public feedback page, where others can back it. You can stay anonymous.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onPost, modifier = Modifier.fillMaxWidth()) {
                Icon(painterResource(Ic.Send), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Send feedback")
            }
            TextButton(
                onClick = onEmail,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.onPrimaryContainer),
            ) {
                Icon(painterResource(Ic.Mail), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Email the developer instead")
            }
        }
    }
}

/** Releases as a timeline: the latest app and website release. History lives on the website. */
@Composable
private fun WhatsNew(releases: List<ChangelogSection>, onHistory: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        if (releases.isEmpty()) {
            Text(
                "No release notes yet.",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(18.dp),
            )
            return@Surface
        }
        Column(Modifier.fillMaxWidth().animateContentSize().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)) {
            releases.forEachIndexed { index, section ->
                Release(section, latest = true, last = index == releases.lastIndex)
            }
            Text(
                "All versions on the web",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
                modifier = Modifier.padding(top = 4.dp).clip(CircleShape).clickable(onClick = onHistory)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Release(section: ChangelogSection, latest: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    var all by remember(section.title) { mutableStateOf(false) }
    val collapsible = section.lines.size > PREVIEW_NOTES
    val lines = if (all || !collapsible) section.lines else section.lines.take(PREVIEW_NOTES)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.width(14.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.padding(top = 4.dp).size(if (latest) 12.dp else 10.dp).clip(CircleShape)
                    .background(if (latest) scheme.primary else scheme.outline),
            )
            if (!last) {
                Box(
                    Modifier.padding(vertical = 6.dp).width(2.dp).weight(1f).clip(CircleShape)
                        .background(scheme.outlineVariant),
                )
            }
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 6.dp else 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(section.title, style = MaterialTheme.typography.titleMedium)
                if (latest) Tag("Latest", accent = scheme.primary)
            }
            section.date?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            lines.forEach { line ->
                Text(
                    noteText(line),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = if (all || !collapsible) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (collapsible) {
                Text(
                    if (all) "Show less" else "Show all ${section.lines.size} changes",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    modifier = Modifier.clip(CircleShape).clickable { all = !all }.padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun LinkTile(title: String, subtitle: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(22.dp), tint = scheme.onSurface) }
                Icon(painterResource(Ic.OpenNew), null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PrivacyCard() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            PrivacyPoint(Ic.Lock, "Your token stays encrypted", "Your GitHub token is stored with the Android Keystore.")
            PrivacyDivider()
            PrivacyPoint(Ic.Shield, "No analytics, no ads", "No tracking. GitHub data comes straight from GitHub.")
            PrivacyDivider()
            PrivacyPoint(Ic.Stats, "Statistics stay here", "They’re counted and kept on this device.")
            PrivacyDivider()
            PrivacyPoint(Ic.People, "Your sign-in record", "Signing in with GitHub keeps your ID, username, email and sign-in dates on our website, never your token. Data deletion removes it.")
        }
    }
}

@Composable
private fun PrivacyDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = ScreenPadding),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    )
}

@Composable
private fun PrivacyPoint(icon: Int, title: String, text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = scheme.onSurface) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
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
