@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.local

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.AppContainer
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.local.LocalRepo
import com.gitplay.app.local.LocalStatus
import com.gitplay.app.local.Publisher
import com.gitplay.app.ui.code.CodeLangs
import com.gitplay.app.ui.code.rememberCodeColors
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.MarkdownText
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.editor.EditorSurface
import com.gitplay.app.ui.editor.SymbolRow
import com.gitplay.app.ui.editor.extensionOf
import com.gitplay.app.ui.editor.rememberEditorTools
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EDIT_LIMIT = 500_000L
private const val FILE_LIMIT = 2_000

private fun displayName(context: Context, uri: Uri): String = context.contentResolver
    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    ?.use { if (it.moveToFirst()) it.getString(0) else null }
    ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

/** Copies a picked folder, keeping its structure. ".git" folders are left behind. */
private fun importTree(context: Context, tree: Uri, add: (path: String, uri: Uri) -> Unit) {
    var count = 0
    fun walk(documentId: String, prefix: String, depth: Int) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1) ?: continue
                if (name == ".git") continue
                if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < 20) walk(id, "$prefix$name/", depth + 1)
                } else {
                    require(++count <= FILE_LIMIT) { "That folder has more than $FILE_LIMIT files." }
                    add(prefix + name, DocumentsContract.buildDocumentUriUsingTree(tree, id))
                }
            }
        }
    }
    walk(DocumentsContract.getTreeDocumentId(tree), "", 0)
}

/** A full page for one local repository: files, commits, export and publish. */
@Composable
fun LocalRepoScreen(container: AppContainer, id: String, onBack: () -> Unit, onOpenRemote: (owner: String, name: String) -> Unit) {
    val context = LocalContext.current
    val store = container.localRepos
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var repo by remember { mutableStateOf(store.get(id)) }
    var files by remember { mutableStateOf(emptyList<String>()) }
    var status by remember { mutableStateOf<LocalStatus?>(null) }
    var version by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    var newFile by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(version) {
        withContext(Dispatchers.IO) {
            val r = store.get(id)
            val f = if (r == null) emptyList() else store.files(id)
            val s = if (r == null) null else store.status(id)
            Triple(r, f, s)
        }.let { (r, f, s) -> repo = r; files = f; status = s }
    }

    fun work(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        scope.launch {
            safeCall { block() }.onFailure { snackbar.showSnackbar(it.message?.takeIf { m -> it is IllegalArgumentException || it is IllegalStateException && m.isNotBlank() } ?: it.toUserMessage()) }
            busy = null
            version++
        }
    }

    fun copyIn(path: String, uri: Uri) {
        context.contentResolver.openInputStream(uri)?.use { store.import(id, path, it) }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) work("Importing…") { withContext(Dispatchers.IO) { uris.forEach { copyIn(displayName(context, it), it) } } }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) work("Importing…") { withContext(Dispatchers.IO) { importTree(context, uri, ::copyIn) } }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) work("Exporting…") {
            withContext(Dispatchers.IO) { checkNotNull(context.contentResolver.openOutputStream(uri)) { "Couldn’t write there." }.use { store.export(id, it) } }
            snackbar.showSnackbar("Exported")
        }
    }

    val current = repo
    val open = editing
    if (current != null && open != null) {
        LocalEditor(container, id, open) { editing = null; version++ }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { BackTopBar(current?.name ?: "Repository", onBack = onBack, subtitle = current?.remote ?: "Only on this phone") },
    ) { padding ->
        if (current == null) {
            Text("This repository is gone.", Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize().imePadding(), contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { newFile = true }) { Text("New file") }
                    OutlinedButton(onClick = { pickFiles.launch(arrayOf("*/*")) }) { Text("Import files") }
                    OutlinedButton(onClick = { pickFolder.launch(null) }) { Text("Import folder") }
                    OutlinedButton(onClick = { export.launch("${current.name}.zip") }, enabled = files.isNotEmpty()) { Text("Export zip") }
                }
                busy?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text(it)
                    }
                }
                val s = status
                Text(
                    if (s == null || s.clean) "Nothing to commit" else "${s.added.size} new · ${s.modified.size} changed · ${s.deleted.size} deleted",
                    Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (s != null && !s.clean) {
                    OutlinedTextField(message, { message = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = message.isNotBlank() && busy == null,
                        onClick = { val m = message; work("Committing…") { withContext(Dispatchers.IO) { store.commit(id, m) }; message = "" } },
                    ) { Text("Commit on this phone") }
                }
                val waiting = current.commits.size - current.pushed
                Button(onClick = { publishing = true }, enabled = waiting > 0 && busy == null, modifier = Modifier.fillMaxWidth()) {
                    Text(if (current.pushed == 0) "Publish to GitHub" else "Push $waiting commits")
                }
                current.remote?.takeIf { current.pushed > 0 }?.let { full ->
                    TextButton(onClick = { onOpenRemote(full.substringBefore('/'), full.substringAfter('/')) }) { Text("Open on GitHub view") }
                }
                Text("Files", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
            items(files, key = { "f$it" }) { path ->
                Row(Modifier.fillMaxWidth().clickable { editing = path }, verticalAlignment = Alignment.CenterVertically) {
                    Text(path, Modifier.weight(1f).padding(vertical = 10.dp))
                    TextButton(onClick = { removing = path }) { Text("Remove") }
                }
            }
            item { Text("History", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
            items(current.commits.asReversed(), key = { "c${it.id}" }) { c ->
                val published = current.commits.indexOf(c) < current.pushed
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(c.message.lineSequence().first())
                    Text("${c.files.size} files · ${if (published) "on GitHub" else "only here"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                val last = current.commits.lastOrNull()
                if (last != null && current.commits.size > current.pushed) {
                    TextButton(enabled = message.isNotBlank(), onClick = { val m = message; work("Saving…") { store.reword(id, last.id, m); message = "" } }) {
                        Text("Amend last message with the text above")
                    }
                }
                TextButton(onClick = { deleting = true }) { Text("Move repository to trash", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (newFile) {
        var path by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFile = false },
            title = { Text("New file") },
            text = { OutlinedTextField(path, { path = it }, label = { Text("Path, for example src/main.py") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = path.isNotBlank() && !path.endsWith("/"), onClick = {
                    newFile = false
                    work("Creating…") {
                        val clean = path.trim().trim('/')
                        require(!store.file(id, clean).exists()) { "That file already exists." }
                        store.import(id, clean, "".byteInputStream())
                        editing = clean
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newFile = false }) { Text("Cancel") } },
        )
    }
    removing?.let { path ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove $path?") },
            text = { Text("Committed versions stay in the history. Uncommitted changes to it are lost.") },
            confirmButton = { TextButton(onClick = { removing = null; work("Removing…") { store.remove(id, path) } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
    if (deleting && current != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Move ${current.name} to the trash?") },
            text = { Text("You can restore it from Trash. Anything already on GitHub is not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    val item = container.trash.add(
                        com.gitplay.app.data.TrashItem(kind = com.gitplay.app.data.TrashKind.LOCAL_REPO, title = current.name, repo = id, path = current.name),
                    )
                    store.moveOut(id, container.trash.folder(item.id))
                    onBack()
                }) { Text("Move to trash") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
    if (publishing && current != null) {
        PublishDialog(container, current, onDismiss = { publishing = false }) { target, newName, isPrivate ->
            publishing = false
            work("Publishing…") {
                publish(container, id, target, newName, isPrivate) { done, total -> busy = "Publishing commit ${done + 1} of $total…" }
                snackbar.showSnackbar("Published")
            }
        }
    }
}

private enum class Target { NEW, BRANCH, REPLACE, PUSH }

@Composable
private fun PublishDialog(container: AppContainer, repo: LocalRepo, onDismiss: () -> Unit, onGo: (Target, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf(repo.name) }
    var isPrivate by remember { mutableStateOf(true) }
    var taken by remember { mutableStateOf<Boolean?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val account by container.tokenStore.activeLogin.collectAsStateWithLifecycle()
    val pushing = repo.pushed > 0

    LaunchedEffect(name, account) {
        if (pushing) return@LaunchedEffect
        taken = null
        kotlinx.coroutines.delay(400)
        val me = account ?: container.gitHub.myLogin() ?: return@LaunchedEffect
        // A half-finished publish of this very repository is not a conflict.
        safeCall { !repo.remote.equals("$me/$name", ignoreCase = true) && container.gitHub.repoNameTaken(me, name) }
            .fold(onSuccess = { taken = it; problem = null }, onFailure = { problem = it.toUserMessage() })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pushing) "Push to ${repo.remote}" else "Publish to GitHub") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pushing) {
                    Text("If GitHub has changed since your last push, nothing is overwritten: your commits go to a new branch.")
                } else {
                    OutlinedTextField(name, { name = it.trim() }, label = { Text("Repository name") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Private", Modifier.weight(1f))
                        Switch(isPrivate, { isPrivate = it })
                    }
                    if (taken == true) Text("You already have “$name”. Rename, add this as a new branch of it, or replace it (the old one goes to the trash).", color = MaterialTheme.colorScheme.error)
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            if (pushing) {
                TextButton(onClick = { onGo(Target.PUSH, repo.name, false) }) { Text("Push") }
            } else if (taken == true) {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { onGo(Target.BRANCH, name, isPrivate) }) { Text("Add as a branch") }
                    TextButton(onClick = { onGo(Target.REPLACE, name, isPrivate) }) { Text("Replace") }
                }
            } else {
                TextButton(enabled = taken == false && name.isNotBlank(), onClick = { onGo(Target.NEW, name, isPrivate) }) { Text("Publish") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private suspend fun publish(
    container: AppContainer, id: String, target: Target, name: String, isPrivate: Boolean, progress: (Int, Int) -> Unit,
) = withContext(Dispatchers.IO) {
    val store = container.localRepos
    val gitHub = container.gitHub
    var repo = checkNotNull(store.get(id))
    val me = checkNotNull(gitHub.myLogin()) { "Sign in to publish." }
    if (target == Target.PUSH) {
        val full = checkNotNull(repo.remote)
        val git = gitHub.gitObjects(full.substringBefore('/'), full.substringAfter('/'))
        val branch = checkNotNull(repo.remoteBranch)
        val remoteHead = git.head(branch)
        val head = Publisher.upload(git, store, repo, repo.pushed, repo.remoteHead, progress)
        if (remoteHead == repo.remoteHead) {
            git.moveBranch(branch, head, force = false)
            store.save(repo.copy(pushed = repo.commits.size, remoteHead = head))
        } else {
            val other = "local/${repo.name}-${System.currentTimeMillis() / 1000}"
            git.createBranch(other, head)
            store.save(repo.copy(pushed = repo.commits.size, remoteHead = head, remoteBranch = other))
            throw IllegalStateException("GitHub had newer changes, so your commits are on the branch $other. Open a pull request to merge them.")
        }
        return@withContext
    }
    require(repo.commits.isNotEmpty()) { "Commit first." }
    if (target == Target.BRANCH) {
        val existing = gitHub.repo(me, name)
        val git = gitHub.gitObjects(me, name)
        val base = checkNotNull(git.head(existing.defaultBranch)) { "That repository is empty. Replace it instead." }
        val head = Publisher.upload(git, store, repo, 0, base, progress)
        val branch = "local/${repo.name}-${System.currentTimeMillis() / 1000}"
        git.createBranch(branch, head)
        store.save(repo.copy(remote = "$me/$name", remoteBranch = branch, remoteHead = head, pushed = repo.commits.size))
        return@withContext
    }
    if (target == Target.REPLACE) gitHub.trashRepo(me, name)
    val full = "$me/$name"
    // Retrying a publish that stopped half way reuses the repository it already made.
    val created = if (repo.remote.equals(full, ignoreCase = true) && target == Target.NEW) gitHub.repo(me, name)
    else gitHub.createRepo(null, name, "", isPrivate, true, null, null)
    repo = repo.copy(remote = full)
    store.save(repo)
    val git = gitHub.gitObjects(me, name)
    val head = Publisher.upload(git, store, repo, 0, null, progress)
    // The repository was made with a placeholder commit (the API needs one); your history replaces it.
    git.moveBranch(created.defaultBranch, head, force = true)
    store.save(repo.copy(remoteBranch = created.defaultBranch, remoteHead = head, pushed = repo.commits.size))
}

/** A plain editor for one file of a local repository. It saves as you type. */
@Composable
private fun LocalEditor(container: AppContainer, id: String, path: String, onClose: () -> Unit) {
    val store = container.localRepos
    val prefs = container.prefs
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val numbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val settings by prefs.editorSettings.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    val file: File = remember(path) { store.file(id, path) }
    // Binary files (images, say) are kept as they are and never opened as text.
    val original = remember(path) {
        if (!file.isFile || file.length() > EDIT_LIMIT) null
        else file.readBytes().takeIf { bytes -> bytes.none { it == 0.toByte() } }?.let { String(it, Charsets.UTF_8) }
    }
    var value by remember(path) { mutableStateOf(TextFieldValue(original.orEmpty(), TextRange(0))) }
    val isMarkdown = extensionOf(path) in setOf("md", "markdown", "mdx")
    var preview by remember(path) { mutableStateOf(renderMd && isMarkdown && !original.isNullOrBlank()) }
    val tools = rememberEditorTools()

    fun save() {
        if (original != null && value.text != original) runCatching { file.writeText(value.text) }
    }
    LaunchedEffect(value.text) {
        kotlinx.coroutines.delay(800)
        save()
    }
    BackHandler { save(); onClose() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(path.substringAfterLast('/'), onBack = { save(); onClose() }, actions = {
                if (isMarkdown) TextButton(onClick = { preview = !preview }) { Text(if (preview) "Edit" else "Preview") }
            })
        },
    ) { padding ->
        when {
            original == null -> Text("This file can’t be edited as text. It is still committed and published.", Modifier.padding(padding).padding(24.dp))
            preview -> Column(Modifier.padding(padding).fillMaxSize()) {
                LazyColumn(Modifier.padding(16.dp)) { item { MarkdownText(value.text) } }
            }
            else -> Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding().imePadding()) {
                val colors = rememberCodeColors()
                val lang = remember(path) { CodeLangs.of(path) }
                val extension = extensionOf(path)
                EditorSurface(
                    value, { value = it }, colors, lang, true, fontSize, wrap, numbers, Modifier.weight(1f),
                    settings = settings, extension = extension, onFocusChange = { tools.editorFocused = it },
                )
                SymbolRow(tools, value, { value = it }, settings, extension, colors)
            }
        }
    }
}
