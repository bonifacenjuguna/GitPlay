package com.gitplay.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.gitplay.app.R
import com.gitplay.app.data.LaunchTarget

/** Five buttons in a row: Notifications, Assigned to me, Review requests, New issue and New file. Shows no account data. */
class QuickActionsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_quick)
        WidgetKit.tap(context, views, R.id.action_inbox, LaunchTarget.INBOX)
        WidgetKit.tap(context, views, R.id.action_assigned, LaunchTarget.ASSIGNED)
        WidgetKit.tap(context, views, R.id.action_reviews, LaunchTarget.REVIEWS)
        WidgetKit.tap(context, views, R.id.action_new_issue, LaunchTarget.NEW_ISSUE)
        WidgetKit.tap(context, views, R.id.action_new_file, LaunchTarget.NEW_FILE)
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
