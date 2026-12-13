package com.gitplay.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.gitplay.app.R
import com.gitplay.app.shortcuts.LaunchLinks

/** Your four newest bookmarked repositories. Tap one to open it. Reads only what is on this device, so it works offline. */
class BookmarksWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, render(context)) }
    }

    companion object {
        private val ROWS = listOf(
            Triple(R.id.row1, R.id.row1_name, R.id.row1_owner),
            Triple(R.id.row2, R.id.row2_name, R.id.row2_owner),
            Triple(R.id.row3, R.id.row3_name, R.id.row3_owner),
            Triple(R.id.row4, R.id.row4_name, R.id.row4_owner),
        )

        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BookmarksWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, render(context))
        }

        private fun render(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_bookmarks)
            val state = WidgetKit.state(context)
            views.setOnClickPendingIntent(R.id.title, WidgetKit.openApp(context))

            val repos = if (state == WidgetState.READY) {
                WidgetKit.container(context)?.prefs?.bookmarks?.value.orEmpty()
                    .filter { it.count { c -> c == '/' } == 1 }
                    .take(ROWS.size)
            } else emptyList()

            val message = when {
                state != WidgetState.READY -> WidgetKit.messageFor(state)
                repos.isEmpty() -> "No bookmarks yet. Bookmark a repository in GitPlay and it shows up here."
                else -> ""
            }
            views.setViewVisibility(R.id.message, if (message.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.message, message)
            if (message.isNotEmpty()) views.setOnClickPendingIntent(R.id.message, WidgetKit.openApp(context))

            ROWS.forEachIndexed { index, (row, name, owner) ->
                val full = repos.getOrNull(index)
                if (full == null) {
                    views.setViewVisibility(row, View.GONE)
                } else {
                    val o = full.substringBefore('/')
                    val n = full.substringAfter('/')
                    views.setViewVisibility(row, View.VISIBLE)
                    views.setTextViewText(name, n)
                    views.setTextViewText(owner, o)
                    views.setOnClickPendingIntent(row, LaunchLinks.pending(context, LaunchLinks.repoUri(o, n)))
                }
            }
            return views
        }
    }
}
