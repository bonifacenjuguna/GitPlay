package com.gitplay.app.shortcuts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.gitplay.app.GitPlayApp
import com.gitplay.app.MainActivity
import com.gitplay.app.R
import com.gitplay.app.data.LaunchTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** The gitplay://go/... links that app shortcuts and widgets open. MainActivity understands them. */
object LaunchLinks {
    fun uri(target: LaunchTarget): Uri = Uri.Builder().scheme("gitplay").authority("go").appendPath(target.path).build()

    fun repoUri(owner: String, name: String): Uri =
        Uri.Builder().scheme("gitplay").authority("go").appendPath("repo").appendPath(owner).appendPath(name).build()

    fun intent(context: Context, uri: Uri): Intent =
        Intent(Intent.ACTION_VIEW, uri)
            .setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** One PendingIntent per link, so two widget buttons never overwrite each other. */
    fun pending(context: Context, uri: Uri): PendingIntent =
        PendingIntent.getActivity(
            context, uri.toString().hashCode(), intent(context, uri),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

/**
 * Launcher shortcuts (long-press the app icon).
 *  - Static, in res/xml/shortcuts.xml: Notifications, Assigned to me, New issue, New file.
 *  - Dynamic: your bookmarked repositories, then recent ones, for as many slots as the launcher leaves free.
 *  - Pinned: "Add to home screen" in a repository's menu.
 * Names of repositories only appear on the launcher while you are signed in and the app lock is off.
 */
object AppShortcuts {
    /** Shortcuts declared in res/xml/shortcuts.xml. They use up slots before dynamic ones. */
    private const val STATIC_COUNT = 4
    private const val MAX_DYNAMIC = 3

    private class Source(val show: Boolean, val bookmarks: List<String>, val recents: List<String>)

    @OptIn(FlowPreview::class)
    fun start(app: GitPlayApp) {
        val c = app.container
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(c.prefs.bookmarks, c.prefs.recents, c.prefs.appLockEnabled, c.tokenStore.tokenFlow) { marks, recents, lock, token ->
                Source(show = token != null && !lock, bookmarks = marks, recents = recents)
            }
                .distinctUntilChanged { a, b -> a.show == b.show && a.bookmarks == b.bookmarks && a.recents == b.recents }
                .debounce(500)
                .collect { sync(app, it) }
        }
    }

    private fun sync(context: Context, source: Source) {
        if (!source.show) {
            runCatching { ShortcutManagerCompat.removeAllDynamicShortcuts(context) }
            return
        }
        val room = (ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - STATIC_COUNT).coerceIn(0, MAX_DYNAMIC)
        val list = shortcutRepos(source.bookmarks, source.recents, room).mapIndexedNotNull { rank, full ->
            repoShortcut(context, "repo:$full", full, rank)
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, list) }
    }

    private fun repoShortcut(context: Context, id: String, fullName: String, rank: Int = 0): ShortcutInfoCompat? {
        val owner = fullName.substringBefore('/', "")
        val name = fullName.substringAfter('/', "")
        if (owner.isEmpty() || name.isEmpty()) return null
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(name)
            .setLongLabel(fullName)
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_repo))
            .setIntent(LaunchLinks.intent(context, LaunchLinks.repoUri(owner, name)))
            .setRank(rank)
            .build()
    }

    fun canPin(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the launcher to put a repository on the home screen. The launcher shows its own confirmation. */
    fun pinRepo(context: Context, owner: String, name: String): Boolean {
        if (!canPin(context)) return false
        val info = repoShortcut(context, "pin:$owner/$name", "$owner/$name") ?: return false
        return runCatching { ShortcutManagerCompat.requestPinShortcut(context, info, null) }.getOrDefault(false)
    }
}

/**
 * The repositories to offer as shortcuts: bookmarks first, then recents, no repeats (case-insensitive),
 * only well-formed "owner/name", at most [room].
 */
internal fun shortcutRepos(bookmarks: List<String>, recents: List<String>, room: Int): List<String> {
    if (room <= 0) return emptyList()
    val seen = mutableSetOf<String>()
    return (bookmarks + recents)
        .filter { it.count { c -> c == '/' } == 1 && !it.startsWith("/") && !it.endsWith("/") }
        .filter { seen.add(it.lowercase()) }
        .take(room)
}
