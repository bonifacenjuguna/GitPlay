package com.gitplay.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** How file & folder icons look in browsers, search, diffs and gists. */
enum class FileIconStyle(val label: String) { VIVID("Vivid"), TONAL("Tonal"), PLAIN("Plain") }

/** Which tab GitPlay opens on. */
enum class StartTab(val label: String) {
    HOME("Home"), REPOS("Repositories"), WORK("Work"), EXPLORE("Explore")
}

/** How long GitPlay may sit in the background before it asks you to unlock again. */
enum class AppLockTimeout(val label: String, val millis: Long) {
    IMMEDIATELY("Immediately", 0L),
    SECONDS_30("After 30 seconds", 30_000L),
    MINUTE_1("After 1 minute", 60_000L),
    MINUTES_5("After 5 minutes", 300_000L),
}

/** A GitHub link opened from outside the app. */
sealed interface DeepLink {
    data class Repo(val owner: String, val name: String) : DeepLink
    data class User(val login: String) : DeepLink
    data class Thread(val owner: String, val name: String, val number: Int) : DeepLink
    data class Commit(val owner: String, val name: String, val sha: String) : DeepLink
    /** A workflow run, opened from a notification. */
    data class Run(val owner: String, val name: String, val runId: Long) : DeepLink
    /** A place opened from an app shortcut or a home-screen widget. */
    data class Go(val target: LaunchTarget) : DeepLink
}

/**
 * Places that app shortcuts and widgets open directly. The [path] is the part after gitplay://go/, so it must never change:
 * pinned shortcuts and widgets already on someone's home screen keep using it.
 */
enum class LaunchTarget(val path: String) {
    INBOX("inbox"), ASSIGNED("assigned"), REVIEWS("reviews"), NEW_ISSUE("new-issue"),
    STUDIO("studio"), NEW_FILE("new-file");

    companion object {
        fun fromPath(path: String?): LaunchTarget? = entries.firstOrNull { it.path == path }
    }
}

/** How Bookmarks and Recent are ordered. SAVED keeps the order they were added (or opened). */
enum class LibrarySort(val label: String) {
    SAVED("Newest first"), NAME("Name A–Z"), OWNER("Owner A–Z"), STARS("Most stars"), ACTIVE("Recently active")
}

/** One notification, named so a newer update to the same item counts as new again. */
fun inboxStamp(key: String, atMillis: Long): String = "$key|$atMillis"

/**
 * What you did with the notifications inbox. Anything newer than [seenAt] is unread unless it was marked read by hand,
 * and anything marked unread by hand stays unread. [cleared] items are hidden until they change.
 */
data class InboxMarks(
    val seenAt: Long = 0L,
    val read: Set<String> = emptySet(),
    val unread: Set<String> = emptySet(),
    val cleared: Set<String> = emptySet(),
) {
    fun isUnread(key: String, atMillis: Long): Boolean {
        val stamp = inboxStamp(key, atMillis)
        return when {
            stamp in unread -> true
            stamp in read -> false
            else -> atMillis > seenAt
        }
    }

    fun isCleared(key: String, atMillis: Long): Boolean = inboxStamp(key, atMillis) in cleared
}

/** Small on-device preferences: appearance, reading options, recent repositories and search history. */
class UserPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("gitplay_prefs", Context.MODE_PRIVATE)

    // ----- Appearance -----

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()
    fun setThemeMode(mode: ThemeMode) {
        sp.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    private val _fileIconStyle = MutableStateFlow(
        runCatching { FileIconStyle.valueOf(sp.getString(KEY_FILE_ICONS, null) ?: "VIVID") }.getOrDefault(FileIconStyle.VIVID)
    )
    val fileIconStyle: StateFlow<FileIconStyle> = _fileIconStyle.asStateFlow()
    fun setFileIconStyle(style: FileIconStyle) {
        sp.edit().putString(KEY_FILE_ICONS, style.name).apply()
        _fileIconStyle.value = style
    }

    private val _dynamicColor = MutableStateFlow(sp.getBoolean(KEY_DYNAMIC, true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()
    fun setDynamicColor(on: Boolean) {
        sp.edit().putBoolean(KEY_DYNAMIC, on).apply()
        _dynamicColor.value = on
    }

    private val _pureBlack = MutableStateFlow(sp.getBoolean(KEY_BLACK, false))
    val pureBlack: StateFlow<Boolean> = _pureBlack.asStateFlow()
    fun setPureBlack(on: Boolean) {
        sp.edit().putBoolean(KEY_BLACK, on).apply()
        _pureBlack.value = on
    }

    /** Whether the welcome tour has been shown (or skipped). Read once at start-up, so a plain getter is enough. */
    val introSeen: Boolean get() = sp.getBoolean(KEY_INTRO, false)
    fun markIntroSeen() { sp.edit().putBoolean(KEY_INTRO, true).apply() }

    // ----- Reading -----

    private val _wrapLines = MutableStateFlow(sp.getBoolean(KEY_WRAP, true))
    val wrapLines: StateFlow<Boolean> = _wrapLines.asStateFlow()
    fun setWrapLines(wrap: Boolean) {
        sp.edit().putBoolean(KEY_WRAP, wrap).apply()
        _wrapLines.value = wrap
    }

    private val _lineNumbers = MutableStateFlow(sp.getBoolean(KEY_LINE_NUMBERS, true))
    val lineNumbers: StateFlow<Boolean> = _lineNumbers.asStateFlow()
    fun setLineNumbers(on: Boolean) {
        sp.edit().putBoolean(KEY_LINE_NUMBERS, on).apply()
        _lineNumbers.value = on
    }

    private val _codeFontSize = MutableStateFlow(sp.getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE))
    val codeFontSize: StateFlow<Float> = _codeFontSize.asStateFlow()
    fun setCodeFontSize(size: Float) {
        val v = size.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        sp.edit().putFloat(KEY_FONT_SIZE, v).apply()
        _codeFontSize.value = v
    }

    // ----- Trash -----

    private val _trashDays = MutableStateFlow(sp.getInt("trash_days", 0))
    /** Days a deleted item stays in the trash. 0 keeps it until you remove it yourself. */
    val trashDays: StateFlow<Int> = _trashDays.asStateFlow()
    fun setTrashDays(days: Int) {
        sp.edit().putInt("trash_days", days.coerceAtLeast(0)).apply()
        _trashDays.value = days.coerceAtLeast(0)
    }

    // ----- Editor -----

    private fun readEditorSettings() = com.gitplay.app.ui.editor.EditorSettings(
        tabWidth = sp.getInt(KEY_TAB_WIDTH, 4).coerceIn(1, 8),
        useTabs = sp.getBoolean(KEY_USE_TABS, false),
        autoIndent = sp.getBoolean(KEY_AUTO_INDENT, true),
        autoPair = sp.getBoolean(KEY_AUTO_PAIR, true),
        highlightLine = sp.getBoolean(KEY_HIGHLIGHT_LINE, true),
        autoSave = sp.getBoolean("editor_autosave", true),
    )

    private val _editorSettings = MutableStateFlow(readEditorSettings())
    /** How the text editors help while typing: tab width, auto-indent, paired brackets, current-line highlight. */
    val editorSettings: StateFlow<com.gitplay.app.ui.editor.EditorSettings> = _editorSettings.asStateFlow()
    fun setEditorSettings(v: com.gitplay.app.ui.editor.EditorSettings) {
        sp.edit()
            .putInt(KEY_TAB_WIDTH, v.tabWidth.coerceIn(1, 8))
            .putBoolean(KEY_USE_TABS, v.useTabs)
            .putBoolean(KEY_AUTO_INDENT, v.autoIndent)
            .putBoolean(KEY_AUTO_PAIR, v.autoPair)
            .putBoolean(KEY_HIGHLIGHT_LINE, v.highlightLine)
            .putBoolean("editor_autosave", v.autoSave)
            .apply()
        _editorSettings.value = v.copy(tabWidth = v.tabWidth.coerceIn(1, 8))
    }

    private val _renderMarkdown = MutableStateFlow(sp.getBoolean(KEY_RENDER_MD, true))
    val renderMarkdown: StateFlow<Boolean> = _renderMarkdown.asStateFlow()
    fun setRenderMarkdown(on: Boolean) {
        sp.edit().putBoolean(KEY_RENDER_MD, on).apply()
        _renderMarkdown.value = on
    }

    // ----- General -----

    private val _startTab = MutableStateFlow(
        runCatching { StartTab.valueOf(sp.getString(KEY_START, null) ?: "HOME") }.getOrDefault(StartTab.HOME)
    )
    val startTab: StateFlow<StartTab> = _startTab.asStateFlow()
    fun setStartTab(tab: StartTab) {
        sp.edit().putString(KEY_START, tab.name).apply()
        _startTab.value = tab
    }

    // ----- Auto refresh -----

    /** How often Home, Work and an open issue or pull request quietly check for news. 0 turns it off. */
    private val _autoRefreshSeconds = MutableStateFlow(
        sp.getInt(KEY_AUTO_REFRESH, DEFAULT_AUTO_REFRESH).let { if (it == 0) 0 else it.coerceIn(MIN_AUTO_REFRESH, MAX_AUTO_REFRESH) }
    )
    val autoRefreshSeconds: StateFlow<Int> = _autoRefreshSeconds.asStateFlow()
    fun setAutoRefreshSeconds(seconds: Int) {
        val v = if (seconds <= 0) 0 else seconds.coerceIn(MIN_AUTO_REFRESH, MAX_AUTO_REFRESH)
        sp.edit().putInt(KEY_AUTO_REFRESH, v).apply()
        _autoRefreshSeconds.value = v
    }

    // ----- Haptics -----

    private val _haptics = MutableStateFlow(sp.getBoolean(KEY_HAPTICS, true))
    /** Vibration feedback across the app (navigation bar, long-presses, confirmations). Off silences all of it at once. */
    val hapticsEnabled: StateFlow<Boolean> = _haptics.asStateFlow()
    fun setHapticsEnabled(on: Boolean) {
        sp.edit().putBoolean(KEY_HAPTICS, on).apply()
        _haptics.value = on
    }

    // ----- App lock -----

    private val _appLock = MutableStateFlow(sp.getBoolean(KEY_APP_LOCK, false))
    /** Ask for fingerprint, face or the screen lock before GitPlay shows anything. */
    val appLockEnabled: StateFlow<Boolean> = _appLock.asStateFlow()
    fun setAppLockEnabled(on: Boolean) {
        sp.edit().putBoolean(KEY_APP_LOCK, on).apply()
        _appLock.value = on
    }

    private val _lockTimeout = MutableStateFlow(
        runCatching { AppLockTimeout.valueOf(sp.getString(KEY_LOCK_TIMEOUT, null) ?: "SECONDS_30") }.getOrDefault(AppLockTimeout.SECONDS_30)
    )
    val lockTimeout: StateFlow<AppLockTimeout> = _lockTimeout.asStateFlow()
    fun setLockTimeout(timeout: AppLockTimeout) {
        sp.edit().putString(KEY_LOCK_TIMEOUT, timeout.name).apply()
        _lockTimeout.value = timeout
    }

    private val _hideInRecents = MutableStateFlow(sp.getBoolean(KEY_HIDE_RECENTS, true))
    /** While the lock is on, the app switcher shows a blank card instead of a preview of your repositories. */
    val hideInRecents: StateFlow<Boolean> = _hideInRecents.asStateFlow()
    fun setHideInRecents(on: Boolean) {
        sp.edit().putBoolean(KEY_HIDE_RECENTS, on).apply()
        _hideInRecents.value = on
    }

    // ----- Resets: each one touches only the area it names -----

    fun resetAppearance() {
        setThemeMode(ThemeMode.SYSTEM); setFileIconStyle(FileIconStyle.VIVID); setDynamicColor(true); setPureBlack(false)
    }

    fun resetReading() {
        setWrapLines(true); setLineNumbers(true); setCodeFontSize(DEFAULT_FONT_SIZE); setRenderMarkdown(true)
        setEditorSettings(com.gitplay.app.ui.editor.EditorSettings())
    }

    fun resetGeneral() {
        setStartTab(StartTab.HOME); setAutoRefreshSeconds(DEFAULT_AUTO_REFRESH); setHapticsEnabled(true)
    }

    /** Filters, quiet hours, live progress, check speed, scope, muted and per-repository switches, and every watched run. */
    fun resetNotificationSettings() {
        stopAllWatching()
        setNotificationsEnabled(true)
        setNotifyFilter(NotifyFilter(succeeded = true, failed = true, cancelled = false, onlyMine = false))
        setQuietHours(QuietHours(enabled = false, startMinute = 22 * 60, endMinute = 7 * 60))
        setLiveProgress(true)
        setCheckFrequency(CheckFrequency.FAST)
    }

    /** Turns the lock off and restores its options. */
    fun resetSecurity() {
        setAppLockEnabled(false); setLockTimeout(AppLockTimeout.SECONDS_30); setHideInRecents(true)
    }

    /** Bookmarks, pins, recent repositories and search history of the signed-in account. */
    fun clearLibraryData() {
        clearBookmarks(); clearPins(); clearRecents(); clearSearches()
        _pinnedProjects.value = emptyList(); sp.edit().remove(nsKey(KEY_PINNED_PROJECTS)).apply()
        _pinnedGists.value = emptyList(); sp.edit().remove(nsKey(KEY_PINNED_GISTS)).apply()
        _pinnedOrgs.value = emptyList(); sp.edit().remove(nsKey(KEY_PINNED_ORGS)).apply()
    }

    fun clearPins() {
        _pinned.value = emptyList()
        sp.edit().remove(nsKey(KEY_PINNED)).apply()
    }

    // ----- Spaces -----
    // The Space an account was last viewing, its organization list and its recent organizations. SpaceStore owns the
    // key names (`space@<account>` and so on); this is only the storage behind it, so "Erase everything" takes it too.

    fun spaceGet(key: String): String? = sp.getString(key, null)

    fun spacePut(key: String, value: String?) {
        sp.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    /** Erase everything: the file is emptied on disk at once. The app restarts straight afterwards, so no in-memory state matters. */
    fun wipeEverything() = synchronized(notifyLock) { sp.edit().clear().commit() }

    // ----- Workflow notifications -----

    private val notifyLock = Any()

    /** Master switch. When off, nothing is polled and nothing is posted. */
    private val _notifyEnabled = MutableStateFlow(sp.getBoolean(KEY_NOTIFY, true))
    val notificationsEnabled: StateFlow<Boolean> = _notifyEnabled.asStateFlow()
    fun setNotificationsEnabled(on: Boolean) {
        sp.edit().putBoolean(KEY_NOTIFY, on).apply()
        _notifyEnabled.value = on
    }

    private val _watched = MutableStateFlow(readWatched())
    /** Unfinished runs being watched, oldest first. */
    val watchedRuns: StateFlow<List<WatchedRun>> = _watched.asStateFlow()

    fun watch(run: WatchedRun) = synchronized(notifyLock) {
        commitWatched(_watched.value.filterNot { it.runId == run.runId } + run)
    }

    fun unwatch(runId: Long) = synchronized(notifyLock) {
        commitWatched(_watched.value.filterNot { it.runId == runId })
    }

    fun updateWatched(runId: Long, transform: (WatchedRun) -> WatchedRun) = synchronized(notifyLock) {
        commitWatched(_watched.value.map { if (it.runId == runId) transform(it) else it })
    }

    fun clearWatched() = synchronized(notifyLock) { commitWatched(emptyList()) }

    private fun commitWatched(list: List<WatchedRun>) {
        _watched.value = list
        sp.edit().putString(KEY_WATCHED, JSONArray().also { arr -> list.forEach { arr.put(it.toJson()) } }.toString()).apply()
        if (list.isEmpty()) liveDismissed = false
    }

    private fun readWatched(): List<WatchedRun> = runCatching {
        val arr = JSONArray(sp.getString(KEY_WATCHED, "[]"))
        (0 until arr.length()).mapNotNull { runCatching { arr.getJSONObject(it).toWatched() }.getOrNull() }
    }.getOrDefault(emptyList())

    private val _notifyRepos = MutableStateFlow(readRepoMap())
    /** Repositories switched on with "Notify me for this repo": lower-case "owner/name" to the time it was switched on. */
    val notifyRepos: StateFlow<Map<String, Long>> = _notifyRepos.asStateFlow()

    fun setRepoNotify(fullName: String, on: Boolean) {
        synchronized(notifyLock) {
            val key = fullName.lowercase()
            val next = if (on) _notifyRepos.value + (key to System.currentTimeMillis()) else _notifyRepos.value - key
            _notifyRepos.value = next
            sp.edit().putString(KEY_NOTIFY_REPOS, next.entries.joinToString("\n") { "${it.key}|${it.value}" }).apply()
            if (!on) { // runs that only a repository switch was watching go with it
                commitWatched(_watched.value.filterNot { it.auto && it.fullName.equals(fullName, true) })
            }
        }
    }

    private fun readRepoMap(): Map<String, Long> = readList(KEY_NOTIFY_REPOS).mapNotNull {
        val i = it.lastIndexOf('|')
        if (i <= 0) null else it.substring(0, i) to (it.substring(i + 1).toLongOrNull() ?: 0L)
    }.toMap()

    private val _scope = MutableStateFlow(
        runCatching { RepoScope.valueOf(sp.getString(KEY_SCOPE, null) ?: "OFF") }.getOrDefault(RepoScope.OFF)
    )
    /** "Notify me for every repository" with a limit: only the user's own, or everything they can access. */
    val repoScope: StateFlow<RepoScope> = _scope.asStateFlow()
    /** When the scope was switched on; only runs created after this notify, like a single repository switch. */
    var scopeSince: Long
        get() = sp.getLong(KEY_SCOPE_SINCE, 0L)
        private set(value) { sp.edit().putLong(KEY_SCOPE_SINCE, value).apply() }

    fun setRepoScope(scope: RepoScope) {
        if (scope != RepoScope.OFF && _scope.value == RepoScope.OFF) scopeSince = System.currentTimeMillis()
        sp.edit().putString(KEY_SCOPE, scope.name).apply()
        _scope.value = scope
        if (scope == RepoScope.OFF) synchronized(notifyLock) { commitWatched(_watched.value.filterNot { it.auto && it.fullName.lowercase() !in _notifyRepos.value }) }
    }

    private val _muted = MutableStateFlow(readList(KEY_MUTED).toSet())
    /** Repositories excluded from the scope (lower-case "owner/name"). */
    val mutedRepos: StateFlow<Set<String>> = _muted.asStateFlow()

    fun muteRepo(fullName: String) {
        synchronized(notifyLock) {
            val next = _muted.value + fullName.lowercase()
            _muted.value = next
            writeList(KEY_MUTED, next.toList())
        }
    }

    fun unmuteRepo(fullName: String) {
        synchronized(notifyLock) {
            val next = _muted.value - fullName.lowercase()
            _muted.value = next
            writeList(KEY_MUTED, next.toList())
        }
    }

    /** Does a repository currently notify, either switched on by itself or through the scope? */
    fun notifiesRepo(owner: String, repo: String): Boolean {
        val key = "$owner/$repo".lowercase()
        if (key in _muted.value) return false
        if (key in _notifyRepos.value) return true
        return when (_scope.value) {
            RepoScope.OFF -> false
            RepoScope.ALL -> true
            RepoScope.MINE -> owner.equals(myLogin, ignoreCase = true)
        }
    }

    /** One tap to stop everything: watched runs, repository switches, the scope and the mute list. */
    fun stopAllWatching() {
        synchronized(notifyLock) {
            commitWatched(emptyList())
            _notifyRepos.value = emptyMap()
            sp.edit().remove(KEY_NOTIFY_REPOS).apply()
        }
        _scope.value = RepoScope.OFF
        sp.edit().putString(KEY_SCOPE, RepoScope.OFF.name).apply()
        synchronized(notifyLock) { _muted.value = emptySet(); writeList(KEY_MUTED, emptyList()) }
    }

    private val _notifyFilter = MutableStateFlow(
        NotifyFilter(
            succeeded = sp.getBoolean(KEY_ON_SUCCESS, true),
            failed = sp.getBoolean(KEY_ON_FAILURE, true),
            cancelled = sp.getBoolean(KEY_ON_CANCEL, false),
            onlyMine = sp.getBoolean(KEY_ONLY_MINE, false),
        )
    )
    val notifyFilter: StateFlow<NotifyFilter> = _notifyFilter.asStateFlow()
    fun setNotifyFilter(filter: NotifyFilter) {
        sp.edit()
            .putBoolean(KEY_ON_SUCCESS, filter.succeeded)
            .putBoolean(KEY_ON_FAILURE, filter.failed)
            .putBoolean(KEY_ON_CANCEL, filter.cancelled)
            .putBoolean(KEY_ONLY_MINE, filter.onlyMine)
            .apply()
        _notifyFilter.value = filter
    }

    private val _quiet = MutableStateFlow(
        QuietHours(
            enabled = sp.getBoolean(KEY_QUIET_ON, false),
            startMinute = sp.getInt(KEY_QUIET_START, 22 * 60),
            endMinute = sp.getInt(KEY_QUIET_END, 7 * 60),
        )
    )
    val quietHours: StateFlow<QuietHours> = _quiet.asStateFlow()
    fun setQuietHours(q: QuietHours) {
        sp.edit().putBoolean(KEY_QUIET_ON, q.enabled).putInt(KEY_QUIET_START, q.startMinute).putInt(KEY_QUIET_END, q.endMinute).apply()
        _quiet.value = q
    }

    private val _liveProgress = MutableStateFlow(sp.getBoolean(KEY_LIVE, true))
    /** Show a quiet, ongoing notification with job progress while watched runs are in progress. */
    val liveProgress: StateFlow<Boolean> = _liveProgress.asStateFlow()
    fun setLiveProgress(on: Boolean) {
        sp.edit().putBoolean(KEY_LIVE, on).apply()
        _liveProgress.value = on
    }

    /** True once the user swiped the live notification away; it stays away until the next batch of watches. */
    var liveDismissed: Boolean
        get() = sp.getBoolean(KEY_LIVE_DISMISSED, false)
        set(value) { sp.edit().putBoolean(KEY_LIVE_DISMISSED, value).apply() }

    private val _frequency = MutableStateFlow(
        runCatching { CheckFrequency.valueOf(sp.getString(KEY_FREQUENCY, null) ?: "FAST") }.getOrDefault(CheckFrequency.FAST)
    )
    val checkFrequency: StateFlow<CheckFrequency> = _frequency.asStateFlow()
    fun setCheckFrequency(f: CheckFrequency) {
        sp.edit().putString(KEY_FREQUENCY, f.name).apply()
        _frequency.value = f
    }

    /** Set after we explained, once, that Android is blocking notifications. Cleared when they work again. */
    var notifyBlockExplained: Boolean
        get() = sp.getBoolean(KEY_BLOCK_EXPLAINED, false)
        set(value) { sp.edit().putBoolean(KEY_BLOCK_EXPLAINED, value).apply() }

    /** The signed-in user's login, remembered so "only runs I trigger" needs no extra request per check. */
    var myLogin: String?
        get() = sp.getString(KEY_MY_LOGIN, null)
        set(value) { sp.edit().putString(KEY_MY_LOGIN, value).apply() }

    private var notified: List<String> = readList(KEY_NOTIFIED)

    /** Records that a run (id#attempt) has been dealt with. Returns false if it already was: never notify twice. */
    fun markNotified(key: String): Boolean = synchronized(notifyLock) {
        if (key in notified) return false
        notified = (notified + key).takeLast(MAX_NOTIFIED)
        writeList(KEY_NOTIFIED, notified)
        true
    }

    fun hasNotified(key: String): Boolean = synchronized(notifyLock) { key in notified }

    private val _inboxSeen = MutableStateFlow(
        sp.getLong(KEY_INBOX_SEEN, -1L).let {
            // First launch with the inbox: start from now so old items don't all show up as unread.
            if (it >= 0) it else System.currentTimeMillis().also { now -> sp.edit().putLong(KEY_INBOX_SEEN, now).apply() }
        }
    )
    /** Everything in the notifications inbox newer than this is "unread". */
    val inboxSeenAt: StateFlow<Long> = _inboxSeen.asStateFlow()
    fun markInboxSeen() = synchronized(notifyLock) {
        val now = System.currentTimeMillis()
        sp.edit().putLong(KEY_INBOX_SEEN, now).remove(KEY_INBOX_READ).remove(KEY_INBOX_UNREAD).apply()
        _inboxSeen.value = now
        _inboxMarks.value = _inboxMarks.value.copy(seenAt = now, read = emptySet(), unread = emptySet())
    }

    private val _inboxMarks = MutableStateFlow(
        InboxMarks(
            seenAt = _inboxSeen.value,
            read = readList(KEY_INBOX_READ).toSet(),
            unread = readList(KEY_INBOX_UNREAD).toSet(),
            cleared = readList(KEY_INBOX_CLEARED).toSet(),
        )
    )
    /** Per-notification read, unread and cleared marks, on top of the "seen everything up to" time. */
    val inboxMarks: StateFlow<InboxMarks> = _inboxMarks.asStateFlow()

    private fun Set<String>.capped(): Set<String> = if (size <= MAX_MARKS) this else toList().takeLast(MAX_MARKS).toSet()

    private fun commitMarks(next: InboxMarks) {
        _inboxMarks.value = next
        _inboxSeen.value = next.seenAt
        sp.edit()
            .putLong(KEY_INBOX_SEEN, next.seenAt)
            .putString(KEY_INBOX_READ, next.read.joinToString("\n"))
            .putString(KEY_INBOX_UNREAD, next.unread.joinToString("\n"))
            .putString(KEY_INBOX_CLEARED, next.cleared.joinToString("\n"))
            .apply()
    }

    /** [stamps] come from [inboxStamp]. */
    fun markInboxRead(stamps: Collection<String>) = synchronized(notifyLock) {
        val m = _inboxMarks.value
        commitMarks(m.copy(read = (m.read + stamps).capped(), unread = m.unread - stamps.toSet()))
    }

    fun markInboxUnread(stamps: Collection<String>) = synchronized(notifyLock) {
        val m = _inboxMarks.value
        commitMarks(m.copy(unread = (m.unread + stamps).capped(), read = m.read - stamps.toSet()))
    }

    /** Hides notifications from the inbox until they change. Nothing on GitHub is touched. */
    fun clearInboxItems(stamps: Collection<String>) = synchronized(notifyLock) {
        val m = _inboxMarks.value
        commitMarks(m.copy(cleared = (m.cleared + stamps).capped()))
    }

    /** Brings every cleared notification back. */
    fun restoreClearedInbox() = synchronized(notifyLock) {
        commitMarks(_inboxMarks.value.copy(cleared = emptySet()))
    }

    /** Puts the marks back exactly as they were (for Undo). */
    fun restoreInboxMarks(marks: InboxMarks) = synchronized(notifyLock) { commitMarks(marks) }

    private val _inboxMarkOnLeave = MutableStateFlow(sp.getBoolean(KEY_INBOX_LEAVE, true))
    /** Leaving the inbox with Back marks everything as read. */
    val inboxMarkOnLeave: StateFlow<Boolean> = _inboxMarkOnLeave.asStateFlow()
    fun setInboxMarkOnLeave(on: Boolean) { sp.edit().putBoolean(KEY_INBOX_LEAVE, on).apply(); _inboxMarkOnLeave.value = on }

    private val _inboxMarkOnOpen = MutableStateFlow(sp.getBoolean(KEY_INBOX_OPEN, true))
    /** Opening a notification marks that one as read. */
    val inboxMarkOnOpen: StateFlow<Boolean> = _inboxMarkOnOpen.asStateFlow()
    fun setInboxMarkOnOpen(on: Boolean) { sp.edit().putBoolean(KEY_INBOX_OPEN, on).apply(); _inboxMarkOnOpen.value = on }

    private val _inboxGroupByDay = MutableStateFlow(sp.getBoolean(KEY_INBOX_GROUP, true))
    /** Today / Yesterday / Earlier headings in the inbox. */
    val inboxGroupByDay: StateFlow<Boolean> = _inboxGroupByDay.asStateFlow()
    fun setInboxGroupByDay(on: Boolean) { sp.edit().putBoolean(KEY_INBOX_GROUP, on).apply(); _inboxGroupByDay.value = on }

    private val _recentRuns = MutableStateFlow(readFinished())
    /** Runs GitPlay recently notified about, newest first. */
    val recentRuns: StateFlow<List<FinishedRun>> = _recentRuns.asStateFlow()

    fun addRecentRun(run: FinishedRun) = synchronized(notifyLock) {
        val next = (listOf(run) + _recentRuns.value.filterNot { it.runId == run.runId }).take(MAX_FINISHED)
        _recentRuns.value = next
        sp.edit().putString(KEY_FINISHED, JSONArray().also { arr -> next.forEach { arr.put(it.toJson()) } }.toString()).apply()
    }

    fun clearRecentRuns() = synchronized(notifyLock) {
        _recentRuns.value = emptyList()
        sp.edit().remove(KEY_FINISHED).apply()
    }

    private fun readFinished(): List<FinishedRun> = runCatching {
        val arr = JSONArray(sp.getString(KEY_FINISHED, "[]"))
        (0 until arr.length()).mapNotNull { runCatching { arr.getJSONObject(it).toFinished() }.getOrNull() }
    }.getOrDefault(emptyList())

    private val _requestLog = MutableStateFlow(readList(KEY_REQUEST_LOG).mapNotNull { it.toLongOrNull() })
    /** When the background watcher asked GitHub something (epoch millis, last hour only). Feeds the Usage panel. */
    val watchRequests: StateFlow<List<Long>> = _requestLog.asStateFlow()

    fun recordWatchRequests(count: Int) {
        if (count <= 0) return
        synchronized(notifyLock) {
            val now = System.currentTimeMillis()
            val next = (_requestLog.value.filter { it > now - 3_600_000L } + List(count) { now }).takeLast(MAX_REQUEST_LOG)
            _requestLog.value = next
            writeList(KEY_REQUEST_LOG, next.map { it.toString() })
        }
    }

    /** The account in use changed: run watching, repository switches and notification history belonged to the old one. */
    fun clearAccountState() = clearWatching()

    /** Drops everything tied to the signed-in account. Appearance-style notification settings stay. */
    private fun clearWatching() = synchronized(notifyLock) {
        commitWatched(emptyList())
        _notifyRepos.value = emptyMap()
        _recentRuns.value = emptyList()
        _inboxMarks.value = InboxMarks(seenAt = _inboxSeen.value)
        _requestLog.value = emptyList()
        notified = emptyList()
        sp.edit()
            .remove(KEY_INBOX_READ).remove(KEY_INBOX_UNREAD).remove(KEY_INBOX_CLEARED)
            .remove(KEY_NOTIFY_REPOS).remove(KEY_FINISHED).remove(KEY_REQUEST_LOG).remove(KEY_NOTIFIED)
            .remove(KEY_MY_LOGIN).remove(KEY_BLOCK_EXPLAINED).remove(KEY_LIVE_DISMISSED)
            .remove(KEY_SCOPE).remove(KEY_SCOPE_SINCE).remove(KEY_MUTED)
            .apply()
        _scope.value = RepoScope.OFF
        _muted.value = emptySet()
    }

    private fun WatchedRun.toJson() = JSONObject()
        .put("id", runId).put("o", owner).put("r", repo).put("w", workflow).put("t", title).put("n", runNumber)
        .put("a", attempt).put("b", branch ?: JSONObject.NULL).put("s", status).put("u", auto).put("at", addedAt)
        .put("jd", jobsDone).put("jt", jobsTotal)

    private fun JSONObject.toWatched() = WatchedRun(
        runId = getLong("id"), owner = getString("o"), repo = getString("r"), workflow = optString("w"),
        title = optString("t"), runNumber = optInt("n"), attempt = optInt("a", 1),
        branch = if (isNull("b")) null else getString("b"), status = optString("s", "queued"),
        auto = optBoolean("u"), addedAt = optLong("at"), jobsDone = optInt("jd", -1), jobsTotal = optInt("jt", -1),
    )

    private fun FinishedRun.toJson() = JSONObject()
        .put("o", owner).put("r", repo).put("id", runId).put("l", label).put("c", conclusion)
        .put("b", branch ?: JSONObject.NULL).put("at", at)

    private fun JSONObject.toFinished() = FinishedRun(
        owner = getString("o"), repo = getString("r"), runId = getLong("id"), label = optString("l"),
        conclusion = optString("c"), branch = if (isNull("b")) null else getString("b"), at = optLong("at"),
    )

    // ----- History -----

    // Recents, pins and bookmarks belong to the signed-in account: each account keeps its own lists on this device.
    private var boundTo: String? = null
    private var ns: String = GUEST

    private fun nsKey(key: String) = "$key@$ns"

    /**
     * Points the per-account lists (recents, pins, bookmarks) at [login]'s own copy. Call when the account changes.
     * The first account to sign in after accounts were introduced inherits what was saved before.
     */
    fun bindAccount(login: String?) = synchronized(notifyLock) {
        val id = login?.lowercase() ?: GUEST
        if (boundTo == id) return@synchronized
        if (login != null && !sp.getBoolean(KEY_NS_MIGRATED, false)) {
            val edit = sp.edit()
            listOf(KEY_RECENTS, KEY_PINNED).forEach { key ->
                sp.getString(key, null)?.let { edit.putString("$key@$id", it).remove(key) }
            }
            edit.putBoolean(KEY_NS_MIGRATED, true).apply()
        }
        boundTo = id
        ns = id
        _recents.value = readList(nsKey(KEY_RECENTS))
        _pinned.value = readList(nsKey(KEY_PINNED))
        _bookmarks.value = readList(nsKey(KEY_BOOKMARKS))
        _pinnedProjects.value = readList(nsKey(KEY_PINNED_PROJECTS))
        _pinnedGists.value = readList(nsKey(KEY_PINNED_GISTS))
        _pinnedOrgs.value = readList(nsKey(KEY_PINNED_ORGS))
    }

    private val _recents = MutableStateFlow(emptyList<String>())
    /** Recently opened repositories ("owner/name"), newest first. */
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    private val _trackRecents = MutableStateFlow(sp.getBoolean(KEY_TRACK_RECENTS, true))
    /** Whether opening a repository adds it to Recent. */
    val trackRecents: StateFlow<Boolean> = _trackRecents.asStateFlow()
    fun setTrackRecents(on: Boolean) { sp.edit().putBoolean(KEY_TRACK_RECENTS, on).apply(); _trackRecents.value = on }

    private val _recentSort = MutableStateFlow(readSort(KEY_RECENT_SORT))
    val recentSort: StateFlow<LibrarySort> = _recentSort.asStateFlow()
    fun setRecentSort(sort: LibrarySort) { sp.edit().putString(KEY_RECENT_SORT, sort.name).apply(); _recentSort.value = sort }

    private val _bookmarkSort = MutableStateFlow(readSort(KEY_BOOKMARK_SORT))
    val bookmarkSort: StateFlow<LibrarySort> = _bookmarkSort.asStateFlow()
    fun setBookmarkSort(sort: LibrarySort) { sp.edit().putString(KEY_BOOKMARK_SORT, sort.name).apply(); _bookmarkSort.value = sort }

    private val _starredSort = MutableStateFlow(readSort(KEY_STAR_SORT))
    val starredSort: StateFlow<LibrarySort> = _starredSort.asStateFlow()
    fun setStarredSort(sort: LibrarySort) { sp.edit().putString(KEY_STAR_SORT, sort.name).apply(); _starredSort.value = sort }

    private fun readSort(key: String): LibrarySort =
        runCatching { LibrarySort.valueOf(sp.getString(key, null) ?: "SAVED") }.getOrDefault(LibrarySort.SAVED)

    /** Replaces the whole list (used by Undo to put things back exactly where they were). */
    fun setRecents(list: List<String>) {
        _recents.value = list
        writeList(nsKey(KEY_RECENTS), list)
    }

    fun removeRecents(names: Collection<String>) {
        val gone = names.map { it.lowercase() }.toSet()
        setRecents(_recents.value.filterNot { it.lowercase() in gone })
    }

    fun markViewed(fullName: String) {
        if (!_trackRecents.value) return
        val next = (listOf(fullName) + _recents.value.filterNot { it.equals(fullName, true) }).take(MAX_RECENTS)
        _recents.value = next
        writeList(nsKey(KEY_RECENTS), next)
    }

    fun forgetRecent(fullName: String) {
        val next = _recents.value.filterNot { it.equals(fullName, true) }
        _recents.value = next
        writeList(nsKey(KEY_RECENTS), next)
    }

    fun clearRecents() {
        _recents.value = emptyList()
        sp.edit().remove(nsKey(KEY_RECENTS)).apply()
    }

    private val _pinned = MutableStateFlow(emptyList<String>())
    /** Repositories pinned to the top of the list (lower-case "owner/name"), in the order they were pinned. */
    val pinned: StateFlow<List<String>> = _pinned.asStateFlow()

    fun togglePin(fullName: String) {
        val key = fullName.lowercase()
        val next = if (key in _pinned.value) _pinned.value - key else _pinned.value + key
        _pinned.value = next
        writeList(nsKey(KEY_PINNED), next)
    }

    private val _bookmarks = MutableStateFlow(emptyList<String>())
    /** Repositories saved for later ("owner/name"), newest first. Local to this device and this account. */
    val bookmarks: StateFlow<List<String>> = _bookmarks.asStateFlow()

    fun isBookmarked(fullName: String): Boolean = _bookmarks.value.any { it.equals(fullName, ignoreCase = true) }

    /** Adds or removes a bookmark. Returns true if the repository is bookmarked afterwards. */
    fun toggleBookmark(fullName: String): Boolean {
        val had = isBookmarked(fullName)
        val next = if (had) _bookmarks.value.filterNot { it.equals(fullName, true) }
        else (listOf(fullName) + _bookmarks.value).take(MAX_BOOKMARKS)
        _bookmarks.value = next
        writeList(nsKey(KEY_BOOKMARKS), next)
        return !had
    }

    /** Replaces the whole list (used by Undo to put things back exactly where they were). */
    fun setBookmarks(list: List<String>) {
        _bookmarks.value = list
        writeList(nsKey(KEY_BOOKMARKS), list)
    }

    fun removeBookmarks(names: Collection<String>) {
        val gone = names.map { it.lowercase() }.toSet()
        setBookmarks(_bookmarks.value.filterNot { it.lowercase() in gone })
    }

    /** Bookmarks several at once, newest on top. Returns how many were new. */
    fun addBookmarks(names: Collection<String>): Int {
        val fresh = names.filterNot { isBookmarked(it) }
        if (fresh.isNotEmpty()) setBookmarks((fresh + _bookmarks.value).take(MAX_BOOKMARKS))
        return fresh.size
    }

    /** Pins every name, or unpins every name when [pin] is false. */
    fun setPinnedAll(names: Collection<String>, pin: Boolean) {
        val keys = names.map { it.lowercase() }
        val next = if (pin) _pinned.value + keys.filterNot { it in _pinned.value } else _pinned.value - keys.toSet()
        _pinned.value = next
        writeList(nsKey(KEY_PINNED), next)
    }

    private val _pinnedProjects = MutableStateFlow(emptyList<String>())
    /** Project boards pinned to the top of the Projects list (their GitHub ids), per account on this device. */
    val pinnedProjects: StateFlow<List<String>> = _pinnedProjects.asStateFlow()

    fun setProjectsPinned(ids: Collection<String>, pin: Boolean) {
        val next = if (pin) _pinnedProjects.value + ids.filterNot { it in _pinnedProjects.value } else _pinnedProjects.value - ids.toSet()
        _pinnedProjects.value = next
        writeList(nsKey(KEY_PINNED_PROJECTS), next)
    }

    private val _projectSort = MutableStateFlow(
        runCatching { ProjectSort.valueOf(sp.getString(KEY_PROJECT_SORT, null) ?: "UPDATED") }.getOrDefault(ProjectSort.UPDATED),
    )
    val projectSort: StateFlow<ProjectSort> = _projectSort.asStateFlow()
    fun setProjectSort(sort: ProjectSort) { sp.edit().putString(KEY_PROJECT_SORT, sort.name).apply(); _projectSort.value = sort }

    private val _projectsByOwner = MutableStateFlow(sp.getBoolean(KEY_PROJECTS_BY_OWNER, true))
    /** One section per owner (you, then each organization), or a single flat list. */
    val projectsByOwner: StateFlow<Boolean> = _projectsByOwner.asStateFlow()
    fun setProjectsByOwner(on: Boolean) { sp.edit().putBoolean(KEY_PROJECTS_BY_OWNER, on).apply(); _projectsByOwner.value = on }

    fun clearBookmarks() {
        _bookmarks.value = emptyList()
        sp.edit().remove(nsKey(KEY_BOOKMARKS)).apply()
    }

    private val _searches = MutableStateFlow(readList(KEY_SEARCHES))
    val searches: StateFlow<List<String>> = _searches.asStateFlow()

    fun rememberSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val next = (listOf(q) + _searches.value.filterNot { it.equals(q, true) }).take(MAX_SEARCHES)
        _searches.value = next
        writeList(KEY_SEARCHES, next)
    }

    fun forgetSearch(query: String) {
        val next = _searches.value.filterNot { it.equals(query, true) }
        _searches.value = next
        writeList(KEY_SEARCHES, next)
    }

    fun clearSearches() {
        _searches.value = emptyList()
        sp.edit().remove(KEY_SEARCHES).apply()
    }

    /** Called on sign-out so the next account doesn't inherit the previous one's history. */
    fun clearPersonal() {
        clearRecents()
        clearSearches()
        clearWatching()
        sp.edit().remove(KEY_INSTALL_PROMPTED).apply() // the next sign-in asks for repository access again
    }

    /** True once we have sent the user to GitHub's "choose repositories" page after sign-in. */
    var installPrompted: Boolean
        get() = sp.getBoolean(KEY_INSTALL_PROMPTED, false)
        set(value) { sp.edit().putBoolean(KEY_INSTALL_PROMPTED, value).apply() }

    // ----- Gists, Organizations and project boards -----

    private val _pinnedGists = MutableStateFlow(emptyList<String>())
    val pinnedGists: StateFlow<List<String>> = _pinnedGists.asStateFlow()
    fun setGistsPinned(ids: Collection<String>, pin: Boolean) {
        val next = if (pin) _pinnedGists.value + ids.filterNot { it in _pinnedGists.value } else _pinnedGists.value - ids.toSet()
        _pinnedGists.value = next
        writeList(nsKey(KEY_PINNED_GISTS), next)
    }

    private val _pinnedOrgs = MutableStateFlow(emptyList<String>())
    val pinnedOrgs: StateFlow<List<String>> = _pinnedOrgs.asStateFlow()
    fun setOrgsPinned(logins: Collection<String>, pin: Boolean) {
        val next = if (pin) _pinnedOrgs.value + logins.filterNot { it in _pinnedOrgs.value } else _pinnedOrgs.value - logins.toSet()
        _pinnedOrgs.value = next
        writeList(nsKey(KEY_PINNED_ORGS), next)
    }

    private val _gistSort = MutableStateFlow(
        runCatching { GistSort.valueOf(sp.getString(KEY_GIST_SORT, null) ?: "UPDATED") }.getOrDefault(GistSort.UPDATED),
    )
    val gistSort: StateFlow<GistSort> = _gistSort.asStateFlow()
    fun setGistSort(sort: GistSort) { sp.edit().putString(KEY_GIST_SORT, sort.name).apply(); _gistSort.value = sort }

    private val _gistFileNames = MutableStateFlow(sp.getBoolean(KEY_GIST_FILE_NAMES, true))
    val gistFileNames: StateFlow<Boolean> = _gistFileNames.asStateFlow()
    fun setGistFileNames(on: Boolean) { sp.edit().putBoolean(KEY_GIST_FILE_NAMES, on).apply(); _gistFileNames.value = on }

    private val _orgSort = MutableStateFlow(
        runCatching { OrgSort.valueOf(sp.getString(KEY_ORG_SORT, null) ?: "GITHUB") }.getOrDefault(OrgSort.GITHUB),
    )
    val orgSort: StateFlow<OrgSort> = _orgSort.asStateFlow()
    fun setOrgSort(sort: OrgSort) { sp.edit().putString(KEY_ORG_SORT, sort.name).apply(); _orgSort.value = sort }

    private val _boardAsList = MutableStateFlow(sp.getBoolean(KEY_BOARD_AS_LIST, false))
    val boardAsList: StateFlow<Boolean> = _boardAsList.asStateFlow()
    fun setBoardAsList(on: Boolean) { sp.edit().putBoolean(KEY_BOARD_AS_LIST, on).apply(); _boardAsList.value = on }

    private val _boardSort = MutableStateFlow(
        runCatching { BoardSort.valueOf(sp.getString(KEY_BOARD_SORT, null) ?: "PROJECT") }.getOrDefault(BoardSort.PROJECT),
    )
    val boardSort: StateFlow<BoardSort> = _boardSort.asStateFlow()
    fun setBoardSort(sort: BoardSort) { sp.edit().putString(KEY_BOARD_SORT, sort.name).apply(); _boardSort.value = sort }

    private val _boardHideEmpty = MutableStateFlow(sp.getBoolean(KEY_BOARD_HIDE_EMPTY, false))
    val boardHideEmpty: StateFlow<Boolean> = _boardHideEmpty.asStateFlow()
    fun setBoardHideEmpty(on: Boolean) { sp.edit().putBoolean(KEY_BOARD_HIDE_EMPTY, on).apply(); _boardHideEmpty.value = on }

    private val _boardHideDone = MutableStateFlow(sp.getBoolean(KEY_BOARD_HIDE_DONE, false))
    val boardHideDone: StateFlow<Boolean> = _boardHideDone.asStateFlow()
    fun setBoardHideDone(on: Boolean) { sp.edit().putBoolean(KEY_BOARD_HIDE_DONE, on).apply(); _boardHideDone.value = on }

    // ----- Statistics screen -----

    private val _statsRange = MutableStateFlow(
        runCatching { StatsRange.valueOf(sp.getString(KEY_STATS_RANGE, null) ?: "WEEK") }.getOrDefault(StatsRange.WEEK),
    )
    val statsRange: StateFlow<StatsRange> = _statsRange.asStateFlow()
    fun setStatsRange(range: StatsRange) { sp.edit().putString(KEY_STATS_RANGE, range.name).apply(); _statsRange.value = range }

    private val _hiddenStats = MutableStateFlow(readList(KEY_STATS_HIDDEN).toSet())
    /** Names of the statistics cards switched off. */
    val hiddenStats: StateFlow<Set<String>> = _hiddenStats.asStateFlow()
    fun setStatsCardShown(name: String, shown: Boolean) {
        val next = if (shown) _hiddenStats.value - name else _hiddenStats.value + name
        _hiddenStats.value = next
        writeList(KEY_STATS_HIDDEN, next.toList())
    }

    private fun readList(key: String): List<String> =
        sp.getString(key, "").orEmpty().split('\n').filter { it.isNotBlank() }

    private fun writeList(key: String, list: List<String>) {
        sp.edit().putString(key, list.joinToString("\n")).apply()
    }

    companion object {
        const val MIN_FONT_SIZE = 10f
        const val MAX_FONT_SIZE = 18f
        const val DEFAULT_FONT_SIZE = 12.5f

        /** GitHub's search allows about 30 requests a minute, and Home asks three questions per check, so stay well under. */
        const val MIN_AUTO_REFRESH = 10
        const val MAX_AUTO_REFRESH = 600
        const val DEFAULT_AUTO_REFRESH = 30

        private const val KEY_HAPTICS = "haptics"
        private const val KEY_APP_LOCK = "app_lock"
        private const val KEY_LOCK_TIMEOUT = "app_lock_timeout"
        private const val KEY_HIDE_RECENTS = "hide_in_recents"
        private const val KEY_THEME = "theme"
        private const val KEY_FILE_ICONS = "file_icons"
        private const val KEY_DYNAMIC = "dynamic"
        private const val KEY_BLACK = "black"
        private const val KEY_INTRO = "intro_seen"
        private const val KEY_INSTALL_PROMPTED = "install_prompted"
        private const val KEY_WRAP = "wrap"
        private const val KEY_TAB_WIDTH = "editor_tab_width"
        private const val KEY_USE_TABS = "editor_use_tabs"
        private const val KEY_AUTO_INDENT = "editor_auto_indent"
        private const val KEY_AUTO_PAIR = "editor_auto_pair"
        private const val KEY_HIGHLIGHT_LINE = "editor_highlight_line"
        private const val KEY_LINE_NUMBERS = "line_numbers"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_RENDER_MD = "render_md"
        private const val KEY_START = "start_tab"
        private const val KEY_AUTO_REFRESH = "auto_refresh_seconds"
        private const val KEY_RECENTS = "recents"
        private const val KEY_SEARCHES = "searches"
        private const val KEY_PINNED = "pinned_repos"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_NS_MIGRATED = "per_account_lists"
        private const val GUEST = "~"
        private const val KEY_NOTIFY = "notify"
        private const val KEY_WATCHED = "watched_runs"
        private const val KEY_NOTIFY_REPOS = "notify_repos"
        private const val KEY_ON_SUCCESS = "notify_success"
        private const val KEY_ON_FAILURE = "notify_failure"
        private const val KEY_ON_CANCEL = "notify_cancel"
        private const val KEY_ONLY_MINE = "notify_mine"
        private const val KEY_QUIET_ON = "quiet_on"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"
        private const val KEY_LIVE = "notify_live"
        private const val KEY_LIVE_DISMISSED = "notify_live_dismissed"
        private const val KEY_FREQUENCY = "notify_frequency"
        private const val KEY_BLOCK_EXPLAINED = "notify_block_explained"
        private const val KEY_MY_LOGIN = "my_login"
        private const val KEY_NOTIFIED = "notified_runs"
        private const val KEY_FINISHED = "finished_runs"
        private const val KEY_SCOPE = "notify_scope"
        private const val KEY_SCOPE_SINCE = "notify_scope_since"
        private const val KEY_MUTED = "notify_muted"
        private const val KEY_INBOX_SEEN = "inbox_seen"
        private const val KEY_INBOX_READ = "inbox_read"
        private const val KEY_INBOX_UNREAD = "inbox_unread"
        private const val KEY_INBOX_CLEARED = "inbox_cleared"
        private const val KEY_INBOX_LEAVE = "inbox_mark_on_leave"
        private const val KEY_INBOX_OPEN = "inbox_mark_on_open"
        private const val KEY_INBOX_GROUP = "inbox_group_by_day"
        private const val KEY_TRACK_RECENTS = "track_recents"
        private const val KEY_RECENT_SORT = "recent_sort"
        private const val KEY_BOOKMARK_SORT = "bookmark_sort"
        private const val KEY_PINNED_PROJECTS = "pinned_projects"
        private const val KEY_PROJECT_SORT = "project_sort"
        private const val KEY_PROJECTS_BY_OWNER = "projects_by_owner"
        private const val KEY_STAR_SORT = "starred_sort"
        private const val KEY_PINNED_GISTS = "pinned_gists"
        private const val KEY_PINNED_ORGS = "pinned_orgs"
        private const val KEY_GIST_SORT = "gist_sort"
        private const val KEY_STATS_RANGE = "stats_range"
        private const val KEY_STATS_HIDDEN = "stats_hidden"
        private const val KEY_GIST_FILE_NAMES = "gist_file_names"
        private const val KEY_ORG_SORT = "org_sort"
        private const val KEY_BOARD_AS_LIST = "board_as_list"
        private const val KEY_BOARD_SORT = "board_sort"
        private const val KEY_BOARD_HIDE_EMPTY = "board_hide_empty"
        private const val KEY_BOARD_HIDE_DONE = "board_hide_done"
        private const val MAX_MARKS = 400
        private const val KEY_REQUEST_LOG = "watch_requests"
        private const val MAX_NOTIFIED = 300
        private const val MAX_FINISHED = 30
        private const val MAX_REQUEST_LOG = 600
        private const val MAX_RECENTS = 20
        private const val MAX_BOOKMARKS = 200
        private const val MAX_SEARCHES = 8
    }
}
