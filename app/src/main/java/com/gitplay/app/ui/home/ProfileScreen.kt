@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.ThemeMode
import com.gitplay.app.data.UiState
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.RowDivider
import com.gitplay.app.ui.components.SectionLabel
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.StatStrip
import com.gitplay.app.ui.components.compactCount
import com.gitplay.app.ui.components.monthYear

@Composable
fun ProfileScreen(vm: MainViewModel, user: UiState<GhUser>, refreshing: Boolean, padding: PaddingValues) {
    val uriHandler = LocalUriHandler.current
    val theme by vm.prefs.themeMode.collectAsStateWithLifecycle()
    val wrap by vm.prefs.wrapLines.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }

    val installUrl = if (BuildConfig.GITHUB_APP_SLUG.isNotBlank()) {
        "https://github.com/apps/${BuildConfig.GITHUB_APP_SLUG}/installations/new"
    } else {
        "https://github.com/settings/installations"
    }

    GitPullToRefresh(refreshing, vm::refresh, Modifier.padding(padding).fillMaxSize()) {
        when (user) {
            UiState.Loading -> SkeletonList()
            is UiState.Error -> ErrorState(user.message, vm::refresh, Modifier.padding(top = 64.dp))
            is UiState.Success -> {
                val u = user.data
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Avatar(u.avatarUrl, 96.dp)
                            Text(u.name ?: u.login, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
                            Text("@${u.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!u.bio.isNullOrBlank()) {
                                Text(
                                    u.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }
                    item {
                        StatStrip(
                            listOf(
                                compactCount(u.publicRepos) to "Public repos",
                                compactCount(u.followers) to "Followers",
                                compactCount(u.following) to "Following",
                            ),
                            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }

                    item { SectionLabel("About") }
                    item { InfoRow("Location", u.location) }
                    item { InfoRow("Company", u.company) }
                    item { InfoRow("Website", u.blog) }
                    item { InfoRow("Email", u.email) }
                    item { InfoRow("Joined", monthYear(u.createdAt)) }

                    item { SectionLabel("Appearance") }
                    item {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = theme == mode,
                                    onClick = { vm.prefs.setThemeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                    }
                    item {
                        ListItem(
                            headlineContent = { Text("Wrap long lines in code") },
                            supportingContent = { Text("Off keeps lines intact and scrolls sideways.") },
                            trailingContent = { Switch(checked = wrap, onCheckedChange = { vm.prefs.setWrapLines(it) }) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }

                    item { SectionLabel("GitHub") }
                    item {
                        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { uriHandler.openUri(u.htmlUrl) }, Modifier.fillMaxWidth()) { Text("Open profile on GitHub") }
                            OutlinedButton(onClick = { uriHandler.openUri(installUrl) }, Modifier.fillMaxWidth()) { Text("Manage repository access") }
                        }
                    }

                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TextButton(onClick = { confirm = true }) {
                                Text("Sign out", color = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                "GitPlay ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sign out?") },
            text = { Text("You'll need to authorize GitPlay with GitHub again. Your favorites on this device will be cleared.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.signOut() }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 24.dp), textAlign = TextAlign.End)
        }
        RowDivider()
    }
}
