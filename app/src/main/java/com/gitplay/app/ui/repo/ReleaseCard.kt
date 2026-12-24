@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.ui.RepoDetailViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.StatusColors
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val BETA = Regex("(^|[^a-z])beta([^a-z]|$)", RegexOption.IGNORE_CASE)

/** Green = latest, blue = pre-release, purple = beta, grey = draft. */
@Composable
fun ReleaseTags(tag: String, title: String, draft: Boolean, prerelease: Boolean, latest: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (latest) Tag("LATEST", accent = StatusColors.Open)
        if (BETA.containsMatchIn(tag) || BETA.containsMatchIn(title)) Tag("BETA", accent = StatusColors.Merged)
        if (prerelease) Tag("PRE-RELEASE", accent = MaterialTheme.colorScheme.primary)
        if (draft) Tag("DRAFT")
    }
}

private enum class Ask { PUBLISH, UNPUBLISH, DELETE }

@Composable
private fun MenuItem(label: String, icon: Painter, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val ink = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = ScreenPadding, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = ink)
    }
}

@Composable
fun ReleaseCard(vm: RepoDetailViewModel, release: GhRelease, canWrite: Boolean, latest: Boolean) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var expanded by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var alsoTag by remember { mutableStateOf(false) }
    val addFiles = rememberAssetPicker(vm.owner, vm.name, release)
    val downloadAsset = com.gitplay.app.ui.downloads.rememberAssetDownloader()
    val body = release.body.orEmpty().trim()
    val long = body.length > 500
    val title = release.name?.takeIf { it.isNotBlank() } ?: release.tagName
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxWidth().rowRule().padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(Ic.Tag), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Release options", Modifier.rotate(90f)) }
        }
        ReleaseTags(release.tagName, release.name.orEmpty(), release.draft, release.prerelease, latest)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Mono(release.tagName)
            Text(
                relativeTime(release.publishedAt ?: release.createdAt) + (release.author?.login?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
        }
        if (body.isNotEmpty()) {
            MarkdownText(
                if (long && !expanded) body.take(500).trimEnd() + "…" else body,
                rawBase = "https://raw.githubusercontent.com/${vm.owner}/${vm.name}/HEAD/",
            )
            if (long) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show more") }
        }
        if (release.assets.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            release.assets.forEach { asset ->
                Row(
                    Modifier.fillMaxWidth().clickable { downloadAsset(vm.owner, vm.name, asset) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(painterResource(Ic.Download), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(asset.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatSize(asset.size)} · ${compactCount(asset.downloadCount)} downloads",
                            style = MaterialTheme.typography.labelMedium,
                            color = muted,
                        )
                    }
                    if (canWrite) DeleteAssetButton(vm.owner, vm.name, asset)
                }
            }
        }
        if (canWrite) {
            ReleaseUploadSection(release, addFiles)
            if (release.draft) Button(onClick = { ask = Ask.PUBLISH }, modifier = Modifier.fillMaxWidth()) { Text("Publish release") }
        }
    }

    if (menu) ModalBottomSheet(onDismissRequest = { menu = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp))
            if (canWrite) {
                if (release.draft) MenuItem("Publish", painterResource(Ic.Upload)) { menu = false; ask = Ask.PUBLISH }
                MenuItem("Edit release", rememberVectorPainter(Icons.Default.Edit)) { menu = false; editing = true }
                MenuItem("Add files", painterResource(Ic.Upload)) { menu = false; addFiles() }
                if (!release.draft && !release.prerelease && !latest) MenuItem("Set as latest", painterResource(Ic.Tag)) {
                    menu = false
                    vm.changeRelease(release.id, buildJsonObject { put("make_latest", "true") }, "Marked as latest")
                }
                MenuItem(if (release.prerelease) "Mark as stable" else "Mark as pre-release", painterResource(Ic.Tag)) {
                    menu = false
                    vm.changeRelease(release.id, buildJsonObject { put("prerelease", !release.prerelease) }, "Release updated")
                }
                if (!release.draft) MenuItem("Move back to draft", painterResource(Ic.History)) { menu = false; ask = Ask.UNPUBLISH }
            }
            MenuItem("Refresh", rememberVectorPainter(Icons.Default.Refresh)) { menu = false; vm.releases.reload() }
            if (body.isNotEmpty()) MenuItem("Copy notes", painterResource(Ic.Copy)) { menu = false; copyText(context, "Release notes", body) }
            MenuItem("Share", rememberVectorPainter(Icons.Default.Share)) { menu = false; shareText(context, release.htmlUrl) }
            MenuItem("Open on GitHub", painterResource(Ic.Code)) { menu = false; uriHandler.openUri(release.htmlUrl) }
            if (canWrite) MenuItem("Delete release", rememberVectorPainter(Icons.Default.Delete), MaterialTheme.colorScheme.error) { menu = false; alsoTag = false; ask = Ask.DELETE }
        }
    }

    if (editing) ReleaseSheet(vm, editing = release, latest = latest) { editing = false }

    ask?.let { what ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = {
                Text(
                    when (what) {
                        Ask.PUBLISH -> "Publish ${release.tagName}?"
                        Ask.UNPUBLISH -> "Move back to draft?"
                        Ask.DELETE -> "Delete this release?"
                    },
                )
            },
            text = {
                Column {
                    Text(
                        when (what) {
                            Ask.PUBLISH -> "Everyone who can see the repository will see it, and watchers may be notified."
                            Ask.UNPUBLISH -> "It is hidden from everyone without write access."
                            Ask.DELETE -> "The release, its notes and its files are removed."
                        },
                    )
                    if (what == Ask.DELETE) Row(
                        Modifier.fillMaxWidth().clickable { alsoTag = !alsoTag }.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = alsoTag, onCheckedChange = { alsoTag = it })
                        Text("Also delete the tag ${release.tagName}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = null
                    when (what) {
                        Ask.PUBLISH, Ask.UNPUBLISH -> vm.changeRelease(
                            release.id,
                            buildJsonObject {
                                put("draft", what == Ask.UNPUBLISH)
                                put("tag_name", release.tagName)
                            },
                            if (what == Ask.PUBLISH) "Release published" else "Moved to draft",
                        )
                        Ask.DELETE -> vm.deleteRelease(release, alsoTag)
                    }
                }) {
                    Text(
                        when (what) { Ask.PUBLISH -> "Publish"; Ask.UNPUBLISH -> "Move to draft"; Ask.DELETE -> "Delete" },
                        color = if (what == Ask.DELETE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel") } },
        )
    }
}
