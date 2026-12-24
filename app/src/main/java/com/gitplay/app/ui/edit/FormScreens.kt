@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.EditProfileViewModel
import com.gitplay.app.ui.NewPullViewModel
import com.gitplay.app.ui.NewRepoViewModel
import com.gitplay.app.ui.RepoSettingsViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.ScreenPadding


@Composable
private fun FormBody(padding: androidx.compose.foundation.layout.PaddingValues, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
        Spacer(Modifier.size(24.dp))
    }
}

// ---------- New pull request ----------

@Composable
fun NewPullScreen(vm: NewPullViewModel, actions: Actions) {
    val branches by vm.branches.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val compare by vm.compare.collectAsStateWithLifecycle()
    val creating by vm.creating.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val parent by vm.parent.collectAsStateWithLifecycle()
    val toParent by vm.toParent.collectAsStateWithLifecycle()
    val baseNames by vm.baseNames.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val across = toParent && parent != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("New pull request", onBack = actions.back, subtitle = "${vm.owner}/${vm.name}") },
    ) { padding ->
        when (val b = branches) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(b.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> {
                val names = b.data.map { it.name }
                val ahead = (compare as? UiState.Success)?.data
                FormBody(padding) {
                    parent?.let { p ->
                        SwitchRow("Send to ${p.owner.login}/${p.name}", toParent, vm::setToParent, subtitle = "The repository this one was forked from.")
                    }
                    DropdownField("Compare (your changes)", form.head, names, vm::setHead)
                    DropdownField("Into (base branch)", form.base, baseNames, vm::setBase)
                    when (val c = compare) {
                        null -> InfoNote(if (!across && form.head == form.base && form.head.isNotBlank()) "Pick two different branches." else "Choose the branches to compare.")
                        UiState.Loading -> InfoNote("Comparing…")
                        is UiState.Error -> ErrorNote(c.message)
                        is UiState.Success -> InfoNote(
                            when {
                                c.data.aheadBy == 0 -> "Nothing to merge: ${form.head} has no new commits compared with ${form.base}."
                                else -> "${c.data.aheadBy} commit${if (c.data.aheadBy == 1) "" else "s"} ahead" +
                                    (if (c.data.behindBy > 0) ", ${c.data.behindBy} behind" else "") +
                                    " · ${c.data.files.size} file${if (c.data.files.size == 1) "" else "s"} changed"
                            }
                        )
                    }
                    OutlinedTextField(
                        value = form.title,
                        onValueChange = vm::setTitle,
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    OutlinedTextField(
                        value = form.body,
                        onValueChange = vm::setBody,
                        label = { Text("Description (Markdown)") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    SwitchRow("Create as draft", form.draft, vm::setDraft, subtitle = "Draft pull requests can’t be merged until marked ready for review. You can do that from the pull request.")
                    error?.let {
                        ErrorNote(it)
                        TextButton(onClick = { uriHandler.openUri(vm.webUrl()) }) { Text("Open it on GitHub instead") }
                    }
                    Button(
                        onClick = { vm.create { o, n, number -> actions.threadFromEditor(o, n, number) } },
                        enabled = !creating && (ahead == null || ahead.aheadBy > 0),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (creating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create pull request")
                    }
                }
            }
        }
    }
}

// ---------- Repository settings ----------

@Composable
fun RepoSettingsScreen(vm: RepoSettingsViewModel, actions: Actions, onReposChanged: () -> Unit) {
    val repoState by vm.repo.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val branches by vm.branches.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmTrash by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    // null while checking
    var nameOk by remember { mutableStateOf<Boolean?>(true) }
    LaunchedEffect(form.name) {
        nameOk = null
        kotlinx.coroutines.delay(400)
        nameOk = !vm.nameTaken(form.name)
    }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            BackTopBar(
                "Edit repository", onBack = actions.back, subtitle = "${vm.owner}/${vm.name}",
                actions = {
                    TextButton(
                        enabled = !saving && vm.isDirty && nameOk == true && form.name.isNotBlank(),
                        onClick = { vm.save { newName -> onReposChanged(); if (!newName.equals(vm.name, true)) actions.replaceRepo(vm.owner, newName) } },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        when (val r = repoState) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(r.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> FormBody(padding) {
                FormSection("General") {
                    OutlinedTextField(form.name, { v -> vm.update { it.copy(name = v.replace(' ', '-')) } }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        isError = nameOk == false,
                        supportingText = if (nameOk == false) { { Text("You already have a repository with this name.") } } else null)
                    OutlinedTextField(form.description, { v -> vm.update { it.copy(description = v) } }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        form.homepage, { v -> vm.update { it.copy(homepage = v) } }, label = { Text("Website") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        form.topics, { v -> vm.update { it.copy(topics = v) } }, label = { Text("Topics") },
                        supportingText = { Text("Separate with spaces, for example: android compose kotlin") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (branches.isNotEmpty()) {
                        DropdownField("Default branch", form.defaultBranch, branches, { v -> vm.update { it.copy(defaultBranch = v) } })
                    }
                }
                FormSection("Features") {
                    SwitchRow("Issues", form.hasIssues, { v -> vm.update { it.copy(hasIssues = v) } })
                    SwitchRow("Wiki", form.hasWiki, { v -> vm.update { it.copy(hasWiki = v) } })
                    SwitchRow("Projects", form.hasProjects, { v -> vm.update { it.copy(hasProjects = v) } })
                }
                FormSection("Visibility") {
                    SwitchRow(
                        "Private repository", form.isPrivate, { v -> vm.update { it.copy(isPrivate = v) } },
                        subtitle = if (form.isPrivate) "Only you and people you choose can see it." else "Anyone on the internet can see it.",
                    )
                }
                FormSection("Access and integrations") {
                    OutlinedButton(onClick = { actions.manageRepo(vm.owner, vm.name) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Collaborators, keys, webhooks, transfer…")
                    }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp))
                FormSection("Danger zone") {
                    SwitchRow(
                        "Archive repository", form.archived,
                        { v -> if (v) confirmArchive = true else vm.update { it.copy(archived = false) } },
                        subtitle = "Archived repositories are read-only.",
                    )
                    androidx.compose.material3.OutlinedButton(onClick = { confirmTrash = true }, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("Move to trash") }
                    OutlinedButton(onClick = { confirmDelete = true }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                        Text("Delete this repository", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (confirmArchive) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Archive this repository?") },
            text = { Text("It becomes read-only. Tap Save afterwards to apply it. You can unarchive it later.") },
            confirmButton = { TextButton(onClick = { confirmArchive = false; vm.update { it.copy(archived = true) } }) { Text("Archive") } },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Cancel") } },
        )
    }
    if (confirmTrash) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmTrash = false },
            title = { Text("Move ${vm.name} to the trash?") },
            text = { Text("Nothing is lost. The repository is renamed and archived (read-only) until you restore it from Trash. It stays visible to whoever can see it now.") },
            confirmButton = { TextButton(onClick = { confirmTrash = false; vm.moveToTrash { onReposChanged(); actions.leaveRepo() } }) { Text("Move to trash") } },
            dismissButton = { TextButton(onClick = { confirmTrash = false }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        TypeToConfirmDialog(
            title = "Delete ${vm.owner}/${vm.name}?",
            message = "This permanently deletes the repository, its issues and pull requests. It can’t be undone.",
            phrase = "${vm.owner}/${vm.name}",
            confirmLabel = "Delete",
            onConfirm = { confirmDelete = false; vm.delete { onReposChanged(); actions.leaveRepo() } },
            onDismiss = { confirmDelete = false },
        )
    }
}

// ---------- New repository ----------

private val GITIGNORES = listOf("", "Android", "C++", "Dart", "Go", "Java", "Kotlin", "Node", "Python", "Ruby", "Rust", "Swift", "Unity", "VisualStudio")
internal const val CUSTOM_LICENSE = "custom"
internal val LICENSES = listOf("", "mit", "apache-2.0", "gpl-3.0", "agpl-3.0", "lgpl-3.0", "bsd-2-clause", "bsd-3-clause", "mpl-2.0", "unlicense", "cc0-1.0", CUSTOM_LICENSE)

internal fun licenseLabel(key: String) = when (key) {
    "" -> "None"
    "mit" -> "MIT"
    "apache-2.0" -> "Apache 2.0"
    "gpl-3.0" -> "GPL 3.0"
    "agpl-3.0" -> "AGPL 3.0"
    "lgpl-3.0" -> "LGPL 3.0"
    "bsd-2-clause" -> "BSD 2-Clause"
    "bsd-3-clause" -> "BSD 3-Clause"
    "mpl-2.0" -> "Mozilla Public 2.0"
    "unlicense" -> "The Unlicense"
    "cc0-1.0" -> "CC0 1.0"
    CUSTOM_LICENSE -> "Custom…"
    else -> key
}

@Composable
fun NewRepoScreen(vm: NewRepoViewModel, actions: Actions, onCreated: () -> Unit) {
    val form by vm.form.collectAsStateWithLifecycle()
    val orgs by vm.orgs.collectAsStateWithLifecycle()
    val creating by vm.creating.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val owners = listOf("") + orgs.map { it.login }
    val context = androidx.compose.ui.platform.LocalContext.current
    var writingLicense by remember { mutableStateOf(false) }
    if (writingLicense) {
        CustomLicensePage(
            initial = form.customLicense,
            note = "Added to the repository as soon as it is created.",
            confirmLabel = "Use",
            onDismiss = {
                writingLicense = false
                // Leaving without any text means no custom license.
                if (form.customLicense.isBlank()) vm.update { it.copy(license = null) }
            },
            onSave = { text -> writingLicense = false; vm.update { it.copy(customLicense = text) } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("New repository", onBack = actions.back) },
    ) { padding ->
        FormBody(padding) {
            DropdownField("Owner", form.org.orEmpty(), owners, { v -> vm.update { it.copy(org = v.ifBlank { null }) } }, labelFor = { it.ifBlank { "Me (personal account)" } })
            OutlinedTextField(
                form.name, { v -> vm.update { it.copy(name = v.replace(' ', '-')) } },
                label = { Text("Repository name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                form.description, { v -> vm.update { it.copy(description = v) } },
                label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            SwitchRow(
                "Private", form.isPrivate, { v -> vm.update { it.copy(isPrivate = v) } },
                subtitle = if (form.isPrivate) "You choose who can see it." else "Anyone can see it.",
            )
            SwitchRow("Add a README", form.readme, { v -> vm.update { it.copy(readme = v) } })
            DropdownField(".gitignore template", form.gitignore.orEmpty(), GITIGNORES, { v -> vm.update { it.copy(gitignore = v.ifBlank { null }) } }, labelFor = { it.ifBlank { "None" } })
            DropdownField("License", form.license.orEmpty(), LICENSES, { v ->
                vm.update { it.copy(license = v.ifBlank { null }) }
                if (v == CUSTOM_LICENSE) writingLicense = true
            }, labelFor = ::licenseLabel)
            if (form.license == CUSTOM_LICENSE) {
                TextButton(onClick = { writingLicense = true }) {
                    Text(if (form.customLicense.isBlank()) "Write or upload your license" else "Edit your license")
                }
            }
            InfoNote(
                "Creating a repository needs the GitHub App’s Administration permission, and GitHub can restrict apps from creating " +
                    "repositories in personal accounts. If it fails, pick an organization or create it on github.com. " +
                    "To see a new repository here, the app must have access to it (Repository access)."
            )
            error?.let { ErrorNote(it) }
            Button(
                onClick = {
                    vm.create { repo, warning ->
                        if (warning != null) android.widget.Toast.makeText(context, warning, android.widget.Toast.LENGTH_LONG).show()
                        onCreated()
                        actions.replaceRepo(repo.owner.login, repo.name)
                    }
                },
                enabled = !creating && form.name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (creating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create repository")
            }
        }
    }
}

// ---------- Edit profile ----------

@Composable
fun EditProfileScreen(vm: EditProfileViewModel, actions: Actions, onSaved: () -> Unit) {
    val userState by vm.user.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    // vm.isDirty is not observable by itself: reading [form] here is what re-enables Save as you type.
    val canSave = !saving && userState is UiState.Success && form.let { vm.isDirty }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                "Edit profile", onBack = actions.back,
                actions = { TextButton(enabled = canSave, onClick = { vm.save { onSaved(); actions.back() } }) { Text("Save") } },
            )
        },
    ) { padding ->
        when (val u = userState) {
            UiState.Loading -> LoadingState(Modifier.padding(padding))
            is UiState.Error -> ErrorState(u.message, vm::load, Modifier.padding(padding))
            is UiState.Success -> FormBody(padding) {
                OutlinedTextField(form.name, { v -> vm.update { it.copy(name = v) } }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    form.bio, { v -> vm.update { it.copy(bio = v) } }, label = { Text("Bio") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(form.company, { v -> vm.update { it.copy(company = v) } }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(form.location, { v -> vm.update { it.copy(location = v) } }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    form.blog, { v -> vm.update { it.copy(blog = v) } }, label = { Text("Website") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    form.twitter, { v -> vm.update { it.copy(twitter = v) } }, label = { Text("X / Twitter username") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text("Social links (X, Instagram, YouTube, LinkedIn…)", style = MaterialTheme.typography.titleSmall)
                form.links.forEachIndexed { i, link ->
                    OutlinedTextField(
                        link, { v -> vm.update { it.copy(links = it.links.toMutableList().also { l -> l[i] = v }) } },
                        label = { Text("Link ${i + 1}") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        leadingIcon = if (link.contains('.')) { { com.gitplay.app.ui.user.SiteIcon(link) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
                OutlinedButton(onClick = { uriHandler.openUri("https://github.com/settings/profile") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Change profile picture on GitHub")
                }
                error?.let { ErrorNote(it) }
                Button(onClick = { vm.save { onSaved(); actions.back() } }, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save profile")
                }
            }
        }
    }
}
