package com.gitplay.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.gitplay.app.GitPlayApp
import kotlinx.coroutines.launch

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
            ACTION_RERUN_PIPELINE -> rerunPipeline(context, app, intent)
            ACTION_LIVE_DISMISSED -> prefs.liveDismissed = true
            ACTION_CANCEL_DOWNLOAD -> com.gitplay.app.ui.downloads.Downloads.cancel(intent.getIntExtra(EXTRA_DOWNLOAD_ID, 0))
            ACTION_RETRY_DOWNLOAD -> com.gitplay.app.ui.downloads.Downloads.retry(context, intent.getIntExtra(EXTRA_DOWNLOAD_ID, 0))
            ACTION_CANCEL_UPLOAD -> app.container.releaseUploader.remove(intent.getLongExtra(EXTRA_UPLOAD_ID, 0L))
            ACTION_RETRY_UPLOAD -> app.container.releaseUploader.retry(intent.getLongExtra(EXTRA_UPLOAD_ID, 0L))
        }
    }

    /** "Re-run" on a failed pipeline notification: starts it again without opening the app. */
    private fun rerunPipeline(context: Context, app: GitPlayApp, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_PIN) ?: return
        val runId = intent.getStringExtra(EXTRA_RUN) ?: return
        val nid = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val pin = app.container.pipelines.pins.value.firstOrNull { it.key == key } ?: return
        val account = app.container.providers.accounts.value.firstOrNull { it.id == pin.accountId } ?: return
        val pending = goAsync()
        val appContext = context.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            val message = try {
                val host = app.container.providers.host(account) ?: throw IllegalStateException("Not signed in")
                com.gitplay.app.data.rerunPipeline(host, pin.repo(), runId, pin.branch)
                RunNotifier.cancel(appContext, nid)
                PipelineWatcher.refreshNow(appContext, force = true)
                "Running ${pin.name} again"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                "Couldn't re-run: ${e.message ?: "unknown error"}"
            } finally {
                pending.finish()
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        private const val ACTION_RERUN_PIPELINE = "com.gitplay.app.RERUN_PIPELINE"
        private const val EXTRA_PIN = "pin"
        private const val EXTRA_RUN = "run"
        private const val ACTION_MUTE_REPO = "com.gitplay.app.MUTE_REPO"
        private const val ACTION_STOP_ALL = "com.gitplay.app.STOP_WATCHING"
        private const val ACTION_LIVE_DISMISSED = "com.gitplay.app.LIVE_DISMISSED"
        private const val ACTION_CANCEL_DOWNLOAD = "com.gitplay.app.CANCEL_DOWNLOAD"
        private const val ACTION_RETRY_DOWNLOAD = "com.gitplay.app.RETRY_DOWNLOAD"
        private const val ACTION_CANCEL_UPLOAD = "com.gitplay.app.CANCEL_UPLOAD"
        private const val ACTION_RETRY_UPLOAD = "com.gitplay.app.RETRY_UPLOAD"
        private const val EXTRA_UPLOAD_ID = "upload_id"
        private const val EXTRA_DOWNLOAD_ID = "download_id"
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

        /** The "Cancel" button on a download's progress notification. */
        fun cancelDownload(context: Context, downloadId: Int): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_CANCEL_DOWNLOAD)
                    .setData(Uri.parse("gitplay://download-cancel/$downloadId")) // one PendingIntent per download
                    .putExtra(EXTRA_DOWNLOAD_ID, downloadId),
            )

        /** The "Try again" button on a failed download's notification. */
        fun retryDownload(context: Context, downloadId: Int): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_RETRY_DOWNLOAD)
                    .setData(Uri.parse("gitplay://download-retry/$downloadId"))
                    .putExtra(EXTRA_DOWNLOAD_ID, downloadId),
            )

        /** The "Cancel" button on an upload's progress notification. */
        fun cancelUpload(context: Context, uploadId: Long): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_CANCEL_UPLOAD)
                    .setData(Uri.parse("gitplay://upload-cancel/$uploadId"))
                    .putExtra(EXTRA_UPLOAD_ID, uploadId),
            )

        /** The "Try again" button on a failed upload's notification. */
        fun retryUpload(context: Context, uploadId: Long): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_RETRY_UPLOAD)
                    .setData(Uri.parse("gitplay://upload-retry/$uploadId"))
                    .putExtra(EXTRA_UPLOAD_ID, uploadId),
            )

        /** The "Re-run" button on a failed pipeline notification. */
        fun rerunPipeline(context: Context, pinKey: String, runId: String, notificationId: Int): PendingIntent =
            broadcast(
                context,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(ACTION_RERUN_PIPELINE)
                    .setData(Uri.parse("gitplay://rerun/${Uri.encode(pinKey)}/${Uri.encode(runId)}")) // one PendingIntent per run
                    .putExtra(EXTRA_PIN, pinKey)
                    .putExtra(EXTRA_RUN, runId)
                    .putExtra(EXTRA_NOTIFICATION_ID, notificationId),
            )

        fun stopAll(context: Context): PendingIntent =
            broadcast(context, Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_STOP_ALL))

        fun liveDismissed(context: Context): PendingIntent =
            broadcast(context, Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_LIVE_DISMISSED))
    }
}
