package com.gitplay.app.ui.report

import android.content.Context
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** GitHub logins whose comments are hidden on this device. */
object BlockList {
    private var users by mutableStateOf(emptySet<String>())
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("blocked_users", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        users = prefs(context).getStringSet("logins", emptySet()).orEmpty().toSet()
        loaded = true
    }

    fun all(): List<String> = users.sorted()

    /** True when a list item was written or is owned by someone blocked. */
    fun hides(item: Any?) = isBlocked(
        when (item) {
            is GhIssue -> item.user?.login
            is GhComment -> item.user?.login
            is GhGist -> item.owner?.login
            is GhCommit -> item.author?.login
            is GhRelease -> item.author?.login
            is GhRepo -> item.owner.login
            is GhUser -> item.login
            else -> null
        },
    )

    fun isBlocked(login: String?) = login != null && login.lowercase() in users

    fun toggle(context: Context, login: String) {
        load(context)
        val key = login.lowercase()
        users = if (key in users) users - key else users + key
        prefs(context).edit().putStringSet("logins", users).apply()
    }
}
