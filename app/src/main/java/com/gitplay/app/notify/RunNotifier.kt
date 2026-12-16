package com.gitplay.app.notify

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.gitplay.app.MainActivity
import com.gitplay.app.R
import com.gitplay.app.data.WatchedRun
import com.gitplay.app.data.model.GhRun
import java.util.Calendar

/**
 * Everything that touches the system notification tray.
 *
 * Three channels, so Android's own settings can tune each one:
 *  - Failed runs: high importance, the one you want to hear.
 *  - Finished runs: default importance (passed, cancelled, needs approval).
 *  - Watching progress: low importance, silent; the ongoing "n jobs of m" notification.
 */
object RunNotifier {
    const val CH_FAILED = "runs_failed"
    const val CH_FINISHED = "runs_finished"
    const val CH_WATCHING = "runs_watching"
    const val CH_REVIEWS = "reviews_requested"

    private const val GROUP = "gitplay.runs"
    private const val ID_SUMMARY = 0x67700001
    private const val ID_LIVE = 0x67700002
    private const val ID_TEST = 0x67700003
    private const val ID_RUN_BASE = 0x10000000

    fun notificationId(runId: Long): Int = ID_RUN_BASE + ((runId xor (runId ushr 32)).toInt() and 0x0FFFFFFF)

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_FAILED, "Failed runs", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "A watched workflow run failed, timed out or could not start."
                    enableVibration(true)
                },
                NotificationChannel(CH_FINISHED, "Finished runs", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A watched workflow run passed, was cancelled or needs your approval."
                },
                NotificationChannel(CH_REVIEWS, "Review requests", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Someone asked you to review a pull or merge request on GitLab, Bitbucket or Azure DevOps."
                },
                NotificationChannel(CH_WATCHING, "Watching progress", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "A quiet notification with job progress while runs you watch are in progress."
                    setShowBadge(false)
                },
            )
        )
    }

    /** False when Android blocks us: permission denied on 13+, or notifications switched off for the app. */
    fun canPost(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    internal fun isQuietNow(quiet: com.gitplay.app.data.QuietHours): Boolean {
        val c = Calendar.getInstance()
        return quiet.isQuiet(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE))
    }

    // ---------- Intents ----------

    private fun mutable(flags: Int) = flags or PendingIntent.FLAG_IMMUTABLE

    private fun openRun(context: Context, owner: String, repo: String, runId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("gitplay://run/${Uri.encode(owner)}/${Uri.encode(repo)}/$runId")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(context, 0, intent, mutable(PendingIntent.FLAG_UPDATE_CURRENT))
    }

    internal fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 1, intent, mutable(PendingIntent.FLAG_UPDATE_CURRENT))
    }

    /** Opens a page in a real browser (GitPlay itself claims github.com links, which would loop back here). */
    internal fun openInBrowser(context: Context, url: String): PendingIntent {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val browser = context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .firstOrNull { it != context.packageName }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (browser != null) setPackage(browser)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(context, 2, intent, mutable(PendingIntent.FLAG_UPDATE_CURRENT))
    }

    // ---------- A run finished ----------

    @SuppressLint("MissingPermission") // canPost() is checked first
    fun postFinished(
        context: Context,
        owner: String,
        repo: String,
        run: GhRun,
        result: RunResult,
        failures: List<FailedJob>,
        canMuteRepo: Boolean,
        quiet: com.gitplay.app.data.QuietHours,
    ) {
        if (!canPost(context)) return
        val failed = result.isFailure
        val title = headline(run, result)
        val took = runDurationMillis(run)?.let { formatDuration(it) }
        val commit = run.displayTitle?.takeIf { it.isNotBlank() }
        val shortLine = when {
            failed && failures.isNotEmpty() -> "✕ " + failures.first().line()
            else -> listOfNotNull(commit, took).joinToString(" · ").ifBlank { "$owner/$repo" }
        }
        val big = buildString {
            commit?.let { appendLine(it) }
            if (failures.isNotEmpty()) {
                failures.take(4).forEach { appendLine("✕ ${it.line()}") }
                if (failures.size > 4) appendLine("+${failures.size - 4} more failed jobs")
            }
            val meta = listOfNotNull(run.headBranch, run.event.ifBlank { null }, took).joinToString(" · ")
            if (meta.isNotBlank()) append(meta)
        }.trim()

        val builder = NotificationCompat.Builder(context, if (failed) CH_FAILED else CH_FINISHED)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(context.getColor(R.color.splash_background)) // the brand blue GitPlay already ships
            .setContentTitle(title)
            .setContentText(shortLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big.ifBlank { shortLine }))
            .setSubText("$owner/$repo")
            .setWhen(parseMillis(run.updatedAt) ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setGroup(GROUP)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(openRun(context, owner, repo, run.id))
            .setSilent(isQuietNow(quiet))
        if (run.htmlUrl.isNotBlank()) builder.addAction(0, "GitHub", openInBrowser(context, run.htmlUrl))
        if (canMuteRepo) builder.addAction(0, "Mute repo", NotificationActionReceiver.muteRepo(context, owner, repo, notificationId(run.id)))

        val manager = NotificationManagerCompat.from(context)
        manager.notify(notificationId(run.id), builder.build())
        refreshSummary(context)
    }

    /** With two or more finished-run notifications in the tray, add one expandable summary on top. */
    @SuppressLint("MissingPermission")
    private fun refreshSummary(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val children = nm.activeNotifications.filter { it.id != ID_SUMMARY && it.notification.group == GROUP }
        if (children.size < 2) {
            NotificationManagerCompat.from(context).cancel(ID_SUMMARY)
            return
        }
        val style = NotificationCompat.InboxStyle()
        children.take(6).forEach { sbn ->
            sbn.notification.extras.getCharSequence("android.title")?.let { style.addLine(it) }
        }
        val summary = NotificationCompat.Builder(context, CH_FINISHED)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(context.getColor(R.color.splash_background))
            .setContentTitle("${children.size} workflow runs finished")
            .setStyle(style.setSummaryText("GitPlay"))
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(ID_SUMMARY, summary)
    }

    // ---------- Live progress ----------

    @SuppressLint("MissingPermission")
    fun showWatching(context: Context, runs: List<WatchedRun>) {
        if (runs.isEmpty() || !canPost(context)) {
            cancelLive(context)
            return
        }
        val single = runs.singleOrNull()
        val title = if (single != null) single.label else "Watching ${runs.size} workflow runs"
        fun progressText(r: WatchedRun): String = when {
            r.status == "in_progress" && r.jobsTotal > 0 -> "${r.jobsDone} of ${r.jobsTotal} jobs done"
            r.status == "in_progress" -> "Running"
            else -> "Queued"
        }
        val builder = NotificationCompat.Builder(context, CH_WATCHING)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(context.getColor(R.color.splash_background))
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setDeleteIntent(NotificationActionReceiver.liveDismissed(context))
            .addAction(0, if (single != null) "Stop watching" else "Stop all", NotificationActionReceiver.stopAll(context))
        if (single != null) {
            builder.setContentText("${single.fullName} · ${progressText(single)}")
                .setSubText(single.branch)
                .setContentIntent(openRun(context, single.owner, single.repo, single.runId))
            if (single.status == "in_progress") {
                if (single.jobsTotal > 0) builder.setProgress(single.jobsTotal, single.jobsDone.coerceAtLeast(0), false)
                else builder.setProgress(0, 0, true)
            }
        } else {
            val style = NotificationCompat.InboxStyle()
            runs.take(5).forEach { style.addLine("${it.label} · ${it.repo} · ${progressText(it)}") }
            if (runs.size > 5) style.setSummaryText("+${runs.size - 5} more")
            builder.setContentText(runs.take(2).joinToString(", ") { it.label })
                .setStyle(style)
                .setContentIntent(openApp(context))
        }
        NotificationManagerCompat.from(context).notify(ID_LIVE, builder.build())
    }

    fun cancelLive(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_LIVE)
    }

    fun cancelAll(context: Context) {
        val m = NotificationManagerCompat.from(context)
        m.cancel(ID_LIVE)
        m.cancel(ID_SUMMARY)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.activeNotifications.filter { it.notification.group == GROUP }.forEach { m.cancel(it.id) }
    }

    fun cancel(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
        refreshSummaryAfterCancel(context)
    }

    @SuppressLint("MissingPermission")
    private fun refreshSummaryAfterCancel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val left = nm.activeNotifications.count { it.id != ID_SUMMARY && it.notification.group == GROUP }
        if (left < 2) NotificationManagerCompat.from(context).cancel(ID_SUMMARY)
    }

    // ---------- Test ----------

    /** A sample so people can see (and tune, via the channel settings) what a notification looks like. */
    @SuppressLint("MissingPermission")
    fun postTest(context: Context): Boolean {
        if (!canPost(context)) return false
        val n = NotificationCompat.Builder(context, CH_FINISHED)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(context.getColor(R.color.splash_background))
            .setContentTitle("CI #147 passed")
            .setContentText("Sample notification · this is how finished runs look")
            .setSubText("GitPlay")
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(ID_TEST, n)
        return true
    }
}
