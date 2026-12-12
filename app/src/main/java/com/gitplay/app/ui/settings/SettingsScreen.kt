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
import android.widget.Toast
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gitplay.app.data.AppLockTimeout
import com.gitplay.app.ui.lock.Biometrics
import com.gitplay.app.ui.lock.findFragmentActivity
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
    val haptics by prefs.hapticsEnabled.collectAsStateWithLifecycle()
    val lockOn by prefs.appLockEnabled.collectAsStateWithLifecycle()
    val lockTimeout by prefs.lockTimeout.collectAsStateWithLifecycle()
    val hideRecents by prefs.hideInRecents.collectAsStateWithLifecycle()
    val hapticFeedback = LocalHapticFeedback.current
    val gate = rememberNotificationGate(prefs)
    var blocked by remember { mutableStateOf(!RunNotifier.canPost(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { blocked = !RunNotifier.canPost(context) }
    gate.Dialogs()
    var pickStart by remember { mutableStateOf(false) }
    var pickRefresh by remember { mutableStateOf(false) }
    var pickTimeout by remember { mutableStateOf(false) }
    var needsScreenLock by remember { mutableStateOf(false) }
    var resetTarget by remember { mutableStateOf<ResetTarget?>(null) }

    // Turning the lock on or off first asks for the fingerprint / screen lock, which also proves it works before you rely on it.
    val toggleLock: (Boolean) -> Unit = toggle@{ want ->
        val activity = context.findFragmentActivity() ?: return@toggle
        if (want) {
            when (Biometrics.availability(context)) {
                Biometrics.Availability.NOT_SET_UP -> needsScreenLock = true
                Biometrics.Availability.UNAVAILABLE ->
                    Toast.makeText(context, "This phone can’t check a fingerprint, face or screen lock right now", Toast.LENGTH_LONG).show()
                Biometrics.Availability.READY -> Biometrics.prompt(activity, "Turn on app lock", "Confirm it’s you, so you can’t lock yourself out") {
                    if (it == Biometrics.Result.Success) prefs.setAppLockEnabled(true)
                }
            }
        } else {
            Biometrics.prompt(activity, "Turn off app lock", "Confirm it’s you") {
                if (it == Biometrics.Result.Success) prefs.setAppLockEnabled(false)
            }
        }
    }

    // Reset runs here. Erasing everything asks for the lock first, so a borrowed, unlocked phone can’t be wiped by a stranger.
    val runReset: (ResetTarget) -> Unit = { target ->
        val finish = {
            vm.reset(target) {
                if (target == ResetTarget.EVERYTHING) restartApp(context)
                else Toast.makeText(context, target.doneMessage, Toast.LENGTH_SHORT).show()
            }
        }
        val activity = context.findFragmentActivity()
        if (target == ResetTarget.EVERYTHING && lockOn && activity != null) {
            Biometrics.prompt(activity, "Erase everything", "Confirm it’s you") { if (it == Biometrics.Result.Success) finish() }
        } else finish()
    }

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
                        com.gitplay.app.ui.code.CodeBlock(
                            code = "// Preview\nfun greet(name: String) = \"Hello, \$name\"",
                            language = "kotlin",
                            showHeader = false,
                            fontSize = fontSize,
                            collapseAfter = 0,
                        )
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
                    SwitchSetting(
                        "Haptic feedback",
                        "Light vibration on the navigation bar, long-presses and confirmations",
                        haptics,
                        onChange = { on ->
                            prefs.setHapticsEnabled(on)
                            if (on) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress) // a taste of what you just turned on
                        },
                    )
                }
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

            SettingsGroup(
                "Security",
                footer = "Uses your fingerprint or face, with your phone’s PIN, pattern or password as the backup. " +
                    "GitPlay never sees or stores any of them. If your phone’s screen lock is ever removed, the app lock turns itself off so you are never locked out.",
            ) {
                row { SwitchSetting("App lock", "Ask for fingerprint, face or screen lock when you open GitPlay", lockOn, onChange = toggleLock) }
                if (lockOn) {
                    row { NavSetting("Lock the app", value = lockTimeout.label) { pickTimeout = true } }
                    row {
                        SwitchSetting(
                            "Hide in recent apps",
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Show a blank card in the app switcher"
                            else "Show a blank card in the app switcher. Screenshots are blocked while the lock is on",
                            hideRecents,
                            onChange = prefs::setHideInRecents,
                        )
                    }
                }
            }

            DataPrivacyGroup(
                recents = recents.size,
                searches = searches.size,
                cacheBytes = cacheBytes,
                onClearRecents = { prefs.clearRecents() },
                onClearSearches = { prefs.clearSearches() },
                onClearCache = { vm.clearCache() },
            )

            ResetGroups(onPick = { resetTarget = it })
        }
    }

    resetTarget?.let { target ->
        ResetDialog(
            target = target,
            onDismiss = { resetTarget = null },
            onConfirm = { resetTarget = null; runReset(target) },
        )
    }

    if (needsScreenLock) {
        AlertDialog(
            onDismissRequest = { needsScreenLock = false },
            title = { Text("Set up a screen lock first") },
            text = { Text("App lock uses your phone’s fingerprint, face or PIN, pattern or password. Add one in Android’s security settings, then come back and turn it on.") },
            confirmButton = {
                TextButton(onClick = {
                    needsScreenLock = false
                    runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Open security settings") }
            },
            dismissButton = { TextButton(onClick = { needsScreenLock = false }) { Text("Not now") } },
        )
    }

    if (pickTimeout) {
        AlertDialog(
            onDismissRequest = { pickTimeout = false },
            title = { Text("Lock the app") },
            text = {
                Column {
                    AppLockTimeout.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clickable { prefs.setLockTimeout(option); pickTimeout = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = lockTimeout == option, onClick = { prefs.setLockTimeout(option); pickTimeout = false })
                            Text(option.label)
                        }
                    }
                    Text(
                        "Picking a file or signing in through your browser leaves GitPlay for a moment. A short delay keeps those from asking you to unlock again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { pickTimeout = false }) { Text("Close") } },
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

private fun refreshLabel(seconds: Int) =
    if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds seconds"
