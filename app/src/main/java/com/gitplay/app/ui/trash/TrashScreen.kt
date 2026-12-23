@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.trash

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.AppContainer
import com.gitplay.app.data.TrashConflict
import com.gitplay.app.data.TrashItem
import com.gitplay.app.data.TrashKind
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.relativeTime
import com.gitplay.app.ui.editor.importForEditing
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PERIODS = listOf(0 to "Never", 7 to "7 days", 30 to "30 days", 90 to "90 days")

/** Removes one item for good. A repository is deleted on GitHub first; if that fails, it stays listed. */
private suspend fun purge(container: AppContainer, item: TrashItem) {
    if (item.kind == TrashKind.REPO) container.gitHub.purgeRepo(item)
    withContext(Dispatchers.IO) { container.trash.remove(item.id) }
}

/** Puts [item] back. [name] is the new repository, branch or file name; [overwrite] allows replacing what is there. */
private suspend fun restore(context: android.content.Context, container: AppContainer, item: TrashItem, name: String, overwrite: Boolean) {
    val gitHub = container.gitHub
    val store = container.trash
    when (item.kind) {
        TrashKind.REPO -> {
            if (gitHub.repoNameTaken(item.owner, name, item.repoId)) {
                if (!overwrite) throw TrashConflict("A repository called $name has been created since. Rename this one, or move the newer one to the trash.")
                gitHub.trashRepo(item.owner, name) // "overwrite" never destroys: the newer one becomes restorable
            }
            gitHub.restoreRepo(item, name)
        }
        TrashKind.BRANCH -> gitHub.restoreBranch(item, name)
        TrashKind.FILE -> gitHub.restoreFile(item, store.payload(item.id), name, overwrite)
        TrashKind.GIST -> gitHub.createGist(item.description, item.isPublic, item.names.mapIndexed { i, n -> n to String(store.payload(item.id, i)) }.toMap())
        TrashKind.DEVICE_FILE -> importForEditing(context, name, String(store.payload(item.id))) ?: throw TrashConflict("Couldn’t write the file.")
        TrashKind.LOCAL_REPO -> {
            val problem = container.localRepos.nameProblem(name)
            if (problem != null) throw TrashConflict(problem)
            val id = item.repo
            container.localRepos.moveIn(store.folder(item.id), id)
            container.localRepos.get(id)?.let { container.localRepos.save(it.copy(name = name)) }
        }
    }
    withContext(Dispatchers.IO) { store.remove(item.id) }
}

private fun defaultName(item: TrashItem): String = when (item.kind) {
    TrashKind.REPO -> item.repo
    TrashKind.BRANCH -> item.branch
    TrashKind.FILE, TrashKind.DEVICE_FILE -> item.path
    TrashKind.LOCAL_REPO -> item.path
    TrashKind.GIST -> ""
}

@Composable
fun TrashScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val days by container.prefs.trashDays.collectAsStateWithLifecycle()
    val account by container.tokenStore.activeLogin.collectAsStateWithLifecycle()
    var version by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf(emptyList<TrashItem>()) }
    var conflict by remember { mutableStateOf<Pair<TrashItem, String>?>(null) }
    var deleting by remember { mutableStateOf<List<TrashItem>?>(null) }

    LaunchedEffect(version, account, days) {
        items = withContext(Dispatchers.IO) { container.trash.list(account) }
        val old = withContext(Dispatchers.IO) { container.trash.expired(account, days) }
        if (old.isNotEmpty()) {
            old.forEach { safeCall { purge(container, it) } }
            items = withContext(Dispatchers.IO) { container.trash.list(account) }
        }
    }

    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            safeCall { block() }.onFailure { snackbar.showSnackbar(it.toUserMessage()) }
            busy = false
            version++
        }
    }

    fun tryRestore(item: TrashItem, name: String, overwrite: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            safeCall { restore(context, container, item, name, overwrite) }.fold(
                onSuccess = { snackbar.showSnackbar("Restored ${item.title}") },
                onFailure = { if (it is TrashConflict) conflict = item to it.toUserMessage() else snackbar.showSnackbar(it.toUserMessage()) },
            )
            busy = false
            version++
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar("Trash", onBack = onBack, actions = {
                TextButton(enabled = items.isNotEmpty() && !busy, onClick = { deleting = items }) { Text("Empty") }
            })
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp)) {
            item {
                Text("Delete for good after", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PERIODS.forEach { (d, label) -> FilterChip(selected = days == d, onClick = { container.prefs.setTrashDays(d) }, label = { Text(label) }) }
                }
                Text(
                    "Old items are cleared when you open this screen. That includes trashed repositories, which are then deleted on GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isEmpty()) item { Text("The trash is empty.", Modifier.padding(vertical = 24.dp)) }
            items(items, key = { it.id }) { item ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${item.kind.label} · deleted ${relativeTime(Instant.ofEpochMilli(item.deletedAt).toString())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        TextButton(enabled = !busy, onClick = { tryRestore(item, defaultName(item), false) }) { Text("Restore") }
                        TextButton(enabled = !busy, onClick = { deleting = listOf(item) }) { Text("Delete for good", color = MaterialTheme.colorScheme.error) }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    conflict?.let { (item, message) ->
        var name by remember(item.id) { mutableStateOf(defaultName(item)) }
        val canOverwrite = item.kind == TrashKind.REPO || item.kind == TrashKind.FILE
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text("Something is in the way") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message)
                    OutlinedTextField(name, { name = it }, label = { Text("Restore as") }, singleLine = true)
                }
            },
            confirmButton = {
                Row {
                    if (canOverwrite) TextButton(onClick = { conflict = null; tryRestore(item, name.trim(), true) }) { Text("Overwrite") }
                    TextButton(enabled = name.isNotBlank(), onClick = { conflict = null; tryRestore(item, name.trim(), false) }) { Text("Restore") }
                }
            },
            dismissButton = { TextButton(onClick = { conflict = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (targets.size == 1) "Delete for good?" else "Empty the trash?") },
            text = { Text("This can’t be undone." + if (targets.any { it.kind == TrashKind.REPO }) " Trashed repositories are permanently deleted on GitHub, with their issues and pull requests." else "") },
            confirmButton = {
                TextButton(onClick = { deleting = null; act { targets.forEach { purge(container, it) } } }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
