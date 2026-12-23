@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.local

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gitplay.app.local.LocalRepoStore
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ScreenPadding

/** The repositories that live on this phone. */
@Composable
fun LocalReposScreen(store: LocalRepoStore, onBack: () -> Unit, onOpen: (String) -> Unit) {
    var repos by remember { mutableStateOf(store.list()) }
    var creating by remember { mutableStateOf(false) }
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { repos = store.list() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Local repositories", onBack = onBack, actions = { TextButton(onClick = { creating = true }) { Text("New") } }) },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(horizontal = ScreenPadding)) {
            if (repos.isEmpty()) item {
                Text("Create a repository here, commit as often as you like, and publish only when you’re ready.", Modifier.padding(vertical = 24.dp))
            }
            items(repos, key = { it.id }) { repo ->
                Column(Modifier.fillMaxWidth().clickable { onOpen(repo.id) }.padding(vertical = 12.dp)) {
                    Text(repo.name, style = MaterialTheme.typography.titleMedium)
                    val waiting = repo.commits.size - repo.pushed
                    Text(
                        listOfNotNull(
                            repo.remote ?: "Only on this phone",
                            "${repo.commits.size} commits",
                            if (repo.remote != null && waiting > 0) "$waiting to push" else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        val problem = store.nameProblem(name)
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("New local repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it.trim() }, label = { Text("Name") }, singleLine = true, isError = name.isNotEmpty() && problem != null)
                    if (name.isNotEmpty()) problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(enabled = problem == null, onClick = { creating = false; onOpen(store.create(name).id) }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel") } },
        )
    }
}
