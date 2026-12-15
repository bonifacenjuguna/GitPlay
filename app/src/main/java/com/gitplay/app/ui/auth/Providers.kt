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

/** An account's picture with its platform's mark on the corner. A null [p] means GitHub. */
@Composable
private fun Face(url: String, p: Provider?) = Box(Modifier.size(52.dp)) {
    if (url.isBlank() && p != null) Mark(p) else Avatar(url, 48.dp, openable = false)
    Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), Alignment.Center) {
        if (p != null) Logo(p, 15.dp) else Icon(painterResource(Ic.GitHub), null, Modifier.size(17.dp))
    }
}

@Composable
private fun SwitchRow(name: String, sub: String, face: @Composable () -> Unit, current: Boolean, onClick: () -> Unit) = ListItem(
    leadingContent = face,
    headlineContent = { Text(name, maxLines = 1) },
    supportingContent = { Text(sub, maxLines = 1) },
    trailingContent = if (current) ({ Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge) }) else null,
    modifier = Modifier.clickable(onClick = onClick),
)

@Composable
private fun RowScope.AddChoice(label: String, onClick: () -> Unit, mark: @Composable () -> Unit) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    mark()
    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** A non-GitHub account: its repositories, with the account switcher one tap away. */
@Composable
fun ProviderHomeScreen(a: ProviderAccount, github: List<com.gitplay.app.data.Account>, onGitHub: (String) -> Unit, onAddGitHub: () -> Unit) {
    val store = providers()
    val all by store.accounts.collectAsState()
    var account by remember(a.id) { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Provider?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val host = remember(a.id, a.name) { store.host(a) }
    if (host != null && !account) {
        key(a.id) { HostBrowser(host) { account = true } }
        return
    }
    BackHandler(enabled = account) { account = false }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Accounts") }, navigationIcon = { if (host != null) TextButton(onClick = { account = false }) { Text("Back") } })
    }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            // The account in use comes first.
            all.sortedBy { it.id != a.id }.forEach { p ->
                SwitchRow(p.name, "${p.provider.label} · ${p.handle}", { Face(p.avatarUrl, p.provider) }, p.id == a.id) {
                    if (p.id == a.id) account = false else store.activate(p.id)
                }
            }
            github.forEach { g ->
                SwitchRow(g.name ?: g.login, "GitHub · ${g.login}", { Face(g.avatarUrl, null) }, false) {
                    store.activate(null)
                    onGitHub(g.login)
                }
            }
            if (host == null) Text("Repositories for ${a.provider.label} arrive in an upcoming update.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(Modifier.padding(16.dp))
            Text("Add account", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().padding(8.dp)) {
                AddChoice("GitHub", { store.activate(null); onAddGitHub() }) { Icon(painterResource(Ic.GitHub), null, Modifier.size(40.dp).padding(6.dp)) }
                Provider.entries.forEach { p ->
                    AddChoice(if (p == Provider.Azure) "Azure" else p.label, { picked = p }) { Mark(p) }
                }
            }
            TextButton(onClick = { leaving = true }, Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) {
                Text("Log out of ${a.handle}", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    picked?.let { ConnectSheet(it) { picked = null } }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Log out of ${a.handle}?") },
        text = { Text("Its token is removed from this device.") },
        confirmButton = { TextButton(onClick = { leaving = false; store.remove(a.id) }) { Text("Log out") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Cancel") } },
    )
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
