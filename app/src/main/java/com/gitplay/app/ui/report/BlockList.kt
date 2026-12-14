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

/** Talks to GitHub for [BlockList]. Set once by the app container. */
interface BlockRemote {
    suspend fun block(login: String)
    suspend fun unblock(login: String)
    suspend fun list(): List<String>
    /** Turns a failure into a sentence for the person (names the missing permission when that is the cause). */
    fun explain(e: Throwable): String
    /** Opens GitHub so the missing permission can be approved. */
    suspend fun approve(context: Context, open: (String) -> Unit)
}

/**
 * GitHub logins whose content is hidden on this device. Blocking also blocks them on GitHub itself (their
 * comments and mentions stop reaching you everywhere) when this sign-in has the "user" permission; without it
 * the block still works here and the person is told how to approve the permission.
 */
object BlockList {
    @Volatile var remote: BlockRemote? = null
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

    /** Result of a block or unblock: [error] is null when GitHub agreed, otherwise the reason it didn't (the local change stands). */
    data class Outcome(val nowBlocked: Boolean, val error: String?, val needsApproval: Boolean)

    /**
     * Blocks or unblocks [login] here at once, then on GitHub. A GitHub failure never undoes the local change,
     * so the person is protected either way.
     */
    suspend fun toggleOnGitHub(context: Context, login: String): Outcome {
        val block = !isBlocked(login)
        toggle(context, login)
        val r = remote ?: return Outcome(block, null, false)
        return try {
            if (block) r.block(login) else r.unblock(login)
            Outcome(block, null, false)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Throwable) {
            val msg = r.explain(e)
            Outcome(block, msg, needsApproval = msg.contains("permission", ignoreCase = true))
        }
    }

    /** Adds everyone blocked on GitHub to the local list, so blocks made on github.com hide content here too. Never removes anything. */
    suspend fun syncFromGitHub(context: Context) {
        val r = remote ?: return
        load(context)
        val theirs = runCatching { r.list() }.getOrNull() ?: return
        val add = theirs.map { it.lowercase() }.filter { it !in users }
        if (add.isEmpty()) return
        users = users + add
        prefs(context).edit().putStringSet("logins", users).apply()
    }
}
