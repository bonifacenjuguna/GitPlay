@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.edit

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import com.gitplay.app.data.RefName
import com.gitplay.app.data.CommitType
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.CommitForm
import com.gitplay.app.ui.components.ScreenPadding

/** A titled row with a switch on the right. The whole row is tappable. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp)
            .liquidGlass(RoundedCornerShape(22.dp), 22.dp, rememberAmbient())
            .clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** A read-only field that opens a menu of [options]. [labelFor] turns an option into what is shown. */
@Composable
fun DropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    labelFor: (String) -> String = { it },
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = labelFor(value),
            onValueChange = {},
            readOnly = true,
            enabled = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable(enabled = enabled) { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelFor(option)) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

/** Red box used for errors that come back from GitHub when saving. */
@Composable
fun ErrorNote(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

/** Neutral hint box. */
@Composable
fun InfoNote(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FormSection(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        content()
    }
}

@Composable
private fun Choice(selected: Boolean, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Commit message plus "commit to this branch" or "create a new branch (and a pull request)". */
@Composable
fun CommitOptions(
    form: CommitForm,
    onChange: (CommitForm) -> Unit,
    baseBranch: String?,
    messageHint: String,
    modifier: Modifier = Modifier,
) {
    FormSection("Commit", modifier) {
        CommitTypeChips(form.message) { onChange(form.copy(message = it)) }
        OutlinedTextField(
            value = form.message,
            onValueChange = { onChange(form.copy(message = it)) },
            label = { Text("Commit message") },
            placeholder = { Text(messageHint) },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        OutlinedTextField(
            value = form.description,
            onValueChange = { onChange(form.copy(description = it)) },
            label = { Text("Description (optional)") },
            minLines = 2,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        TagField(form.tag, { onChange(form.copy(tag = it)) })
        Column {
            Choice(
                selected = !form.newBranch,
                title = "Commit directly to ${baseBranch ?: "the default branch"}",
                subtitle = "Goes live immediately.",
                onClick = { onChange(form.copy(newBranch = false)) },
            )
            Choice(
                selected = form.newBranch,
                title = "Create a new branch",
                subtitle = "Keeps the original safe and lets you review it in a pull request.",
                onClick = { onChange(form.copy(newBranch = true)) },
            )
        }
        if (form.newBranch) {
            OutlinedTextField(
                value = form.branchName,
                onValueChange = { onChange(form.copy(branchName = it.replace(' ', '-'))) },
                label = { Text("New branch name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(
                title = "Open a pull request next",
                checked = form.openPr,
                onChange = { onChange(form.copy(openPr = it)) },
            )
        }
    }
}

@Composable
fun DiscardDialog(onDiscard: () -> Unit, onStay: () -> Unit, what: String = "changes") {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text("Discard $what?") },
        text = { Text("You haven’t saved yet. Leaving now throws them away.") },
        confirmButton = { TextButton(onClick = onDiscard) { Text("Discard") } },
        dismissButton = { TextButton(onClick = onStay) { Text("Keep editing") } },
    )
}

/** Asks the user to type [phrase] before a destructive action (like deleting a repository). */
@Composable
fun TypeToConfirmDialog(
    title: String,
    message: String,
    phrase: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text("Type $phrase to confirm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            // Faded until the words match, then solid deep red.
            androidx.compose.material3.Button(
                onClick = onConfirm,
                enabled = typed.trim() == phrase,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFFB3141D),
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledContentColor = MaterialTheme.colorScheme.error.copy(alpha = 0.38f),
                ),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Standard padding for the scrolling body of a form screen. */
fun Modifier.formPadding(): Modifier = this.padding(horizontal = ScreenPadding, vertical = 8.dp)

/** One tap puts "feat:", "fix:" and so on in front of the message. */
@Composable
internal fun CommitTypeChips(message: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (type in CommitType.ALL) {
            FilterChip(selected = CommitType.of(message) == type, onClick = { onChange(CommitType.apply(message, type)) }, label = { Text(type) })
        }
    }
}

@Composable
internal fun TagField(tag: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    val problem = if (tag.isBlank()) null else RefName.problem(tag)
    OutlinedTextField(
        value = tag,
        onValueChange = onChange,
        label = { Text("Tag this commit (optional)") },
        placeholder = { Text("v1.0.0") },
        supportingText = problem?.let { { Text(it) } },
        isError = problem != null,
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}
