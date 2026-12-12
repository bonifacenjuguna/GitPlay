@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.notify.WatchController

/**
 * Long-press menu for a repository in the list. It only holds what is useful *before* opening the repo
 * (pin, star, search inside, notifications, sharing). Everything else lives in the repository's own menu.
 */
@Composable
fun RepoQuickSheet(
    repo: GhRepo,
    vm: MainViewModel,
    actions: Actions,
    watch: WatchController,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState()
    val owner = repo.owner.login
    val name = repo.name
    val key = repo.fullName.lowercase()
    val webUrl = repo.htmlUrl.ifBlank { "https://github.com/$owner/$name" }

    val pinned by vm.prefs.pinned.collectAsStateWithLifecycle()
    val notifyRepos by vm.prefs.notifyRepos.collectAsStateWithLifecycle()
    var starred by remember { mutableStateOf<Boolean?>(null) }
    var starBusy by remember { mutableStateOf(false) }
    LaunchedEffect(key) { vm.loadStarred(owner, name) { starred = it } }

    val bookmarks by vm.prefs.bookmarks.collectAsStateWithLifecycle()
    val isBookmarked = bookmarks.any { it.equals(repo.fullName, ignoreCase = true) }
    val isPinned = key in pinned
    val notify = key in notifyRepos

    // Run [then] after the sheet has slid away, so navigation doesn't fight the animation.
    fun close(then: () -> Unit = {}) { onDismiss(); then() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Avatar(repo.owner.avatarUrl, 40.dp, shape = RoundedCornerShape(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(owner, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

            SheetRow(
                painterResource(Ic.Pin),
                if (isPinned) "Unpin" else "Pin to top",
                if (isPinned) "Back to its normal place in the list" else "Keep it above everything else on this list",
            ) { vm.prefs.togglePin(repo.fullName); close() }

            SheetRow(
                painterResource(if (isBookmarked) Ic.Bookmark else Ic.BookmarkOutline),
                if (isBookmarked) "Remove bookmark" else "Bookmark",
                if (isBookmarked) "It is in your menu under Bookmarks" else "Save it for later, under Bookmarks in the menu",
            ) {
                val on = vm.prefs.toggleBookmark(repo.fullName)
                Toast.makeText(context, if (on) "Bookmarked $name" else "Removed $name from bookmarks", Toast.LENGTH_SHORT).show()
                close()
            }

            SheetRow(
                if (starred == true) rememberVectorPainter(Icons.Default.Star) else painterResource(Ic.StarOutline),
                when (starred) { true -> "Unstar"; false -> "Star"; null -> "Star" },
                if (starred == null) "Checking…" else null,
                enabled = starred != null && !starBusy,
            ) {
                val target = starred != true
                starBusy = true
                vm.setStarred(owner, name, target) { ok ->
                    starBusy = false
                    if (ok) starred = target
                    Toast.makeText(
                        context,
                        if (ok) (if (target) "Starred $name" else "Unstarred $name") else "Couldn’t update the star",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            SheetRow(rememberVectorPainter(Icons.Default.Search), "Find in repository", "Search files and code without opening it") {
                close { actions.find(owner, name, null) }
            }

            SheetRow(
                painterResource(Ic.BellOutline), "Notify me about runs", "Workflow results for this repository",
                trailing = { Switch(checked = notify, onCheckedChange = null) },
            ) { watch.setRepo(owner, name, !notify, emptyList()) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

            SheetRow(painterResource(Ic.Link), "Share link", null) { close { shareText(context, webUrl) } }
            SheetRow(painterResource(Ic.Copy), "Copy clone URL", null) {
                copyText(context, "Clone URL", "$webUrl.git"); close()
            }
            SheetRow(painterResource(Ic.OpenNew), "Open on GitHub", null) { close { uriHandler.openUri(webUrl) } }

            if (repo.canAdmin) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                SheetRow(rememberVectorPainter(Icons.Default.Settings), "Repository settings", "Visibility, branches, merge options, danger zone") {
                    close { actions.repoSettings(owner, name) }
                }
            }
        }
    }
}

@Composable
private fun SheetRow(
    icon: Painter,
    title: String,
    supporting: String?,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        leadingContent = { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
