package com.gitplay.app.notify

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gitplay.app.AppContainer
import com.gitplay.app.GitPlayApp
import com.gitplay.app.R
import com.gitplay.app.data.HostRun
import com.gitplay.app.data.PendingReview
import com.gitplay.app.data.PinnedPipeline
import com.gitplay.app.data.PipelineHealth
import com.gitplay.app.data.PipelineSnapshot
import com.gitplay.app.data.ProviderAccount
import com.gitplay.app.data.ReviewHost
import com.gitplay.app.data.WriteHost
import com.gitplay.app.data.GitLabHost
import com.gitplay.app.data.BitbucketHost
import com.gitplay.app.data.AzureHost
import com.gitplay.app.data.pipelineHealth
import com.gitplay.app.data.pipelineRunUrl
import com.gitplay.app.data.pipelineStep
import com.gitplay.app.widget.FailingPipelinesWidget
import com.gitplay.app.widget.PendingReviewsWidget
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Pipeline watch for GitLab, Bitbucket and Azure DevOps: tells you when a pinned repository's pipeline finishes or
 * fails, and keeps the two home screen widgets (Failing pipelines, Pending reviews) fresh.
 *
 *  - A 15-minute sweep (the shortest period WorkManager allows) runs while anything is pinned or one of the widgets
 *    is on a home screen.
 *  - While a pinned pipeline is running, a ~1 minute chain also checks, and it stops by itself once none is running.
 *
 * Same rules as the GitHub run watcher: unique work names, so nothing is ever scheduled twice, and WorkManager is not
 * an exact clock, so a check can be late in Doze or on a battery saver.
 */
object PipelineWatcher {
    private const val SWEEP = "gitplay_pipeline_sweep"
    private const val CHAIN = "gitplay_pipeline_chain"
    private const val ONCE = "gitplay_pipeline_once"
    internal const val KEY_CHAIN = "chain"
    private const val CHAIN_SECONDS = 60L
    private const val RETRY_SECONDS = 300L

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    internal fun widgetsOn(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return listOf(FailingPipelinesWidget::class.java, PendingReviewsWidget::class.java)
            .any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }

    private fun hasWork(context: Context, container: AppContainer): Boolean =
        container.providers.accounts.value.isNotEmpty() && (container.pipelines.pins.value.isNotEmpty() || widgetsOn(context))

    /** Brings the scheduled work in line with the pins and the widgets. Cheap and idempotent: call after any change. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val container = (app as? GitPlayApp)?.container ?: return
        val work = WorkManager.getInstance(app)
        if (hasWork(app, container)) {
            val sweep = PeriodicWorkRequestBuilder<PipelineWorker>(15, TimeUnit.MINUTES).setConstraints(network).build()
            work.enqueueUniquePeriodicWork(SWEEP, ExistingPeriodicWorkPolicy.KEEP, sweep)
        } else {
            work.cancelUniqueWork(SWEEP)
            work.cancelUniqueWork(CHAIN)
        }
    }

    /** One check as soon as there is a connection: after pinning, or from a widget's refresh button. */
    fun refreshNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<PipelineWorker>().setConstraints(network).build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
    }

    internal fun scheduleChain(context: Context, fromChain: Boolean, delaySeconds: Long) {
        val request = OneTimeWorkRequestBuilder<PipelineWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setConstraints(network)
            .setInputData(androidx.work.workDataOf(KEY_CHAIN to true))
            .build()
        // Called from the chain's own worker, a plain REPLACE would cancel ourselves; from elsewhere, one chain is enough.
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            CHAIN, if (fromChain) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, request,
        )
    }
}

class PipelineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? GitPlayApp)?.container ?: return Result.success()
        val fromChain = inputData.getBoolean(PipelineWatcher.KEY_CHAIN, false)
        if (container.providers.accounts.value.isEmpty()) {
            PipelineWatcher.sync(applicationContext)
            return Result.success()
        }
        val poller = PipelinePoller(applicationContext, container)
        val result = poller.pollPipelines()
        if (!fromChain && PipelineWatcher.widgetsOn(applicationContext)) poller.refreshReviews()
        com.gitplay.app.widget.WidgetSync.updateAll(applicationContext)
        if (result.running && container.pipelines.pins.value.isNotEmpty()) {
            PipelineWatcher.scheduleChain(applicationContext, fromChain, if (result.errored) 300L else 60L)
        }
        return Result.success()
    }
}

/** [running]: a pinned pipeline is still going. [errored]: some check could not be made. */
internal class PollResult(val running: Boolean, val errored: Boolean)

/** One round of checking, shared by the notifications and the widgets so they never disagree. */
internal class PipelinePoller(private val context: Context, private val container: AppContainer) {
    private val store = container.pipelines
    private val providers = container.providers
    private val prefs = container.prefs

    suspend fun pollPipelines(): PollResult {
        val accounts = providers.accounts.value.associateBy { it.id }
        store.prune(accounts.keys)
        var running = false
        var errored = false
        for ((accountId, pins) in store.pins.value.groupBy { it.accountId }) {
            val account = accounts[accountId] ?: continue
            val host = providers.host(account) as? WriteHost ?: continue
            for (pin in pins) {
                try {
                    val latest = host.pipelines(pin.repo(), pin.branch).firstOrNull()
                    check(account, pin, latest)
                    if (latest != null && pipelineHealth(latest.status) == PipelineHealth.RUNNING) running = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    errored = true // one repository or a dropped connection must not stop the others
                }
            }
        }
        return PollResult(running, errored)
    }

    private fun check(account: ProviderAccount, pin: PinnedPipeline, latest: HostRun?) {
        val before = store.snapshots.value[pin.key]
        if (latest == null) {
            store.setSnapshot(PipelineSnapshot(pin.key, "", "", "", "", before?.handled.orEmpty(), System.currentTimeMillis()))
            return
        }
        val step = pipelineStep(before?.handled, before != null, latest.id, latest.status)
        store.setSnapshot(PipelineSnapshot(pin.key, latest.id, latest.label, latest.status, latest.date, step.handled, System.currentTimeMillis()))
        val result = step.finished ?: return
        val allowed = when (result) {
            PipelineHealth.PASSED -> prefs.notifyFilter.value.succeeded
            PipelineHealth.FAILED -> prefs.notifyFilter.value.failed
            PipelineHealth.STOPPED -> prefs.notifyFilter.value.cancelled
            else -> false
        }
        if (allowed && prefs.notificationsEnabled.value && RunNotifier.canPost(context)) {
            PipelineNotifier.post(context, account, pin, latest, result, prefs.quietHours.value)
        }
    }

    /** Review requests from every connected account, newest platform first. A platform that fails keeps its old rows. */
    suspend fun refreshReviews() {
        val fresh = ArrayList<PendingReview>()
        var complete = true
        val kept = store.reviews.value
        val markOk = HashSet<String>()

        if (container.tokenStore.get() != null) {
            try {
                container.gitHub.searchIssues("is:pr is:open review-requested:@me archived:false", 1, 8).first.forEach {
                    val repo = it.repositoryUrl.orEmpty().substringAfter("/repos/", "")
                    fresh += PendingReview("GH", repo, it.number.toString(), it.title, it.htmlUrl)
                }
                markOk += "GH"
            } catch (e: CancellationException) { throw e } catch (_: Exception) { complete = false }
        }
        for (account in providers.accounts.value) {
            val host = providers.host(account) ?: continue
            try {
                val threads = when (host) {
                    is GitLabHost -> host.toReview(account.handle)
                    is BitbucketHost -> host.toReview()
                    is AzureHost -> host.toReview()
                    else -> emptyList()
                }
                val links = host as? ReviewHost
                threads.take(8).forEach { t ->
                    val repo = t.repo ?: return@forEach
                    fresh += PendingReview(account.provider.mark, repo.path, t.number, t.title, links?.pullLink(repo, t.number).orEmpty())
                }
                markOk += account.provider.mark
            } catch (e: CancellationException) { throw e } catch (_: Exception) { complete = false }
        }
        // A platform that could not be reached keeps what it had, so a bad connection never empties the widget.
        val merged = if (complete) fresh else fresh + kept.filter { it.mark !in markOk }
        store.setReviews(merged.take(MAX_REVIEWS))
    }

    private companion object { const val MAX_REVIEWS = 20 }
}

internal object PipelineNotifier {
    @SuppressLint("MissingPermission") // RunNotifier.canPost() is checked by the caller
    fun post(context: Context, account: ProviderAccount, pin: PinnedPipeline, run: HostRun, result: PipelineHealth, quiet: com.gitplay.app.data.QuietHours) {
        val kind = when (result) {
            PipelineHealth.PASSED -> RunResult.PASSED
            PipelineHealth.FAILED -> RunResult.FAILED
            else -> RunResult.CANCELLED
        }
        val title = headline("${pin.name} pipeline #${run.label}", pin.branch, kind)
        val url = pipelineRunUrl(account, pin, run.id, run.label)
        val builder = NotificationCompat.Builder(context, if (result == PipelineHealth.FAILED) RunNotifier.CH_FAILED else RunNotifier.CH_FINISHED)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(context.getColor(R.color.splash_background))
            .setContentTitle(title)
            .setContentText("${account.provider.label} · ${pin.path}")
            .setSubText(account.provider.mark)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setGroup("gitplay.pipelines")
            .setContentIntent(RunNotifier.openApp(context))
            .setSilent(RunNotifier.isQuietNow(quiet))
            .addAction(0, "Open on ${account.provider.label}", RunNotifier.openInBrowser(context, url))
        val id = 0x20000000 + ((pin.key + run.id).hashCode() and 0x0FFFFFFF)
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }
}
