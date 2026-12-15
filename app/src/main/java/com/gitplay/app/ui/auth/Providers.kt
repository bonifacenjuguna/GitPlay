@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gitplay.app.GitPlayApp
import com.gitplay.app.R
import com.gitplay.app.data.Provider
import com.gitplay.app.data.ProviderAccount
import com.gitplay.app.ui.components.Avatar
import kotlinx.coroutines.launch

@Composable
private fun providers() = (LocalContext.current.applicationContext as GitPlayApp).container.providers

/** The platform's own logo, from the files in drawable-nodpi. */
@Composable
private fun Logo(p: Provider, size: Dp) = Image(
    painterResource(when (p) { Provider.GitLab -> R.drawable.logo_gitlab; Provider.Bitbucket -> R.drawable.logo_bitbucket; Provider.Azure -> R.drawable.logo_azure }),
    null, Modifier.size(size),
)

@Composable
private fun Mark(p: Provider) = Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)), Alignment.Center) {
    Logo(p, 24.dp)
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
    var account by remember(a.id) { mutableStateOf(false) }
    val host = remember(a.id, a.name) { store.host(a) }
    if (host != null && !account) {
        key(a.id) { HostBrowser(host) { account = true } }
        return
    }
    androidx.activity.compose.BackHandler(enabled = account) { account = false }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (a.avatarUrl.isBlank()) Mark(a.provider) else Avatar(a.avatarUrl, 80.dp, openable = false)
            Text(a.name, style = MaterialTheme.typography.headlineSmall)
            Text("${a.provider.label} · ${a.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (host != null) TextButton(onClick = { account = false }) { Text("Back to repositories") }
            else Text("Connected. Repositories arrive in an upcoming update.", style = MaterialTheme.typography.bodyMedium)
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

/** The other platforms on the sign-in screen: the same pill and size as GitHub's, one step quieter. */
@Composable
fun ProviderSignInButtons() {
    var picked by remember { mutableStateOf<Provider?>(null) }
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Provider.entries.forEach { p ->
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(ink.copy(alpha = 0.08f))
                    .border(1.dp, ink.copy(alpha = 0.12f), CircleShape).clickable(role = Role.Button) { picked = p },
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Logo(p, 24.dp)
                Text("Sign in with ${p.label}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    picked?.let { ConnectSheet(it) { picked = null } }
}
