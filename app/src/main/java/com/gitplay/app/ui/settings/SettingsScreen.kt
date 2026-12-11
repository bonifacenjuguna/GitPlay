@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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
import com.gitplay.app.data.FileIconStyle
import com.gitplay.app.data.UiState
import com.gitplay.app.data.UserPrefs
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
    onOpenDownloads: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val userState by main.user.collectAsStateWithLifecycle()
    val theme by prefs.themeMode.collectAsStateWithLifecycle()
    val dynamic by prefs.dynamicColor.collectAsStateWithLifecycle()
    val pureBlack by prefs.pureBlack.collectAsStateWithLifecycle()
    val fileIcons by prefs.fileIconStyle.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val lineNumbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()
    val startTab by prefs.startTab.collectAsStateWithLifecycle()
    val autoRefresh by prefs.autoRefreshSeconds.collectAsStateWithLifecycle()
    val recents by prefs.recents.collectAsStateWithLifecycle()
    val searches by prefs.searches.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val notifyOn by prefs.notificationsEnabled.collectAsStateWithLifecycle()
    val gate = rememberNotificationGate(prefs)
    var blocked by remember { mutableStateOf(!RunNotifier.canPost(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { blocked = !RunNotifier.canPost(context) }
    gate.Dialogs()
    var confirmSignOut by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var pickRefresh by remember { mutableStateOf(false) }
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
            Column(
                Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("File icons", style = MaterialTheme.typography.bodyLarge)
                Text(
                    when (fileIcons) {
                        FileIconStyle.VIVID -> "Full-color icons for every file type and folder, like VS Code"
                        FileIconStyle.TONAL -> "Soft tinted icons that blend with your theme"
                        FileIconStyle.PLAIN -> "Classic single-color file and folder icons"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    FileIconStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(
                            selected = fileIcons == style,
                            onClick = { prefs.setFileIconStyle(style) },
                            shape = SegmentedButtonDefaults.itemShape(index, FileIconStyle.entries.size),
                            label = { Text(style.label) },
                        )
                    }
                }
                FileIconPreviewStrip(Modifier.fillMaxWidth().padding(top = 4.dp))
            }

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
            ClickRow(
                "Auto refresh",
                (if (autoRefresh <= 0) "Off" else "Every ${refreshLabel(autoRefresh)}") +
                    ". Updates issues, pull requests and reviews while the app is open",
            ) { pickRefresh = true }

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

            Section("Data & privacy")
            ClickRow("Downloads", "Repository ZIPs saved to this phone") { onOpenDownloads() }
            ClickRow("Clear recently viewed", if (recents.isEmpty()) "Nothing to clear" else "${recents.size} repositories") {
                prefs.clearRecents()
            }
            ClickRow("Clear search history", if (searches.isEmpty()) "Nothing to clear" else "${searches.size} searches") {
                prefs.clearSearches()
            }
            ClickRow("Clear cached data", "${formatSize(cacheBytes)} of saved GitHub responses") { vm.clearCache() }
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

    if (pickRefresh) {
        val presets = listOf(0, 15, 30, 60, 120, 300)
        var custom by remember { mutableStateOf(if (autoRefresh in presets) "" else autoRefresh.toString()) }
        val customValue = custom.toIntOrNull()
        val customValid = customValue != null && customValue in UserPrefs.MIN_AUTO_REFRESH..UserPrefs.MAX_AUTO_REFRESH
        AlertDialog(
            onDismissRequest = { pickRefresh = false },
            title = { Text("Auto refresh") },
            text = {
                Column {
                    presets.forEach { seconds ->
                        Row(
                            Modifier.fillMaxWidth().clickable { prefs.setAutoRefreshSeconds(seconds); pickRefresh = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = autoRefresh == seconds, onClick = { prefs.setAutoRefreshSeconds(seconds); pickRefresh = false })
                            Text(if (seconds == 0) "Off" else "Every ${refreshLabel(seconds)}")
                        }
                    }
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.filter(Char::isDigit).take(3) },
                        label = { Text("Custom, in seconds") },
                        supportingText = { Text("${UserPrefs.MIN_AUTO_REFRESH} to ${UserPrefs.MAX_AUTO_REFRESH}. Lower is faster but uses more of GitHub's request limit.") },
                        isError = custom.isNotEmpty() && !customValid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = custom.isEmpty() || customValid,
                    onClick = { if (customValid) prefs.setAutoRefreshSeconds(customValue!!); pickRefresh = false },
                ) { Text(if (custom.isEmpty()) "Close" else "Save") }
            },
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

private fun refreshLabel(seconds: Int) =
    if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds seconds"
