package com.gitplay.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gitplay.app.AppContainer
import com.gitplay.app.GitPlayApp
import java.util.concurrent.TimeUnit

/**
 * Decides when GitPlay talks to GitHub on behalf of watched runs.
 *
 *  - A self-rescheduling one-time job ("the chain") checks roughly every minute, but only while at least one
 *    watched run is unfinished. When the last one finishes the chain simply isn't renewed.
 *  - Switching on "Notify me for this repo" also needs to notice runs that haven't started yet, so a
 *    15-minute sweep (the shortest period WorkManager allows) exists while any repository switch is on.
 *    It costs one request per switched-on repository, and 304 answers are free.
 *
 * Both use unique work names, so nothing is ever scheduled twice. WorkManager is not an exact clock:
 * in Doze or on a battery saver checks can run later than the chosen interval.
 */
object RunWatcher {
    private const val CHAIN = "gitplay_run_watch"
    private const val SWEEP = "gitplay_run_sweep"
    internal const val KEY_FAILURES = "failures"
    internal const val KEY_SWEEP = "sweep"

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    internal fun isActive(context: Context, container: AppContainer): Boolean =
        container.prefs.notificationsEnabled.value &&
            container.tokenStore.get() != null &&
            RunNotifier.canPost(context)

    /** Brings the scheduled work in line with the preferences. Cheap and idempotent: call after any change. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val container = (app as? GitPlayApp)?.container ?: return
        val prefs = container.prefs
        val work = WorkManager.getInstance(app)
        val active = isActive(app, container)

        if (active && prefs.watchedRuns.value.isNotEmpty()) {
            work.enqueueUniqueWork(
                CHAIN,
                ExistingWorkPolicy.KEEP,
                chainRequest(prefs.checkFrequency.value.seconds * 1000, failures = 0),
            )
        } else {
            work.cancelUniqueWork(CHAIN)
            RunNotifier.cancelLive(app)
        }

        if (active && (prefs.notifyRepos.value.isNotEmpty() || prefs.repoScope.value != com.gitplay.app.data.RepoScope.OFF)) {
            val sweep = PeriodicWorkRequestBuilder<RunWatchWorker>(15, TimeUnit.MINUTES)
                .setConstraints(network)
                .setInputData(workDataOf(KEY_SWEEP to true))
                .build()
            work.enqueueUniquePeriodicWork(SWEEP, ExistingPeriodicWorkPolicy.KEEP, sweep)
        } else {
            work.cancelUniqueWork(SWEEP)
        }

        if (container.tokenStore.get() == null) RunNotifier.cancelAll(app) // signed out: nothing of the old account stays in the tray
    }

    private fun chainRequest(delayMillis: Long, failures: Int) =
        OneTimeWorkRequestBuilder<RunWatchWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(network)
            .setInputData(workDataOf(KEY_FAILURES to failures))
            .build()

    /** Called by the chain's own worker when it is done: renew the chain only if something is still unfinished. */
    internal fun scheduleNext(context: Context, container: AppContainer, outcome: PollOutcome, failures: Int) {
        if (!isActive(context, container) || container.prefs.watchedRuns.value.isEmpty()) {
            RunNotifier.cancelLive(context)
            return
        }
        val base = container.prefs.checkFrequency.value.seconds
        val (delay, nextFailures) = when (outcome) {
            PollOutcome.Ok -> base * 1000 to 0
            PollOutcome.Failed -> nextDelayMillis(base, failures + 1) to failures + 1
            is PollOutcome.RateLimited -> outcome.delayMillis to failures
        }
        // APPEND_OR_REPLACE: we are still "running" while we enqueue, so a plain REPLACE would cancel ourselves.
        WorkManager.getInstance(context).enqueueUniqueWork(
            CHAIN,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            chainRequest(delay, nextFailures),
        )
    }
}

class RunWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? GitPlayApp)?.container ?: return Result.success()
        val sweep = inputData.getBoolean(RunWatcher.KEY_SWEEP, false)
        val failures = inputData.getInt(RunWatcher.KEY_FAILURES, 0)

        if (!RunWatcher.isActive(applicationContext, container)) {
            RunWatcher.sync(applicationContext)
            return Result.success()
        }

        val outcome = RunPoller(applicationContext, container).poll(sweep)
        if (sweep) {
            // The sweep may have found something to follow: make sure the minute-by-minute chain is running.
            RunWatcher.sync(applicationContext)
        } else {
            RunWatcher.scheduleNext(applicationContext, container, outcome, failures)
        }
        return Result.success()
    }
}
