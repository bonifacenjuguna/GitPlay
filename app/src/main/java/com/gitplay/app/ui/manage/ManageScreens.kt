@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.manage

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gitplay.app.AppContainer
import com.gitplay.app.data.AdminRules
import com.gitplay.app.data.Invitation
import com.gitplay.app.data.RepoAdmin
import com.gitplay.app.data.Role
import com.gitplay.app.data.safeCall
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ScreenPadding
import kotlinx.coroutines.launch

private enum class Section(val label: String) {
    PEOPLE("Collaborators"), KEYS("Deploy keys"), TOPICS("Topics"), HOOKS("Webhooks"),
    VARS("Variables"), PROTECT("Branch rules"), TRANSFER("Transfer"),
}

/** Something that needs a yes before it happens. */
private class Ask(val title: String, val text: String, val button: String, val action: suspend () -> Unit)

/** Runs writes one at a time, reports failures, and reloads afterwards. */
private class Runner(
    val busy: Boolean,
    val go: (done: String, block: suspend () -> Unit) -> Unit,
    val ask: (Ask) -> Unit,
)

/** Loads a list, shows progress or the error with a retry, then the content. */
@Composable
private fun <T> Loaded(version: Int, key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(key, version, retry) { result = safeCall { load() } }
    val r = result
    when {
        r == null -> CircularProgressIndicator(Modifier.padding(24.dp))
        r.isFailure -> Column {
            Text(r.exceptionOrNull()?.toUserMessage().orEmpty(), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { result = null; retry++ }) { Text("Try again") }
        }
        else -> content(r.getOrThrow())
    }
}

@Composable
private fun Frame(
    title: String, subtitle: String?, onBack: () -> Unit,
    content: @Composable ColumnScope.(version: Int, runner: Runner) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<Ask?>(null) }
    val go: (String, suspend () -> Unit) -> Unit = { done, block ->
        if (!busy) {
            busy = true
            scope.launch {
                val outcome = safeCall { block() }
                busy = false
                version++
                snackbar.showSnackbar(outcome.fold({ done }, { it.toUserMessage() }))
            }
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { BackTopBar(title, onBack = onBack, subtitle = subtitle) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content(version, Runner(busy, go) { pending = it }) }
    }
    pending?.let { a ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(a.title) },
            text = { Text(a.text) },
            confirmButton = { TextButton(onClick = { pending = null; go("Done") { a.action() } }) { Text(a.button, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Item(title: String, detail: String, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
    HorizontalDivider()
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, problem: String? = null, lines: Int = 1) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = lines == 1, minLines = lines,
        isError = problem != null, supportingText = problem?.let { { Text(it) } }, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, onChange)
    }
}

/** Everything about who and what can reach one repository. */
@Composable
fun ManageRepoScreen(container: AppContainer, owner: String, name: String, onBack: () -> Unit, onGone: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.PEOPLE) }
    val admin = container.repoAdmin
    Frame("Manage repository", "$owner/$name", onBack) { version, runner ->
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Section.entries.forEach { s -> FilterChip(selected = s == section, onClick = { section = s }, label = { Text(s.label) }) }
        }
        when (section) {
            Section.PEOPLE -> People(container, admin, owner, name, version, runner)
            Section.KEYS -> Keys(admin, owner, name, version, runner)
            Section.TOPICS -> Topics(admin, owner, name, version, runner)
            Section.HOOKS -> Hooks(admin, owner, name, version, runner)
            Section.VARS -> Variables(admin, owner, name, version, runner)
            Section.PROTECT -> Protection(admin, owner, name, version, runner)
            Section.TRANSFER -> Transfer(admin, owner, name, runner, onGone)
        }
    }
}

@Composable
private fun People(container: AppContainer, admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var login by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf(Role.WRITE) }
    var organization by remember { mutableStateOf(false) }
    LaunchedEffect(o, n) { organization = safeCall { container.gitHub.repo(o, n).owner.type == "Organization" }.getOrDefault(false) }

    Field(login, { login = it.trim() }, "GitHub username")
    if (organization) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Role.entries.forEach { r -> FilterChip(selected = r == role, onClick = { role = r }, label = { Text(r.label) }) }
        }
        Text(role.hint, style = MaterialTheme.typography.bodySmall)
    } else {
        Text("On a personal repository, collaborators can always read and push.", style = MaterialTheme.typography.bodySmall)
    }
    Button(
        enabled = login.isNotBlank() && !runner.busy,
        onClick = { val who = login; runner.go("Invited $who") { admin.invite(o, n, who, if (organization) role else Role.WRITE); login = "" } },
    ) { Text("Invite") }

    Text("Waiting to accept", style = MaterialTheme.typography.titleMedium)
    Loaded(version, "invites", { admin.invitations(o, n) }) { list ->
        if (list.isEmpty()) Text("No open invitations.")
        list.forEach { i ->
            Item(i.who, Role.from(i.role).label) {
                TextButton(onClick = { runner.ask(Ask("Cancel the invitation?", "${i.who} won’t be able to accept it.", "Cancel invitation") { admin.cancelInvitation(o, n, i.id) }) }) { Text("Cancel invitation") }
            }
        }
    }
    Text("Have access", style = MaterialTheme.typography.titleMedium)
    Loaded(version, "people", { admin.collaborators(o, n) }) { list ->
        list.forEach { c ->
            Item(c.login, c.role.replaceFirstChar { it.uppercase() }) {
                if (!c.login.equals(o, ignoreCase = true)) {
                    if (organization) TextButton(onClick = { val r = role; runner.go("${c.login} is now ${r.label}") { admin.invite(o, n, c.login, r) } }) { Text("Set to ${role.label}") }
                    TextButton(onClick = { runner.ask(Ask("Remove ${c.login}?", "They lose their direct access to $o/$n.", "Remove") { admin.removeCollaborator(o, n, c.login) }) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun Keys(admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var title by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var readOnly by rememberSaveable { mutableStateOf(true) }
    val problem = if (key.isBlank()) null else AdminRules.publicKeyProblem(key)
    Text("A deploy key lets one server reach this repository. Only public keys go here.", style = MaterialTheme.typography.bodySmall)
    Field(title, { title = it }, "Name, for example Build server")
    Field(key, { key = it }, "Public key (ssh-ed25519 …)", problem, lines = 3)
    Toggle("Read only", readOnly) { readOnly = it }
    Button(
        enabled = title.isNotBlank() && key.isNotBlank() && problem == null && !runner.busy,
        onClick = { runner.go("Key added") { admin.addKey(o, n, title.trim(), key, readOnly); title = ""; key = "" } },
    ) { Text("Add key") }
    Loaded(version, "keys", { admin.keys(o, n) }) { list ->
        list.forEach { k ->
            Item(k.title, (if (k.readOnly) "Read only · " else "Can push · ") + k.key.takeLast(24)) {
                TextButton(onClick = { runner.ask(Ask("Remove “${k.title}”?", "Anything using this key loses access.", "Remove") { admin.removeKey(o, n, k.id) }) }) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun Topics(admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var next by rememberSaveable { mutableStateOf("") }
    Loaded(version, "topics", { admin.topics(o, n) }) { topics ->
        val problem = if (next.isEmpty()) null else AdminRules.topicProblem(next)
        Field(next, { next = it.lowercase().replace(' ', '-') }, "New topic", problem)
        Button(
            enabled = next.isNotEmpty() && problem == null && next !in topics && topics.size < 20 && !runner.busy,
            onClick = { val t = next; runner.go("Added $t") { admin.setTopics(o, n, topics + t); next = "" } },
        ) { Text("Add topic") }
        Text("${topics.size} of 20. Tap a topic to remove it.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            topics.forEach { t ->
                InputChip(selected = false, onClick = { runner.go("Removed $t") { admin.setTopics(o, n, topics - t) } }, label = { Text("$t  ✕") })
            }
        }
    }
}

@Composable
private fun Hooks(admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var url by rememberSaveable { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var everything by rememberSaveable { mutableStateOf(false) }
    val problem = if (url.isBlank()) null else AdminRules.webhookProblem(url)
    Field(url, { url = it.trim() }, "Payload address", problem)
    Field(secret, { secret = it }, "Secret (optional)")
    Toggle("Send every event, not only pushes", everything) { everything = it }
    Button(
        enabled = url.isNotBlank() && problem == null && !runner.busy,
        onClick = { runner.go("Webhook added") { admin.addHook(o, n, url, secret, everything); url = ""; secret = "" } },
    ) { Text("Add webhook") }
    Loaded(version, "hooks", { admin.hooks(o, n) }) { list ->
        list.forEach { h ->
            Item(h.url, h.events.joinToString() + if (h.active) "" else " · off") {
                TextButton(onClick = { runner.go("Ping sent") { admin.pingHook(o, n, h.id) } }) { Text("Ping") }
                TextButton(onClick = { runner.ask(Ask("Remove this webhook?", h.url, "Remove") { admin.removeHook(o, n, h.id) }) }) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun Variables(admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var key by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    Loaded(version, "vars", { admin.variables(o, n) }) { list ->
        val problem = if (key.isEmpty()) null else AdminRules.variableNameProblem(key)
        val exists = list.any { it.name.equals(key, ignoreCase = true) }
        Text("Plain settings your workflows read as vars.NAME. Don’t put passwords here.", style = MaterialTheme.typography.bodySmall)
        Field(key, { key = it.trim() }, "Name", problem)
        Field(value, { value = it }, "Value", lines = 2)
        Button(
            enabled = key.isNotEmpty() && value.isNotEmpty() && problem == null && !runner.busy,
            onClick = { val k = key; val v = value; runner.go("Saved $k") { admin.saveVariable(o, n, k, v, exists); key = ""; value = "" } },
        ) { Text(if (exists) "Update" else "Add") }
        list.forEach { item ->
            Item(item.name, item.value.take(200)) {
                TextButton(onClick = { key = item.name; value = item.value }) { Text("Edit") }
                TextButton(onClick = { runner.ask(Ask("Delete ${item.name}?", "Workflows that read it get an empty value.", "Delete") { admin.removeVariable(o, n, item.name) }) }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun Protection(admin: RepoAdmin, o: String, n: String, version: Int, runner: Runner) {
    var review by rememberSaveable { mutableStateOf(true) }
    var admins by rememberSaveable { mutableStateOf(false) }
    Text("Protecting a branch blocks force pushes and deleting it. Private repositories may need a paid GitHub plan.", style = MaterialTheme.typography.bodySmall)
    Toggle("Require one review before merging", review) { review = it }
    Toggle("Apply to administrators too", admins) { admins = it }
    Loaded(version, "branches", { admin.branches(o, n) }) { list ->
        list.forEach { b ->
            Item(b.name, if (b.isProtected) "Protected" else "Not protected") {
                if (b.isProtected) {
                    TextButton(onClick = { runner.ask(Ask("Remove protection from ${b.name}?", "All of its protection rules are removed.", "Remove") { admin.unprotect(o, n, b.name) }) }) { Text("Remove protection") }
                } else {
                    TextButton(onClick = { runner.go("${b.name} is protected") { admin.protect(o, n, b.name, review, admins) } }) { Text("Protect") }
                }
            }
        }
    }
}

@Composable
private fun Transfer(admin: RepoAdmin, o: String, n: String, runner: Runner, onGone: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    var typed by rememberSaveable { mutableStateOf("") }
    Text("Hands the repository to another person or organization. A person has to accept by email; until then nothing moves. You may lose access.")
    Field(target, { target = it.trim() }, "New owner")
    Field(typed, { typed = it }, "Type $o/$n to confirm")
    Button(
        enabled = target.isNotBlank() && !target.equals(o, ignoreCase = true) && typed.trim() == "$o/$n" && !runner.busy,
        onClick = { runner.go("Transfer started") { admin.transfer(o, n, target); typed = ""; onGone() } },
    ) { Text("Transfer repository") }
}

/** Repositories other people have invited you to. */
@Composable
fun InvitationsScreen(container: AppContainer, onBack: () -> Unit, onOpen: (owner: String, name: String) -> Unit) {
    val admin = container.repoAdmin
    Frame("Invitations", null, onBack) { version, runner ->
        Loaded(version, "mine", { admin.myInvitations() }) { list: List<Invitation> ->
            if (list.isEmpty()) Text("No invitations waiting.")
            list.forEach { i ->
                Item(i.repo, "From ${i.who} · ${Role.from(i.role).label}") {
                    TextButton(onClick = { runner.go("Joined ${i.repo}") { admin.answerInvitation(i.id, true) } }) { Text("Accept") }
                    TextButton(onClick = { runner.ask(Ask("Decline ${i.repo}?", "You would need a new invitation to join later.", "Decline") { admin.answerInvitation(i.id, false) }) }) { Text("Decline") }
                    TextButton(onClick = { onOpen(i.repo.substringBefore('/'), i.repo.substringAfter('/')) }) { Text("View") }
                }
            }
        }
    }
}
