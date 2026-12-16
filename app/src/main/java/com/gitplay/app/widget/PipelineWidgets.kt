package com.gitplay.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.gitplay.app.R
import com.gitplay.app.data.PipelineHealth
import com.gitplay.app.data.PipelineStore
import com.gitplay.app.notify.PipelineWatcher

/** One row of a list widget: a short mark (GL, BB, AZ, GH), a title and a line under it. */
internal class WidgetRow(val mark: String, val markColor: Int, val title: String, val sub: String, val tap: PendingIntent)

internal class WidgetList(
    val title: String, val icon: Int, val count: String, val message: String,
    val rows: List<WidgetRow>, val updated: String, val onTitle: PendingIntent,
)

internal object ListWidgetKit {
    const val ACTION_REFRESH = "com.gitplay.app.widget.REFRESH_PIPELINES"
    const val GREEN = 0xFF2DA44E.toInt()
    const val RED = 0xFFD1242F.toInt()
    const val AMBER = 0xFFBF8700.toInt()
    const val GREY = 0xFF6E7781.toInt()

    private val ROWS = listOf(
        Triple(R.id.row1, R.id.row1_mark, R.id.row1_title), Triple(R.id.row2, R.id.row2_mark, R.id.row2_title),
        Triple(R.id.row3, R.id.row3_mark, R.id.row3_title), Triple(R.id.row4, R.id.row4_mark, R.id.row4_title),
        Triple(R.id.row5, R.id.row5_mark, R.id.row5_title),
    )
    private val SUBS = listOf(R.id.row1_sub, R.id.row2_sub, R.id.row3_sub, R.id.row4_sub, R.id.row5_sub)
    val MAX_ROWS = ROWS.size

    /** Signed out of everything, or the app lock hides account data. Works for provider-only accounts too. */
    fun message(context: Context): String? {
        val container = WidgetKit.container(context) ?: return WidgetKit.messageFor(WidgetState.SIGNED_OUT)
        return when {
            container.tokenStore.get() == null && container.providers.accounts.value.isEmpty() -> WidgetKit.messageFor(WidgetState.SIGNED_OUT)
            container.prefs.appLockEnabled.value -> WidgetKit.messageFor(WidgetState.LOCKED)
            else -> null
        }
    }

    fun refreshIntent(context: Context, cls: Class<*>): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, cls).setAction(ACTION_REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Opens a request in whatever handles its link. Each row has its own request code so rows never share an intent. */
    fun openLink(context: Context, url: String, code: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 100 + code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun render(context: Context, cls: Class<*>, list: WidgetList): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_list)
        v.setImageViewResource(R.id.title_icon, list.icon)
        v.setTextViewText(R.id.title_text, list.title)
        v.setTextViewText(R.id.title_count, list.count)
        v.setOnClickPendingIntent(R.id.title, list.onTitle)
        v.setOnClickPendingIntent(R.id.refresh, refreshIntent(context, cls))
        v.setViewVisibility(R.id.message, if (list.message.isEmpty()) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.message, list.message)
        if (list.message.isNotEmpty()) v.setOnClickPendingIntent(R.id.message, list.onTitle)
        ROWS.forEachIndexed { i, (row, mark, title) ->
            val r = list.rows.getOrNull(i)
            if (r == null) {
                v.setViewVisibility(row, View.GONE)
            } else {
                v.setViewVisibility(row, View.VISIBLE)
                v.setTextViewText(mark, r.mark)
                v.setTextColor(mark, r.markColor)
                v.setTextViewText(title, r.title)
                v.setTextViewText(SUBS[i], r.sub)
                v.setOnClickPendingIntent(row, r.tap)
            }
        }
        v.setTextViewText(R.id.updated, list.updated)
        return v
    }

    fun update(context: Context, cls: Class<*>, list: WidgetList) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, cls))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, render(context, cls, list))
    }

    fun empty(context: Context, title: String, icon: Int, message: String) =
        WidgetList(title, icon, "", message, emptyList(), "", WidgetKit.openApp(context))
}

/** Pinned pipelines that are red right now, one row each. Reads only what the last check saved on this device. */
class FailingPipelinesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = ListWidgetKit.render(context, FailingPipelinesWidget::class.java, content(context))
        ids.forEach { manager.updateAppWidget(it, views) }
        PipelineWatcher.refreshNow(context)
    }

    override fun onEnabled(context: Context) = PipelineWatcher.sync(context)
    override fun onDisabled(context: Context) = PipelineWatcher.sync(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ListWidgetKit.ACTION_REFRESH) PipelineWatcher.refreshNow(context, force = true)
    }

    companion object {
        fun update(context: Context) = ListWidgetKit.update(context, FailingPipelinesWidget::class.java, content(context))

        private fun content(context: Context): WidgetList {
            val title = context.getString(R.string.widget_failing_name)
            ListWidgetKit.message(context)?.let { return ListWidgetKit.empty(context, title, R.drawable.ic_check_circle, it) }
            val store: PipelineStore = WidgetKit.container(context)?.pipelines
                ?: return ListWidgetKit.empty(context, title, R.drawable.ic_check_circle, WidgetKit.messageFor(WidgetState.SIGNED_OUT))
            val accounts = WidgetKit.container(context)?.providers?.accounts?.value.orEmpty().associateBy { it.id }
            val pins = store.pins.value
            val shots = store.snapshots.value
            if (pins.isEmpty()) return ListWidgetKit.empty(context, title, R.drawable.ic_check_circle, "Nothing pinned yet. Pin a repository from its menu, then its pipeline shows up here when it fails.")
            val failing = pins.filter { shots[it.key]?.health == PipelineHealth.FAILED }
            val newest = shots.values.maxOfOrNull { it.checkedAt } ?: 0L
            val rows = failing.take(ListWidgetKit.MAX_ROWS).mapIndexed { i, pin ->
                val s = shots.getValue(pin.key)
                val account = accounts[pin.accountId]
                val mark = account?.provider?.mark.orEmpty()
                val link = account?.let { com.gitplay.app.data.pipelineRunUrl(it, pin, s.runId, s.label) }.orEmpty()
                WidgetRow(
                    mark, ListWidgetKit.RED, pin.name,
                    listOf("#${s.label}", pin.branch, s.date).filter { it.isNotBlank() }.joinToString(" · "),
                    if (link.startsWith("https://") && s.runId.isNotBlank()) ListWidgetKit.openLink(context, link, i) else WidgetKit.openApp(context),
                )
            }
            val message = when {
                shots.isEmpty() -> "Checking your pipelines…"
                failing.isEmpty() -> "All ${pins.size} watched pipelines are passing or still running."
                else -> ""
            }
            return WidgetList(
                title, R.drawable.ic_check_circle, if (failing.isEmpty()) "" else "${failing.size} of ${pins.size}",
                message, rows, WidgetKit.updatedAt(context, newest), WidgetKit.openApp(context),
            )
        }
    }
}

/** Review requests waiting for you, from GitHub and every connected GitLab, Bitbucket and Azure DevOps account. */
class PendingReviewsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = ListWidgetKit.render(context, PendingReviewsWidget::class.java, content(context))
        ids.forEach { manager.updateAppWidget(it, views) }
        PipelineWatcher.refreshNow(context)
    }

    override fun onEnabled(context: Context) = PipelineWatcher.sync(context)
    override fun onDisabled(context: Context) = PipelineWatcher.sync(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ListWidgetKit.ACTION_REFRESH) PipelineWatcher.refreshNow(context, force = true)
    }

    companion object {
        fun update(context: Context) = ListWidgetKit.update(context, PendingReviewsWidget::class.java, content(context))

        private fun content(context: Context): WidgetList {
            val title = context.getString(R.string.widget_pending_name)
            ListWidgetKit.message(context)?.let { return ListWidgetKit.empty(context, title, R.drawable.ic_menu_review, it) }
            val store = WidgetKit.container(context)?.pipelines
                ?: return ListWidgetKit.empty(context, title, R.drawable.ic_menu_review, WidgetKit.messageFor(WidgetState.SIGNED_OUT))
            val reviews = store.reviews.value
            val rows = reviews.take(ListWidgetKit.MAX_ROWS).mapIndexed { i, r ->
                WidgetRow(
                    r.mark, ListWidgetKit.AMBER, r.title.ifBlank { "Untitled" },
                    listOf(r.repo, if (r.number.isBlank()) "" else "#${r.number}").filter { it.isNotBlank() }.joinToString(" · "),
                    if (r.url.startsWith("https://")) ListWidgetKit.openLink(context, r.url, i) else WidgetKit.openApp(context),
                )
            }
            val message = if (store.reviewsAt == 0L) "Checking your review requests…" else if (reviews.isEmpty()) "Nothing is waiting for your review." else ""
            return WidgetList(
                title, R.drawable.ic_menu_review, if (reviews.isEmpty()) "" else reviews.size.toString(),
                message, rows, WidgetKit.updatedAt(context, store.reviewsAt), WidgetKit.openApp(context),
            )
        }
    }
}
