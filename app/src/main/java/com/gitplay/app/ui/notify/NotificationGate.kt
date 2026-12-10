package com.gitplay.app.ui.notify

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.notify.RunNotifier

/** Opens Android's own notification settings for GitPlay (optionally for one channel). */
fun openSystemNotificationSettings(context: Context, channelId: String? = null) {
    val intent = if (channelId != null) {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }
    intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * The one place that decides whether turning on watching is allowed to proceed.
 *
 * The first time the user asks for a notification, Android 13+ shows its permission dialog. If they say no,
 * what they asked for is still saved (so it works the moment they allow notifications), they get one plain
 * explanation with a shortcut to system settings, and we never ask again on our own.
 */
@Stable
class NotificationGate internal constructor(
    private val prefs: UserPrefs,
    private val context: Context,
) {
    private sealed interface Prompt {
        data class TurnOn(val then: () -> Unit) : Prompt
        data object Blocked : Prompt
    }

    private var prompt by mutableStateOf<Prompt?>(null)
    private var pending: (() -> Unit)? = null
    internal var launchPermissionRequest: () -> Unit = {}

    /** For bells and repository switches: honours the master switch in Settings, then the system permission. */
    fun require(action: () -> Unit) {
        if (!prefs.notificationsEnabled.value) prompt = Prompt.TurnOn(action) else ensurePermission(action)
    }

    /** For the master switch itself: only the system permission matters. */
    fun ensurePermission(action: () -> Unit) {
        if (RunNotifier.canPost(context)) {
            prefs.notifyBlockExplained = false
            action()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pending = action
            launchPermissionRequest()
        } else {
            action() // notifications were switched off in system settings
            explainBlockedOnce()
        }
    }

    internal fun onPermissionResult(granted: Boolean) {
        val action = pending
        pending = null
        if (granted) prefs.notifyBlockExplained = false
        action?.invoke()
        if (!granted) explainBlockedOnce()
    }

    private fun explainBlockedOnce() {
        if (prefs.notifyBlockExplained) return // said it once; no nagging
        prefs.notifyBlockExplained = true
        prompt = Prompt.Blocked
    }

    @Composable
    fun Dialogs() {
        when (val p = prompt) {
            null -> Unit
            is Prompt.TurnOn -> AlertDialog(
                onDismissRequest = { prompt = null },
                title = { Text("Workflow notifications are off") },
                text = { Text("They’re switched off in Settings, so watching a run wouldn’t notify you. Turn them on to continue?") },
                confirmButton = {
                    TextButton(onClick = {
                        prompt = null
                        prefs.setNotificationsEnabled(true)
                        ensurePermission(p.then)
                    }) { Text("Turn on") }
                },
                dismissButton = { TextButton(onClick = { prompt = null }) { Text("Not now") } },
            )
            Prompt.Blocked -> AlertDialog(
                onDismissRequest = { prompt = null },
                title = { Text("Android is blocking notifications") },
                text = {
                    Text(
                        "GitPlay can’t tell you when a run finishes while notifications are blocked. " +
                            "Your choice is saved and starts working as soon as you allow them in Android settings."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        prompt = null
                        openSystemNotificationSettings(context)
                    }) { Text("Open settings") }
                },
                dismissButton = { TextButton(onClick = { prompt = null }) { Text("Not now") } },
            )
        }
    }
}

@Composable
fun rememberNotificationGate(prefs: UserPrefs): NotificationGate {
    val context = LocalContext.current.applicationContext
    val gate = remember(prefs) { NotificationGate(prefs, context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        gate.onPermissionResult(granted)
    }
    SideEffect { gate.launchPermissionRequest = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
    return gate
}
