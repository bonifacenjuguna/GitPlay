@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.R
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.ReposState
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.EmptyRepositories
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.LanguageDot
import com.gitplay.app.ui.components.LoadingState
import com.gitplay.app.ui.components.RepoCard
import com.gitplay.app.ui.components.monthYear

@Composable
fun HomeScreen(vm: MainViewModel, onOpenRepo: (GhRepo) -> Unit) {
    val user by vm.user.collectAsStateWithLifecycle()
    val repos by vm.repos.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0) { tab = 0 }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    when (tab) {
                        0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("GitPlay", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text(
                                    "BETA",
                                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                        1 -> Text("Repositories", fontWeight = FontWeight.Bold)
                        else -> Text("Profile", fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(rememberVectorPainter(Icons.Default.Home), null) },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(painterResource(R.drawable.ic_book), null) },
                    label = { Text("Repositories") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(rememberVectorPainter(Icons.Default.Person), null) },
                    label = { Text("Profile") },
                )
            }
        },
    ) { padding ->
        when (tab) {
            0 -> DashboardScreen(user, repos, padding, vm::refresh, onOpenRepo) { tab = 1 }
            1 -> ReposScreen(repos, padding, vm::refresh, onOpenRepo)
            else -> ProfileScreen(user, repos.refreshing, padding, vm::refresh, vm::signOut)
        }
    }
}

// ---------------- Dashboard ----------------

@Composable
private fun DashboardScreen(
    user: UiState<GhUser>,
    repos: ReposState,
    padding: PaddingValues,
    onRefresh: () -> Unit,
    onOpenRepo: (GhRepo) -> Unit,
    onSeeAll: () -> Unit,
) {
    GitPullToRefresh(repos.refreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { WelcomeCard(user, repos.repos.size) }
            when {
                repos.loading -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                repos.error != null && repos.repos.isEmpty() -> item { ErrorState(repos.error, onRefresh) }
                repos.repos.isEmpty() -> item { EmptyRepositories() }
                else -> {
                    val list = repos.repos
                    val privateCount = list.count { it.isPrivate }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard("${list.size}", "Repositories", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.weight(1f))
                            StatCard("${list.size - privateCount}", "Public", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Modifier.weight(1f))
                            StatCard("$privateCount", "Private", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, Modifier.weight(1f))
                        }
                    }
                    val languages = list.mapNotNull { it.language }
                        .groupingBy { it }.eachCount().entries
                        .sortedByDescending { it.value }.take(4)
                    if (languages.isNotEmpty()) {
                        item {
                            Card(
                                Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Top languages", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    languages.forEach { (lang, count) ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            LanguageDot(lang)
                                            Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Recently updated", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = onSeeAll) { Text("See all") }
                        }
                    }
                    items(list.take(5), key = { it.id }) { RepoCard(it, onClick = { onOpenRepo(it) }) }
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(user: UiState<GhUser>, repoCount: Int) {
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (user is UiState.Success) {
                Avatar(user.data.avatarUrl, 60.dp)
                Spacer(Modifier.width(16.dp))
            }
            Column {
                Text("Welcome back", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                val name = (user as? UiState.Success)?.data?.let { it.name ?: it.login } ?: "to GitPlay"
                Text(
                    name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (user is UiState.Success) {
                    Text("@${user.data.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Card(modifier, shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = container, contentColor = content)) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ---------------- Repositories ----------------

@Composable
private fun ReposScreen(repos: ReposState, padding: PaddingValues, onRefresh: () -> Unit, onOpenRepo: (GhRepo) -> Unit) {
    GitPullToRefresh(repos.refreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) {
        when {
            repos.loading -> LoadingState()
            repos.repos.isEmpty() -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (repos.error != null) ErrorState(repos.error, onRefresh, Modifier.padding(top = 64.dp))
                else EmptyRepositories(Modifier.padding(top = 64.dp))
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (repos.error != null) item {
                    Text(repos.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                items(repos.repos, key = { it.id }) { RepoCard(it, onClick = { onOpenRepo(it) }) }
            }
        }
    }
}

// ---------------- Profile ----------------

@Composable
private fun ProfileScreen(
    user: UiState<GhUser>,
    refreshing: Boolean,
    padding: PaddingValues,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var confirm by remember { mutableStateOf(false) }

    GitPullToRefresh(refreshing, onRefresh, Modifier.padding(padding).fillMaxSize()) {
        when (user) {
            UiState.Loading -> LoadingState()
            is UiState.Error -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                ErrorState(user.message, onRefresh, Modifier.padding(top = 64.dp))
            }
            is UiState.Success -> {
                val u = user.data
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Avatar(u.avatarUrl, 112.dp)
                    Spacer(Modifier.size(8.dp))
                    Text(u.name ?: u.login, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("@${u.login}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!u.bio.isNullOrBlank()) {
                        Text(u.bio, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.size(12.dp))
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        InfoRow("Public repositories", "${u.publicRepos}")
                        InfoRow("Followers", "${u.followers}")
                        InfoRow("Following", "${u.following}")
                        InfoRow("Location", u.location)
                        InfoRow("Company", u.company)
                        InfoRow("Website", u.blog)
                        InfoRow("Email", u.email)
                        InfoRow("Joined", monthYear(u.createdAt))
                    }
                    Spacer(Modifier.size(8.dp))
                    OutlinedButton(onClick = { uriHandler.openUri(u.htmlUrl) }, Modifier.fillMaxWidth()) { Text("Open on GitHub") }
                    Button(
                        onClick = { confirm = true },
                        Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) { Text("Sign out") }
                    Text(
                        "GitPlay v0.0.0 Beta",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sign out?") },
            text = { Text("You will need to authorize GitPlay with GitHub again.") },
            confirmButton = { TextButton(onClick = { confirm = false; onSignOut() }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = { Text(value) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
