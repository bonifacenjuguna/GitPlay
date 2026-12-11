@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
    var pickStart by remember { mutableStateOf(false) }
    var pickRefresh by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Settings", onBack) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        ) {
            SettingsGroup("Appearance") {
                row {
                    ChoiceBlock("Theme") {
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
                }
                row {
                    SwitchSetting(
                        "Material You colors",
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Use your wallpaper’s colors instead of the neutral GitPlay palette"
                        else "Requires Android 12 or newer",
                        dynamic,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onChange = prefs::setDynamicColor,
                    )
                }
                row {
                    SwitchSetting("AMOLED black", "Always dark with true black, whatever theme is chosen. Saves battery on OLED screens", pureBlack, onChange = prefs::setPureBlack)
                }
            }

            SettingsGroup("File icons") {
                row {
                    ChoiceBlock(
                        description = when (fileIcons) {
                            FileIconStyle.VIVID -> "Full-color icons for every file type and folder, like VS Code"
                            FileIconStyle.TONAL -> "Soft tinted icons that blend with your theme"
                            FileIconStyle.PLAIN -> "Classic single-color file and folder icons"
                        },
                    ) {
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
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.background) {
                            FileIconPreviewStrip(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp))
                        }
                    }
                }
            }

            SettingsGroup("Code & reading") {
                row {
                    ChoiceBlock {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Code font size", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${"%.1f".format(fontSize)} sp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Slider(
                            value = fontSize,
                            onValueChange = prefs::setCodeFontSize,
                            valueRange = UserPrefs.MIN_FONT_SIZE..UserPrefs.MAX_FONT_SIZE,
                            steps = 15,
                        )
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.background) {
                            Text(
                                "fun greet(name: String) = \"Hello, \$name\"",
                                fontFamily = MonoFont,
                                fontSize = fontSize.sp,
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                            )
                        }
                    }
                }
                row { SwitchSetting("Wrap long lines", null, wrap, onChange = prefs::setWrapLines) }
                row { SwitchSetting("Show line numbers", null, lineNumbers, onChange = prefs::setLineNumbers) }
                row {
                    SwitchSetting("Render Markdown files", "Open .md files as formatted text instead of source", renderMd, onChange = prefs::setRenderMarkdown)
                }
            }

            SettingsGroup("General") {
                row { NavSetting("Start screen", value = startTab.label) { pickStart = true } }
                row {
                    NavSetting(
                        "Auto refresh",
                        subtitle = "Updates issues, pull requests and reviews while the app is open",
                        value = if (autoRefresh <= 0) "Off" else refreshLabel(autoRefresh),
                    ) { pickRefresh = true }
                }
            }

            SettingsGroup(
                "Notifications",
                footer = "Android 13 and newer asks for permission to show notifications the first time you start watching a run. " +
                    "GitPlay only uses it for the runs and repositories you pick. While this switch is off, the bell and " +
                    "“Notify me for this repo” do nothing.",
            ) {
                row {
                    SwitchSetting(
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
                }
                if (blocked) {
                    row {
                        NavSetting(
                            "Android is blocking notifications",
                            subtitle = "Allow them for GitPlay in system settings",
                            external = true,
                            titleColor = MaterialTheme.colorScheme.error,
                        ) { openSystemNotificationSettings(context) }
                    }
                }
                row { NavSetting("Notification settings", "Watching now, filters, quiet hours, sounds") { onOpenNotifications() } }
            }

            SettingsGroup("GitHub") {
                row {
                    NavSetting("Repository access", "Choose which repositories GitPlay can see", external = true) {
                        uriHandler.openUri(installUrl())
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    row {
                        NavSetting("Open GitHub links in GitPlay", "Turn on “github.com” under Open by default", external = true) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    }
                }
                row {
                    NavSetting("GitHub profile settings", "Manage your account on github.com", external = true) {
                        uriHandler.openUri("https://github.com/settings/profile")
                    }
                }
            }

            SettingsGroup("Data & privacy") {
                row { NavSetting("Downloads", "Repository ZIPs saved to this phone") { onOpenDownloads() } }
                row {
                    SettingRow(
                        "Clear recently viewed",
                        subtitle = if (recents.isEmpty()) "Nothing to clear" else "${recents.size} repositories",
                        onClick = { prefs.clearRecents() },
                    )
                }
                row {
                    SettingRow(
                        "Clear search history",
                        subtitle = if (searches.isEmpty()) "Nothing to clear" else "${searches.size} searches",
                        onClick = { prefs.clearSearches() },
                    )
                }
                row {
                    SettingRow(
                        "Clear cached data",
                        subtitle = "${formatSize(cacheBytes)} of saved GitHub responses",
                        onClick = { vm.clearCache() },
                    )
                }
            }
        }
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

private fun refreshLabel(seconds: Int) =
    if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds seconds"
