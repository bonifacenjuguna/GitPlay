@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.ProjectOwner
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.ProjectsViewModel
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.edit.DropdownField
import kotlinx.coroutines.launch

/**
 * Bottom sheet for starting a project, in the same style as the Create shortcuts in the menu:
 * pick who owns it, name it, say who can see it. GitHub gives it the usual Todo / In Progress / Done board.
 */
@Composable
fun NewProjectSheet(vm: ProjectsViewModel, onDismiss: () -> Unit, onCreated: (projectId: String) -> Unit) {
    val scope = rememberCoroutineScope()
    var owners by remember { mutableStateOf<List<ProjectOwner>>(emptyList()) }
    var loadingOwners by remember { mutableStateOf(true) }
    var owner by remember { mutableStateOf<ProjectOwner?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.owners().fold(
            onSuccess = { owners = it; owner = it.firstOrNull() },
            onFailure = { error = "Couldn’t load your accounts. ${it.toUserMessage()}" },
        )
        loadingOwners = false
    }

    // Open fully, so the Create button is never hidden below the fold of a half-open sheet.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)
                .padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("New project", style = MaterialTheme.typography.titleLarge)
            Text(
                "A board for planning work. It starts with Todo, In Progress and Done columns.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (owners.size > 1) {
                DropdownField(
                    label = "Owner",
                    value = owner?.login.orEmpty(),
                    options = owners.map { it.login },
                    onSelect = { login -> owner = owners.firstOrNull { it.login == login } },
                    labelFor = { login -> if (owners.firstOrNull { it.login == login }?.isOrg == true) "$login · organization" else login },
                )
            }
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description, onValueChange = { description = it }, label = { Text("Short description (optional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Public", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (isPublic) "Anyone on GitHub can see it." else "Only you and the people you share it with.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isPublic, onCheckedChange = { isPublic = it })
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    val chosen = owner ?: return@Button
                    busy = true; error = null
                    scope.launch {
                        vm.create(chosen, title, description, isPublic).fold(
                            onSuccess = onCreated,
                            onFailure = { error = "Couldn’t create the project. ${it.toUserMessage()}" },
                        )
                        busy = false
                    }
                },
                enabled = title.isNotBlank() && owner != null && !busy && !loadingOwners,
                modifier = Modifier.fillMaxWidth(),
            ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create project") }
        }
    }
}
