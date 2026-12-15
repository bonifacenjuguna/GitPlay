@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.gitplay.app.data.cleanGitLabAddress
import com.gitplay.app.data.ProviderAccount
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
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
private fun ConnectSheet(p: Provider, selfHosted: Boolean = false, onDismiss: () -> Unit) {
    val store = providers()
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var extra by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val extraLabel = when (p) { Provider.Bitbucket -> "Atlassian account email"; Provider.Azure -> "Organization name"; else -> null }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (selfHosted) "Connect your GitLab server" else "Connect ${p.label}", style = MaterialTheme.typography.titleLarge)
            Text("${p.hint}. It is encrypted and kept on this device.", style = MaterialTheme.typography.bodyMedium)
            if (selfHosted) OutlinedTextField(
                server, { server = it }, Modifier.fillMaxWidth(), label = { Text("Server address") },
                placeholder = { Text("gitlab.example.com") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            // A self-hosted server has its own token page, so the link waits for a usable address.
            val tokenLink = if (selfHosted) runCatching { cleanGitLabAddress(server) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { "$it/-/user_settings/personal_access_tokens" } else p.tokenPage
            if (tokenLink != null) TextButton(onClick = { uri.openUri(tokenLink) }) { Text("Create a token") }
            if (extraLabel != null) OutlinedTextField(extra, { extra = it }, Modifier.fillMaxWidth(), label = { Text(extraLabel) }, singleLine = true)
            OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("Token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryButton(if (busy) "Checking…" else "Connect") {
                if (busy || token.isBlank() || (extraLabel != null && extra.isBlank()) || (selfHosted && server.isBlank())) return@PrimaryButton
                busy = true
                error = null
                scope.launch {
                    runCatching { store.connect(p, token.trim(), if (selfHosted) server else extra.trim()) }
                        .onSuccess { onDismiss() }
                        .onFailure {
                            error = when {
                                it is IllegalArgumentException -> it.message
                                selfHosted -> "Couldn't reach ${server.trim()}. Check the address, your network, and that the server has a trusted https certificate."
                                else -> "Couldn't connect. Check your network and try again."
                            }
                        }
                    busy = false
                }
            }
        }
    }
}

/** An account's own picture with its platform's small mark beneath it. A null [p] means GitHub. */
@Composable
fun AccountFace(url: String, p: Provider?, size: Dp = 44.dp) = Box(Modifier.size(size + 6.dp)) {
    if (url.isBlank() && p != null) Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)), Alignment.Center) { Logo(p, size / 2) }
    else Avatar(url, size, openable = false)
    Box(Modifier.align(Alignment.BottomEnd).size(21.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), Alignment.Center) {
        if (p != null) Logo(p, 14.dp) else Icon(painterResource(Ic.GitHub), null, Modifier.size(16.dp))
    }
}

/** A non-GitHub account: its repositories, with the same account sheet GitHub uses one tap away. */
@Composable
fun ProviderHomeScreen(
    a: ProviderAccount,
    github: List<com.gitplay.app.data.Account>,
    onGitHub: (String) -> Unit,
    onAddGitHub: () -> Unit,
    onRemoveGitHub: (String) -> Unit,
) {
    val store = providers()
    var sheet by remember(a.id) { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val host = remember(a.id, a.name) { store.host(a) }
    if (settings) {
        BackHandler { settings = false }
        ProviderSettingsScreen { settings = false }
        return
    }
    if (host != null) key(a.id) { HostBrowser(a, host, { sheet = true }, { settings = true }) }
    else Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        Column(Modifier.padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("This saved sign-in can’t be read. Log out and connect again.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { sheet = true }) { Text("Accounts") }
        }
    }
    if (sheet) com.gitplay.app.ui.home.AccountSheet(
        accounts = github,
        activeLogin = null,
        onDismiss = { sheet = false },
        onSwitch = { login -> sheet = false; store.activate(null); onGitHub(login) },
        onAdd = { sheet = false; store.activate(null); onAddGitHub() }, // leave this account first, or the sign-in screen never shows
        onRemove = onRemoveGitHub,
        onSignOut = { sheet = false; store.remove(a.id) },
    )
}

/** Returns the action that signs in with a platform in the browser. Azure DevOps asks for the organization first. */
@Composable
private fun rememberBrowserSignIn(): (Provider) -> Unit {
    val store = providers()
    val uri = LocalUriHandler.current
    var asking by remember { mutableStateOf(false) }
    var organization by rememberSaveable { mutableStateOf("") }
    val problem by store.error.collectAsState()
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Azure DevOps organization") },
        text = { OutlinedTextField(organization, { organization = it.trim() }, singleLine = true, label = { Text("dev.azure.com/…") }) },
        confirmButton = {
            TextButton(enabled = organization.matches(Regex("[A-Za-z0-9][A-Za-z0-9-]*")), onClick = {
                asking = false
                uri.openUri(store.beginOAuth(Provider.Azure, organization))
            }) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )
    problem?.let {
        AlertDialog(
            onDismissRequest = { store.error.value = null },
            title = { Text("Couldn’t sign in") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { store.error.value = null }) { Text("OK") } },
        )
    }
    return { p -> if (p == Provider.Azure) asking = true else uri.openUri(store.beginOAuth(p)) }
}

/** Everything that isn't browser sign-in: GitHub's code flow and each platform's token. */
@Composable
fun OtherWays(onGitHubCode: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Provider?>(null) }
    var hosted by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Other ways to sign in") }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.padding(bottom = 24.dp)) {
            if (onGitHubCode != null) ListItem(
                leadingContent = { Icon(painterResource(Ic.GitHub), null, Modifier.size(24.dp)) },
                headlineContent = { Text("GitHub with a code") },
                supportingContent = { Text("Enter a short code on github.com") },
                modifier = Modifier.clickable { open = false; onGitHubCode() },
            )
            Provider.entries.forEach { p ->
                ListItem(
                    leadingContent = { Logo(p, 24.dp) },
                    headlineContent = { Text("${p.label} with a token") },
                    modifier = Modifier.clickable { open = false; hosted = false; picked = p },
                )
            }
            ListItem(
                leadingContent = { Logo(Provider.GitLab, 24.dp) },
                headlineContent = { Text("Self-hosted GitLab") },
                supportingContent = { Text("Your own server, with a token") },
                modifier = Modifier.clickable { open = false; hosted = true; picked = Provider.GitLab },
            )
        }
    }
    picked?.let { ConnectSheet(it, hosted) { picked = null } }
}

/** The other platforms on the sign-in screen: the same pill and size as GitHub's, one step quieter. */
@Composable
fun ProviderSignInButtons() {
    val signIn = rememberBrowserSignIn()
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Provider.entries.forEach { p ->
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(ink.copy(alpha = 0.08f))
                    .border(1.dp, ink.copy(alpha = 0.12f), CircleShape).clickable(role = Role.Button) { signIn(p) },
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Logo(p, 24.dp)
                Text("Sign in with ${p.label}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
