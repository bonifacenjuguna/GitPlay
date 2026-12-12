package com.gitplay.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * Everything Settings can reset, from one small area to the whole app. Each target says exactly what it touches,
 * so the confirmation can promise it and the row can describe it.
 */
enum class ResetTarget(
    val title: String,
    val subtitle: String,
    val confirmBody: String,
    val confirmLabel: String,
    val doneMessage: String,
    val destructive: Boolean = false,
) {
    APPEARANCE(
        "Appearance", "Theme, Material You, AMOLED black, file icons",
        "Theme goes back to System, Material You and AMOLED black turn off, and file icons return to Vivid.",
        "Reset appearance", "Appearance reset",
    ),
    READING(
        "Code & reading", "Font size, wrapping, line numbers, Markdown",
        "Code font size, line wrapping, line numbers and Markdown rendering go back to their defaults.",
        "Reset reading", "Code & reading reset",
    ),
    GENERAL(
        "General", "Start screen, auto refresh, haptic feedback",
        "The start screen, auto refresh and haptic feedback go back to their defaults.",
        "Reset general", "General settings reset",
    ),
    NOTIFICATIONS(
        "Notifications", "Filters, quiet hours, watched runs, repository switches",
        "Notification filters, quiet hours, check speed and live progress go back to their defaults. " +
            "Every watched run, “Notify me for this repo” switch, scope and muted repository is cleared.",
        "Reset notifications", "Notification settings reset",
    ),
    SECURITY(
        "Security", "Turn off app lock and restore its options",
        "App lock turns off and its options return to their defaults. You can turn it on again at any time.",
        "Reset security", "Security reset",
    ),
    LIBRARY(
        "Bookmarks & history", "Bookmarks, all pins, recent repositories, searches",
        "Your bookmarks, pinned repositories, projects, gists and organizations, recent repositories and search history on this account are removed from this phone. " +
            "Nothing changes on GitHub.",
        "Clear", "Bookmarks and history cleared",
        destructive = true,
    ),
    STATISTICS(
        "Statistics", "Usage numbers, streaks and the activity heatmap",
        "The numbers on the Statistics screen start again from zero. They are counted only on this phone.",
        "Reset statistics", "Statistics reset",
        destructive = true,
    ),
    ALL_SETTINGS(
        "Reset all settings", "Every option above except your data. Stay signed in",
        "Appearance, code & reading, general, notifications and security all go back to their defaults. " +
            "You stay signed in, and your bookmarks, history and statistics are kept.",
        "Reset all settings", "All settings reset",
        destructive = true,
    ),
    EVERYTHING(
        "Erase everything & sign out", "Like a fresh install: accounts, settings, history, statistics, cache",
        "This signs out every account on this phone and removes all settings, bookmarks, history, statistics and cached data, " +
            "then restarts GitPlay. Files you downloaded stay in your Downloads folder. Nothing changes on GitHub.",
        "Erase everything", "",
        destructive = true,
    ),
}

@Composable
internal fun ResetGroups(onPick: (ResetTarget) -> Unit) {
    SettingsGroup(
        "Reset",
        footer = "Each reset only touches the area it names, and asks first. Your repositories and account on GitHub are never changed.",
    ) {
        listOf(
            ResetTarget.APPEARANCE, ResetTarget.READING, ResetTarget.GENERAL, ResetTarget.NOTIFICATIONS,
            ResetTarget.SECURITY, ResetTarget.LIBRARY, ResetTarget.STATISTICS,
        ).forEach { target -> row { NavSetting(target.title, target.subtitle) { onPick(target) } } }
    }
    SettingsGroup("Danger zone") {
        listOf(ResetTarget.ALL_SETTINGS, ResetTarget.EVERYTHING).forEach { target ->
            row { NavSetting(target.title, target.subtitle, titleColor = MaterialTheme.colorScheme.error) { onPick(target) } }
        }
    }
}

@Composable
internal fun ResetDialog(target: ResetTarget, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (target == ResetTarget.ALL_SETTINGS || target == ResetTarget.EVERYTHING) target.title else "Reset ${target.title.lowercase()}?") },
        text = { Text(target.confirmBody) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(target.confirmLabel, color = if (target.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Starts GitPlay again from scratch (used after Erase everything, so no old in-memory state survives). */
internal fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch))
    Runtime.getRuntime().exit(0)
}
