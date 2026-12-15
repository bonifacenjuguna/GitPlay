@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.auth

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.FileIconStyle
import com.gitplay.app.data.ThemeMode
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.FileIconPreviewStrip
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting

/**
 * Settings for the GitLab, Bitbucket and Azure DevOps screens. It uses the same groups, rows and switches as the
 * GitHub settings and the same preferences, so a theme or code font chosen here applies everywhere.
 */
@Composable
fun ProviderSettingsScreen(onBack: () -> Unit) {
    val prefs = (LocalContext.current.applicationContext as GitPlayApp).container.prefs
    val theme by prefs.themeMode.collectAsStateWithLifecycle()
    val dynamic by prefs.dynamicColor.collectAsStateWithLifecycle()
    val pureBlack by prefs.pureBlack.collectAsStateWithLifecycle()
    val fileIcons by prefs.fileIconStyle.collectAsStateWithLifecycle()
    val wrap by prefs.wrapLines.collectAsStateWithLifecycle()
    val lineNumbers by prefs.lineNumbers.collectAsStateWithLifecycle()
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val renderMd by prefs.renderMarkdown.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Settings", onBack) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Code font size", style = MaterialTheme.typography.bodyLarge)
                            Text("${"%.1f".format(fontSize)} sp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Slider(value = fontSize, onValueChange = prefs::setCodeFontSize, valueRange = UserPrefs.MIN_FONT_SIZE..UserPrefs.MAX_FONT_SIZE, steps = 15)
                    }
                }
                row { SwitchSetting("Wrap long lines", null, wrap, onChange = prefs::setWrapLines) }
                row { SwitchSetting("Show line numbers", null, lineNumbers, onChange = prefs::setLineNumbers) }
                row { SwitchSetting("Render Markdown files", "Open .md files as formatted text instead of source", renderMd, onChange = prefs::setRenderMarkdown) }
            }
        }
    }
}
