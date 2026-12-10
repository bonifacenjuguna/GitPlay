package com.gitplay.app.ui.notify

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.WatchedRun
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.notify.RunWatcher
import com.gitplay.app.notify.isFinished

/** What the bell and the "Notify me for this repo" switch do. Screens call this; it never touches the network. */
@Stable
class WatchController internal constructor(
    val prefs: UserPrefs,
    private val appContext: Context,
    val gate: NotificationGate,
) {
    /** Bell tap: start or stop watching an unfinished run. */
    fun toggleRun(owner: String, repo: String, run: GhRun) {
        if (prefs.watchedRuns.value.any { it.runId == run.id }) {
            prefs.unwatch(run.id)
            RunWatcher.sync(appContext)
        } else if (!run.isFinished) {
            gate.require {
                prefs.watch(WatchedRun.from(owner, repo, run, auto = false))
                RunWatcher.sync(appContext)
            }
        }
    }

    fun stopWatching(runId: Long) {
        prefs.unwatch(runId)
        RunWatcher.sync(appContext)
    }

    /**
     * The repository switch. Turning it on also picks up the runs that are already queued or running,
     * so the user doesn't have to wait for the next push to see it work.
     */
    fun setRepo(owner: String, repo: String, on: Boolean, visibleRuns: List<GhRun>) {
        if (!on) {
            prefs.setRepoNotify("$owner/$repo", false)
            // If "all repositories" was covering this one, mute it so switching it off sticks.
            if (prefs.repoScope.value != com.gitplay.app.data.RepoScope.OFF) prefs.muteRepo("$owner/$repo")
            RunWatcher.sync(appContext)
            return
        }
        gate.require {
            prefs.unmuteRepo("$owner/$repo")
            prefs.setRepoNotify("$owner/$repo", true)
            visibleRuns.filterNot { it.isFinished }.forEach { prefs.watch(WatchedRun.from(owner, repo, it, auto = true)) }
            RunWatcher.sync(appContext)
        }
    }
}

@Composable
fun rememberWatchController(prefs: UserPrefs): WatchController {
    val gate = rememberNotificationGate(prefs)
    val context = LocalContext.current.applicationContext
    return remember(prefs, gate) { WatchController(prefs, context, gate) }
}
