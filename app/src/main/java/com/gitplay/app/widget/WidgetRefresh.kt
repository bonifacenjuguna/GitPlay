package com.gitplay.app.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gitplay.app.GitPlayApp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

/** Schedules the Work widget's background refresh. Unique work names mean nothing is ever queued twice. */
internal object WidgetRefresh {
    private const val PERIODIC = "gitplay_widget_periodic"
    private const val ONCE = "gitplay_widget_once"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }

    /** Once, as soon as there is a connection. A second tap while one is waiting does nothing. */
    fun refreshNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>().setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? GitPlayApp)?.container ?: return Result.success()
        // Signed out or app-locked: nothing is fetched, and the widget just redraws its message.
        if (WidgetKit.state(applicationContext) != WidgetState.READY) {
            WorkSummaryWidget.update(applicationContext)
            return Result.success()
        }
        val gitHub = container.gitHub
        val login = container.tokenStore.activeLogin.value
        coroutineScope {
            val assigned = async { runCatching { gitHub.searchIssues("is:issue is:open assignee:@me archived:false", 1, 1).second }.getOrNull() }
            val pulls = async { runCatching { gitHub.searchIssues("is:pr is:open author:@me archived:false", 1, 1).second }.getOrNull() }
            val reviews = async { runCatching { gitHub.searchIssues("is:pr is:open review-requested:@me archived:false", 1, 1).second }.getOrNull() }
            WorkSummaryWidget.publish(applicationContext, login, assigned.await(), pulls.await(), reviews.await())
        }
        return Result.success()
    }
}
