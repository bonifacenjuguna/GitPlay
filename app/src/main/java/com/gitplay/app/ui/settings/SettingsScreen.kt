@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.StartTab
import com.gitplay.app.data.ThemeMode
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhRate
import com.gitplay.app.ui.MainViewModel
import com.gitplay.app.ui.SettingsViewModel
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.notify.RunNotifier
import com.gitplay.app.notify.RunWatcher
import com.gitplay.app.ui.notify.openSystemNotificationSettings
import com.gitplay.app.ui.notify.rememberNotificationGate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
fun SettingsScreen(
    main: MainViewModel,
    vm: SettingsViewModel,
    prefs: UserPrefs,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenNotifications: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val userState by main.user.collectAsStateWithLifecycle()
    val theme by prefs.themeMode.collectAsStateWithLifecycle()
    val dynamic by prefs.dynamicColor.collectAsStateWithLifecycle()
    val pureBlack by prefs.pureBlack.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val lineNumbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    val startTab by prefs.startTab.collectAsStateWithLifecycle()
    val recents by prefs.recents.collectAsStateWithLifecycle()
    val searches by prefs.searches.collectAsStateWithLifecycle()
    val rate by vm.rate.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val notifyOn by prefs.notificationsEnabled.collectAsStateWithLifecycle()
    val watchRequests by prefs.watchRequests.collectAsStateWithLifecycle()
    val gate = rememberNotificationGate(prefs)
    var blocked by remember { mutableStateOf(!RunNotifier.canPost(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { blocked = !RunNotifier.canPost(context) }
    gate.Dialogs()
    var confirmSignOut by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    val user = (userState as? UiState.Success)?.data

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Settings", onBack) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        ) {
            // Account
            if (user != null) {
                Surface(
                    onClick = { onOpenProfile(user.login) },
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth(),
                    shape = androidx.compose.ui.graphics.RectangleShape,
                    color = androidx.compose.ui.graphics.Color.Transparent,
                ) {
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Avatar(user.avatarUrl, 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(user.name ?: user.login, style = MaterialTheme.typography.titleMedium)
                            Text("Signed in as @${user.login}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { confirmSignOut = true }) { Text("Sign out") }
                    }
                }
            }

            Section("Appearance")
            Column(Modifier.padding(horizontal = ScreenPadding)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = theme == mode,
                            onClick = { prefs.setThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
            SwitchRow(
                "Material You colors",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Use your wallpaper’s colors instead of the neutral GitPlay palette"
                else "Requires Android 12 or newer",
                dynamic,
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                onChange = prefs::setDynamicColor,
            )
            SwitchRow("AMOLED black", "True black in dark mode. Saves battery on OLED screens", pureBlack, onChange = prefs::setPureBlack)

            Section("Code & reading")
            Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Code font size", style = MaterialTheme.typography.bodyLarge)
                    Text("${"%.1f".format(fontSize)} sp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = fontSize,
                    onValueChange = prefs::setCodeFontSize,
                    valueRange = UserPrefs.MIN_FONT_SIZE..UserPrefs.MAX_FONT_SIZE,
                    steps = 15,
                )
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        "fun greet(name: String) = \"Hello, \$name\"",
                        fontFamily = MonoFont,
                        fontSize = fontSize.sp,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            SwitchRow("Wrap long lines", null, wrap, onChange = prefs::setWrapLines)
            SwitchRow("Show line numbers", null, lineNumbers, onChange = prefs::setLineNumbers)
            SwitchRow("Render Markdown files", "Open .md files as formatted text instead of source", renderMd, onChange = prefs::setRenderMarkdown)

            Section("General")
            ClickRow("Start screen", startTab.label) { pickStart = true }

            Section("Notifications")
            SwitchRow(
                "Workflow notifications",
                "Tell me when a GitHub Actions run I’m watching finishes",
                notifyOn,
                onChange = { on ->
                    if (on) gate.ensurePermission {
                        prefs.setNotificationsEnabled(true)
                        RunWatcher.sync(context.applicationContext)
                    } else {
                        prefs.setNotificationsEnabled(false)
                        RunWatcher.sync(context.applicationContext)
                    }
                },
            )
            Text(
                "Android 13 and newer asks for permission to show notifications the first time you start watching a run. " +
                    "GitPlay only uses it for the runs and repositories you pick. While this switch is off, the bell and " +
                    "“Notify me for this repo” do nothing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ScreenPadding),
            )
            if (blocked) {
                ClickRow("Android is blocking notifications", "Allow them for GitPlay in system settings", trailingIcon = Ic.OpenNew) {
                    openSystemNotificationSettings(context)
                }
            }
            ClickRow("Notification settings", "Watching now, filters, quiet hours, sounds") { onOpenNotifications() }

            Section("GitHub")
            ClickRow("Repository access", "Choose which repositories GitPlay can see", trailingIcon = Ic.OpenNew) {
                uriHandler.openUri(installUrl())
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ClickRow("Open GitHub links in GitPlay", "Turn on “github.com” under Open by default", trailingIcon = Ic.OpenNew) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
            ClickRow("GitHub profile settings", "Manage your account on github.com", trailingIcon = Ic.OpenNew) {
                uriHandler.openUri("https://github.com/settings/profile")
            }

            Section("Usage")
            RateCard(rate, onRefresh = vm::loadRate)
            val checks = remember(watchRequests) { watchRequests.count { it > System.currentTimeMillis() - 3_600_000L } }
            if (checks > 0) {
                Text(
                    "Run watching made $checks check${if (checks == 1) "" else "s"} in the last hour. " +
                        "Checks that find nothing new don’t use your quota.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
                )
            }

            Section("Data & privacy")
            ClickRow("Clear recently viewed", if (recents.isEmpty()) "Nothing to clear" else "${recents.size} repositories") {
                prefs.clearRecents()
            }
            ClickRow("Clear search history", if (searches.isEmpty()) "Nothing to clear" else "${searches.size} searches") {
                prefs.clearSearches()
            }
            ClickRow("Clear cached data", "${formatSize(cacheBytes)} of saved GitHub responses") { vm.clearCache() }

            Section("About")
            ListItem(
                headlineContent = { Text("GitPlay") },
                supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}") },
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
            Text(
                "Your GitHub token is stored encrypted with the Android Keystore. GitPlay has no analytics or ads; " +
                    "it only talks to GitHub.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = ScreenPadding),
            )
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Recent repositories and search history on this device will be cleared too.") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; main.signOut() }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }

    if (pickStart) {
        AlertDialog(
            onDismissRequest = { pickStart = false },
            title = { Text("Start screen") },
            text = {
                Column {
                    StartTab.entries.forEach { tab ->
                        Row(
                            Modifier.fillMaxWidth().clickable { prefs.setStartTab(tab); pickStart = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = startTab == tab, onClick = { prefs.setStartTab(tab); pickStart = false })
                            Text(tab.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickStart = false }) { Text("Close") } },
        )
    }
}

@Composable
internal fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 24.dp, bottom = 6.dp),
    )
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
}

@Composable
internal fun ClickRow(title: String, subtitle: String?, trailingIcon: Int? = null, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = trailingIcon?.let { icon ->
            { Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
}

@Composable
private fun RateCard(state: UiState<com.gitplay.app.data.model.GhRateLimit>, onRefresh: () -> Unit) {
    Surface(
        modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = androidx.compose.ui.graphics.Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (state) {
                UiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is UiState.Error -> {
                    Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onRefresh) { Text("Try again") }
                }
                is UiState.Success -> {
                    RateRow("GitHub API", state.data.resources.core)
                    RateRow("Search", state.data.resources.search)
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        }
    }
}

@Composable
private fun RateRow(label: String, rate: GhRate) {
    val remaining = rate.remaining.coerceAtLeast(0)
    val fraction = if (rate.limit > 0) remaining.toFloat() / rate.limit else 0f
    val minutes = ((rate.reset * 1000 - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text("$remaining / ${rate.limit} left", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
        }
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        Text("Resets in $minutes min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
