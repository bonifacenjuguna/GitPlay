@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.Provider
import com.gitplay.app.data.ProviderAccount
import com.gitplay.app.ui.components.Avatar
import kotlinx.coroutines.launch

@Composable
private fun providers() = (LocalContext.current.applicationContext as GitPlayApp).container.providers

@Composable
private fun Mark(p: Provider) = Box(Modifier.size(40.dp).clip(CircleShape).background(Color(p.color)), Alignment.Center) {
    Text(p.mark, color = Color.White, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun AccountRow(title: String, subtitle: String, leading: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading()
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Connected GitLab, Bitbucket and Azure DevOps accounts; tap to switch. */
@Composable
fun ProviderAccountRows(skip: String? = null) {
    val store = providers()
    val all by store.accounts.collectAsState()
    all.filter { it.id != skip }.forEach { a ->
        AccountRow(a.name, "${a.provider.label} · ${a.handle}", { Mark(a.provider) }) { store.activate(a.id) }
    }
}

@Composable
fun ProviderButtons() {
    var picked by remember { mutableStateOf<Provider?>(null) }
    Column(Modifier.fillMaxWidth()) {
        Provider.entries.forEach { p -> AccountRow("Continue with ${p.label}", "Sign in with an access token", { Mark(p) }) { picked = p } }
    }
    picked?.let { ConnectSheet(it) { picked = null } }
}

@Composable
private fun ConnectSheet(p: Provider, onDismiss: () -> Unit) {
    val store = providers()
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var extra by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val extraLabel = when (p) { Provider.Bitbucket -> "Atlassian account email"; Provider.Azure -> "Organization name"; else -> null }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Connect ${p.label}", style = MaterialTheme.typography.titleLarge)
            Text("${p.hint}. It is encrypted and kept on this device.", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { uri.openUri(p.tokenPage) }) { Text("Create a token") }
            if (extraLabel != null) OutlinedTextField(extra, { extra = it }, Modifier.fillMaxWidth(), label = { Text(extraLabel) }, singleLine = true)
            OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("Token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryButton(if (busy) "Checking…" else "Connect") {
                if (busy || token.isBlank() || (extraLabel != null && extra.isBlank())) return@PrimaryButton
                busy = true
                error = null
                scope.launch {
                    runCatching { store.connect(p, token.trim(), extra.trim()) }
                        .onSuccess { onDismiss() }
                        .onFailure { error = if (it is IllegalArgumentException) it.message else "Couldn't connect. Check your network and try again." }
                    busy = false
                }
            }
        }
    }
}

/** Home for a non-GitHub account until its repository screens arrive. */
@Composable
fun ProviderHomeScreen(a: ProviderAccount, github: List<com.gitplay.app.data.Account>, onGitHub: (String) -> Unit) {
    val store = providers()
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (a.avatarUrl.isBlank()) Mark(a.provider) else Avatar(a.avatarUrl, 80.dp, openable = false)
            Text(a.name, style = MaterialTheme.typography.headlineSmall)
            Text("${a.provider.label} · ${a.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Connected. Repositories arrive in an upcoming update.", style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Switch account", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
            github.forEach { g ->
                AccountRow(g.name ?: g.login, "GitHub · ${g.login}", { Avatar(g.avatarUrl, 40.dp, openable = false) }) {
                    store.activate(null)
                    onGitHub(g.login)
                }
            }
            ProviderAccountRows(skip = a.id)
            ProviderButtons()
            // With no GitHub account in use this lands on the sign-in screen.
            TextButton(onClick = { store.activate(null) }) { Text("Back to GitHub") }
            TextButton(onClick = { store.remove(a.id) }) { Text("Log out of ${a.handle}", color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** One line on the sign-in screen (its height is fixed); the rest opens in a sheet. */
@Composable
fun OtherPlatforms() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("GitLab, Bitbucket or Azure DevOps") }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
            ProviderAccountRows()
            ProviderButtons()
        }
    }
}
