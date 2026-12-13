package com.gitplay.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.RemoteViews
import com.gitplay.app.GitPlayApp
import com.gitplay.app.MainActivity
import com.gitplay.app.data.LaunchTarget
import com.gitplay.app.shortcuts.LaunchLinks
import java.util.Date

/** What a widget may show right now. Signed out and app-locked widgets show a message and nothing of the account. */
internal enum class WidgetState { SIGNED_OUT, LOCKED, READY }

internal object WidgetKit {
    fun state(context: Context): WidgetState {
        val container = (context.applicationContext as? GitPlayApp)?.container ?: return WidgetState.SIGNED_OUT
        return when {
            container.tokenStore.get() == null -> WidgetState.SIGNED_OUT
            container.prefs.appLockEnabled.value -> WidgetState.LOCKED
            else -> WidgetState.READY
        }
    }

    fun container(context: Context) = (context.applicationContext as? GitPlayApp)?.container

    fun messageFor(state: WidgetState): String = when (state) {
        WidgetState.SIGNED_OUT -> "Sign in to GitPlay"
        WidgetState.LOCKED -> "Hidden while the app lock is on. Tap to open."
        WidgetState.READY -> ""
    }

    /** Opens the app on its usual first screen. */
    fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun tap(context: Context, views: RemoteViews, viewId: Int, uri: Uri) =
        views.setOnClickPendingIntent(viewId, LaunchLinks.pending(context, uri))

    fun tap(context: Context, views: RemoteViews, viewId: Int, target: LaunchTarget) =
        tap(context, views, viewId, LaunchLinks.uri(target))

    fun updatedAt(context: Context, at: Long): String =
        if (at <= 0L) "" else "Updated " + DateFormat.getTimeFormat(context).format(Date(at))
}

/** "–" while unknown, "99+" when large, so a number never outgrows its tile. */
internal fun countLabel(n: Int?): String = when {
    n == null -> "–"
    n > 99 -> "99+"
    else -> n.toString()
}
