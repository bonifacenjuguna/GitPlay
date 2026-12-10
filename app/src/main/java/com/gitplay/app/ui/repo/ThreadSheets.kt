@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhReactions
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.ui.ThreadViewModel
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.edit.SwitchRow

private val REACTIONS = listOf(
    "+1" to "👍", "-1" to "👎", "laugh" to "😄", "hooray" to "🎉",
    "confused" to "😕", "heart" to "❤️", "rocket" to "🚀", "eyes" to "👀",
)

/** Existing reactions as chips (tap to add or remove yours) plus a button to add a new one. */
@Composable
fun ReactionBar(reactions: GhReactions?, onReact: (String) -> Unit, modifier: Modifier = Modifier) {
    var picker by remember { mutableStateOf(false) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        REACTIONS.forEach { (key, emoji) ->
            val n = reactions?.count(key) ?: 0
            if (n > 0) AssistChip(onClick = { onReact(key) }, label = { Text("$emoji $n") })
        }
        Box {
            AssistChip(onClick = { picker = true }, label = { Text("React") })
            DropdownMenu(expanded = picker, onDismissRequest = { picker = false }) {
                REACTIONS.forEach { (key, emoji) ->
                    DropdownMenuItem(text = { Text(emoji) }, onClick = { picker = false; onReact(key) })
                }
            }
        }
    }
}

/** Edit title, description, labels and assignees. */
@Composable
fun EditThreadSheet(vm: ThreadViewModel, issue: GhIssue, canTriage: Boolean, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val people by vm.assignable.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf(issue.title) }
    var body by remember { mutableStateOf(issue.body.orEmpty()) }
    var picked by remember { mutableStateOf(issue.labels.map { it.name }.toSet()) }
    var assigned by remember { mutableStateOf(issue.assignees.map { it.login }.toSet()) }
    LaunchedEffect(Unit) {
        if (canTriage) {
            vm.loadLabels()
            vm.loadAssignable()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Edit ${if (issue.isPull) "pull request" else "issue"}", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                body, { body = it }, label = { Text("Description (Markdown)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (canTriage) {
                Text("Labels", style = MaterialTheme.typography.titleSmall)
                when (val l = labels) {
                    UiState.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    is UiState.Error -> Text(l.message, color = MaterialTheme.colorScheme.error)
                    is UiState.Success -> if (l.data.isEmpty()) Text("This repository has no labels yet.", style = MaterialTheme.typography.bodySmall) else FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        l.data.forEach { label ->
                            FilterChip(
                                selected = label.name in picked,
                                onClick = { picked = if (label.name in picked) picked - label.name else picked + label.name },
                                label = { Text(label.name) },
                            )
                        }
                    }
                }
                Text("Assignees", style = MaterialTheme.typography.titleSmall)
                when (val p = people) {
                    UiState.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    is UiState.Error -> Text(p.message, color = MaterialTheme.colorScheme.error)
                    is UiState.Success -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.data.forEach { user ->
                            FilterChip(
                                selected = user.login in assigned,
                                onClick = { assigned = if (user.login in assigned) assigned - user.login else assigned + user.login },
                                label = { Text(user.login) },
                            )
                        }
                    }
                }
            }
            Button(
                onClick = {
                    vm.edit(
                        title, body,
                        if (canTriage) picked.toList() else issue.labels.map { it.name },
                        if (canTriage) assigned.toList() else issue.assignees.map { it.login },
                        onDismiss,
                    )
                },
                enabled = title.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save") }
        }
    }
}

@Composable
private fun Option(selected: Boolean, title: String, subtitle: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, enabled = enabled, onClick = onClick, role = Role.RadioButton).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Choose a merge method and merge. */
@Composable
fun MergeSheet(vm: ThreadViewModel, repo: GhRepo?, pull: GhPull?, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val methods = buildList {
        if (repo?.allowMergeCommit != false) add("merge")
        if (repo?.allowSquashMerge != false) add("squash")
        if (repo?.allowRebaseMerge != false) add("rebase")
    }.ifEmpty { listOf("merge") }
    var method by remember { mutableStateOf(methods.first()) }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var deleteBranch by remember { mutableStateOf(repo?.deleteBranchOnMerge ?: true) }
    val conflicts = pull?.mergeableState == "dirty"

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Merge pull request", style = MaterialTheme.typography.titleLarge)
            if (conflicts) {
                Text("This branch has conflicts with the base branch. Resolve them on GitHub, then come back.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            } else if (pull?.mergeableState == "blocked") {
                Text("Required reviews or checks may still be pending. GitHub will tell you if it can’t merge.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if ("merge" in methods) Option(method == "merge", "Create a merge commit", "All commits are kept, plus a merge commit.") { method = "merge" }
            if ("squash" in methods) Option(method == "squash", "Squash and merge", "Combine everything into one commit.") { method = "squash" }
            if ("rebase" in methods) Option(method == "rebase", "Rebase and merge", "Replay each commit on the base branch.") { method = "rebase" }
            if (method != "rebase") {
                OutlinedTextField(title, { title = it }, label = { Text("Commit title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(message, { message = it }, label = { Text("Commit message (optional)") }, modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp))
            }
            SwitchRow("Delete the branch afterwards", deleteBranch, { deleteBranch = it }, subtitle = "Only when it lives in this repository and isn’t the default branch.")
            Button(
                onClick = { vm.merge(method, title, message, deleteBranch, onDismiss) },
                enabled = !busy && !conflicts,
                modifier = Modifier.fillMaxWidth(),
            ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Confirm merge") }
        }
    }
}

/** Comment, approve, or request changes. */
@Composable
fun ReviewSheet(vm: ThreadViewModel, onDismiss: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var event by remember { mutableStateOf("COMMENT") }
    var body by remember { mutableStateOf("") }
    val needsBody = event != "APPROVE"

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Review changes", style = MaterialTheme.typography.titleLarge)
            Option(event == "COMMENT", "Comment", "General feedback without approving or blocking.") { event = "COMMENT" }
            Option(event == "APPROVE", "Approve", "Looks good to merge.") { event = "APPROVE" }
            Option(event == "REQUEST_CHANGES", "Request changes", "Something must change before this can merge.") { event = "REQUEST_CHANGES" }
            OutlinedTextField(
                body, { body = it }, label = { Text(if (needsBody) "Review comment" else "Comment (optional)") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Button(
                onClick = { vm.review(event, body, onDismiss) },
                enabled = !busy && (!needsBody || body.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Submit review") }
        }
    }
}
