@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.edit.DropdownField
import kotlinx.coroutines.launch

/** What the drawer's Create section can start without first opening a repository. */
enum class CreateKind(val title: String, val hint: String) {
    ISSUE("New issue", "Which repository is it for?"),
    PULL("New pull request", "Which repository should the pull request go to?"),
    BRANCH("New branch", "Which repository gets the branch?"),
    UPLOAD("Upload files", "Where should the files go?"),
}

/** Step the sheet is on: choosing a repository, filling the small form, or the "done" card for a branch. */
private sealed interface Step {
    data object Pick : Step
    data class Form(val repo: GhRepo) : Step
    data class BranchDone(val repo: GhRepo, val branch: String) : Step
}

/**
 * One bottom sheet for every Create shortcut in the menu: pick a repository (search + recently updated first),
 * then either jump to the full screen (pull request, upload) or finish a short form right here (issue, branch).
 */
@Composable
fun CreateFlowSheet(
    kind: CreateKind,
    repos: List<GhRepo>,
    loading: Boolean,
    main: MainViewModel,
    actions: Actions,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableStateOf<Step>(Step.Pick) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = step is Step.Pick)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        when (val s = step) {
            Step.Pick -> RepoPicker(kind, repos, loading) { repo ->
                when (kind) {
                    CreateKind.PULL -> { onDismiss(); actions.newPull(repo.owner.login, repo.name, null) }
                    CreateKind.UPLOAD -> { onDismiss(); actions.upload(repo.owner.login, repo.name, null, "") }
                    else -> step = Step.Form(repo)
                }
            }
            is Step.Form -> when (kind) {
                CreateKind.ISSUE -> IssueForm(
                    repo = s.repo, main = main,
                    onBack = { step = Step.Pick },
                    onCreated = { number ->
                        onDismiss()
                        actions.thread(s.repo.owner.login, s.repo.name, number)
                    },
                )
                else -> BranchForm(
                    repo = s.repo, main = main,
                    onBack = { step = Step.Pick },
                    onCreated = { branch -> step = Step.BranchDone(s.repo, branch) },
                )
            }
            is Step.BranchDone -> BranchDone(
                repo = s.repo, branch = s.branch,
                onPull = { onDismiss(); actions.newPull(s.repo.owner.login, s.repo.name, s.branch) },
                onEdit = { onDismiss(); actions.editor(s.repo.owner.login, s.repo.name, "", s.branch, "") },
                onOpen = { onDismiss(); actions.repo(s.repo.owner.login, s.repo.name) },
            )
        }
    }
}

// ---------- Step 1: pick a repository ----------

@Composable
private fun RepoPicker(kind: CreateKind, repos: List<GhRepo>, loading: Boolean, onPick: (GhRepo) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    // Archived repositories are read-only, so nothing can be created in them. Issues also need issues enabled.
    val usable = remember(repos, kind) {
        repos.filter { !it.archived && (kind != CreateKind.ISSUE || it.hasIssues) }
            .sortedByDescending { it.pushedAt ?: it.updatedAt ?: "" }
    }
    val shown = remember(usable, query) {
        val q = query.trim()
        if (q.isEmpty()) usable else usable.filter { it.fullName.contains(q, ignoreCase = true) }
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
        Text(kind.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding))
        Text(
            kind.hint, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 2.dp),
        )
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Search your repositories") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp),
        )
        when {
            loading && repos.isEmpty() -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
            shown.isEmpty() -> Text(
                if (repos.isEmpty()) "No repositories yet. Give GitPlay access to one first, then come back."
                else "Nothing matches “${query.trim()}”.",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 20.dp),
            )
            else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(shown, key = { it.id }) { repo ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
                            .clickable { onPick(repo) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Avatar(repo.owner.avatarUrl, 36.dp, openable = false)
                        Column(Modifier.weight(1f)) {
                            Text(repo.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                repo.owner.login, style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (repo.isPrivate) Icon(Icons.Default.Lock, "Private", Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------- Step 2: issue ----------

@Composable
private fun IssueForm(repo: GhRepo, main: MainViewModel, onBack: () -> Unit, onCreated: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormColumn(repo, "New issue", onBack) {
        OutlinedTextField(
            value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = body, onValueChange = { body = it }, label = { Text("Description (Markdown)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = {
                busy = true; error = null
                scope.launch {
                    main.quickCreateIssue(repo, title, body).fold(
                        onSuccess = onCreated,
                        onFailure = { error = "Couldn’t create the issue. ${it.toUserMessage()}" },
                    )
                    busy = false
                }
            },
            enabled = title.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create issue") }
    }
}

// ---------- Step 2: branch ----------

@Composable
private fun BranchForm(repo: GhRepo, main: MainViewModel, onBack: () -> Unit, onCreated: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(repo.defaultBranch) }
    var branches by remember { mutableStateOf(listOf(repo.defaultBranch)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repo.id) { branches = main.quickBranches(repo) }
    FormColumn(repo, "New branch", onBack) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.replace(' ', '-') }, label = { Text("Branch name") },
            placeholder = { Text("feature/my-change") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        DropdownField("Create from", from, branches, { from = it })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = {
                busy = true; error = null
                scope.launch {
                    val branch = name.trim()
                    main.quickCreateBranch(repo, branch, from).fold(
                        onSuccess = { onCreated(branch) },
                        onFailure = { error = "Couldn’t create the branch. ${it.toUserMessage()}" },
                    )
                    busy = false
                }
            },
            enabled = name.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create branch") }
    }
}

/** After a branch exists, the next thing anyone wants is to use it. */
@Composable
private fun BranchDone(repo: GhRepo, branch: String, onPull: () -> Unit, onEdit: () -> Unit, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.Check, null, tint = scheme.primary)
            Text("Branch created", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "$branch is ready in ${repo.fullName}.",
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
        )
        Button(onClick = onPull, modifier = Modifier.fillMaxWidth()) { Text("Open a pull request") }
        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Add or edit a file here") }
        TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text("Open repository") }
    }
}

@Composable
private fun FormColumn(repo: GhRepo, title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
            .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        // The chosen repository, with a way to pick another one.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Ic.Book), null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(repo.fullName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Change", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
        content()
    }
}
