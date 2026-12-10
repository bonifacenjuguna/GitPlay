package com.gitplay.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.gitplay.app.GitPlayApp

/** Handles the buttons on GitPlay's notifications ("Mute repo", "Stop watching") without opening the app. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? GitPlayApp ?: return
        val prefs = app.container.prefs
        when (intent.action) {
            ACTION_MUTE_REPO -> {
                val repo = intent.getStringExtra(EXTRA_REPO) ?: return
                prefs.setRepoNotify(repo, false)
                prefs.muteRepo(repo) // also keeps it out of the "all repositories" scope
                RunWatcher.sync(context.applicationContext)
                RunNotifier.cancel(context, intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
            }
            ACTION_STOP_ALL -> {
                prefs.clearWatched()
                RunWatcher.sync(context.applicationContext)
            }
            ACTION_LIVE_DISMISSED -> prefs.liveDismissed = true
        }
    }

    companion object {
        private const val ACTION_MUTE_REPO = "com.gitplay.app.MUTE_REPO"
        private const val ACTION_STOP_ALL = "com.gitplay.app.STOP_WATCHING"
        private const val ACTION_LIVE_DISMISSED = "com.gitplay.app.LIVE_DISMISSED"
        private const val EXTRA_REPO = "repo"
        private const val EXTRA_NOTIFICATION_ID = "nid"

        private fun broadcast(context: Context, intent: Intent): PendingIntent =
            PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        fun muteRepo(context: Context, owner: String, repo: String, notificationId: Int): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_MUTE_REPO)
                    .setData(Uri.parse("gitplay://mute/${Uri.encode(owner)}/${Uri.encode(repo)}")) // one PendingIntent per repo
                    .putExtra(EXTRA_REPO, "$owner/$repo")
                    .putExtra(EXTRA_NOTIFICATION_ID, notificationId),
            )

        fun stopAll(context: Context): PendingIntent =
            broadcast(context, Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_STOP_ALL))

        fun liveDismissed(context: Context): PendingIntent =
            broadcast(context, Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_LIVE_DISMISSED))
    }
}
