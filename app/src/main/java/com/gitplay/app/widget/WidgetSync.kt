package com.gitplay.app.widget

import android.content.Context
import com.gitplay.app.GitPlayApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Redraws the widgets whenever something they show changes inside the app. */
object WidgetSync {
    @OptIn(FlowPreview::class)
    fun start(app: GitPlayApp) {
        val c = app.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            merge(
                c.prefs.bookmarks, c.prefs.appLockEnabled, c.tokenStore.tokenFlow,
                c.tokenStore.activeLogin, c.prefs.recentRuns, c.prefs.inboxMarks,
            )
                .debounce(1000)
                .collect { updateAll(app) }
        }
    }

    fun updateAll(context: Context) {
        runCatching { WorkSummaryWidget.update(context) }
        runCatching { BookmarksWidget.update(context) }
    }
}
