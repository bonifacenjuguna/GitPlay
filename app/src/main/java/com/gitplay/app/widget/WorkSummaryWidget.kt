package com.gitplay.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.gitplay.app.R
import com.gitplay.app.data.LaunchTarget

/**
 * Three numbers: issues assigned to you, pull requests waiting for your review, and unread workflow results.
 * Tapping a number opens that list. The numbers come from the same GitHub searches Home uses; they are refreshed
 * whenever the app loads them and every 30 minutes in the background while the widget is on a home screen.
 */
class WorkSummaryWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, render(context)) }
        WidgetRefresh.refreshNow(context)
    }

    override fun onEnabled(context: Context) = WidgetRefresh.schedule(context)

    override fun onDisabled(context: Context) = WidgetRefresh.cancel(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) WidgetRefresh.refreshNow(context)
    }

    companion object {
        const val ACTION_REFRESH = "com.gitplay.app.widget.REFRESH_WORK"

        /** Redraws every Work widget on the home screen. */
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WorkSummaryWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, render(context))
        }

        /** Saves fresh counts and redraws. A null count means that search failed, so the old number stays. */
        fun publish(context: Context, login: String?, assigned: Int?, pulls: Int?, reviews: Int?) {
            WidgetData.save(context, login, assigned, pulls, reviews)
            update(context)
        }

        private fun render(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_work)
            val state = WidgetKit.state(context)
            val tiles = intArrayOf(R.id.tile_assigned, R.id.tile_reviews, R.id.tile_unread)

            views.setOnClickPendingIntent(R.id.title, WidgetKit.openApp(context))
            views.setOnClickPendingIntent(
                R.id.refresh,
                PendingIntent.getBroadcast(
                    context, 0,
                    Intent(context, WorkSummaryWidget::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )

            if (state != WidgetState.READY) {
                tiles.forEach { views.setViewVisibility(it, View.GONE) }
                views.setViewVisibility(R.id.message, View.VISIBLE)
                views.setTextViewText(R.id.message, WidgetKit.messageFor(state))
                views.setOnClickPendingIntent(R.id.message, WidgetKit.openApp(context))
                views.setTextViewText(R.id.updated, "")
                return views
            }

            val container = WidgetKit.container(context)
            val counts = WidgetData.load(context, container?.tokenStore?.activeLogin?.value)
            val prefs = container?.prefs
            val marks = prefs?.inboxMarks?.value
            val unread = if (prefs == null || marks == null) null else
                prefs.recentRuns.value.count { marks.isUnread("run-${it.runId}", it.at) && !marks.isCleared("run-${it.runId}", it.at) }

            tiles.forEach { views.setViewVisibility(it, View.VISIBLE) }
            views.setViewVisibility(R.id.message, View.GONE)
            views.setTextViewText(R.id.count_assigned, countLabel(counts.assigned))
            views.setTextViewText(R.id.count_reviews, countLabel(counts.reviews))
            views.setTextViewText(R.id.count_unread, countLabel(unread))
            views.setTextViewText(R.id.updated, WidgetKit.updatedAt(context, counts.at))
            WidgetKit.tap(context, views, R.id.tile_assigned, LaunchTarget.ASSIGNED)
            WidgetKit.tap(context, views, R.id.tile_reviews, LaunchTarget.REVIEWS)
            WidgetKit.tap(context, views, R.id.tile_unread, LaunchTarget.INBOX)
            return views
        }
    }
}
