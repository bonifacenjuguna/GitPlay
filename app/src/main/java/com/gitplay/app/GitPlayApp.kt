package com.gitplay.app

import android.app.Application
import android.content.Context
import com.gitplay.app.data.AuthInterceptor
import com.gitplay.app.data.AuthRepository
import com.gitplay.app.data.DeepLink
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.components.approveInBrowser
import com.gitplay.app.data.GitHubApi
import com.gitplay.app.data.GitHubOAuthApi
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.RevalidateInterceptor
import com.gitplay.app.data.StatsInterceptor
import com.gitplay.app.data.UsageStats
import com.gitplay.app.data.TokenStore
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.notify.RunNotifier
import com.gitplay.app.notify.RunWatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

class GitPlayApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.gitplay.app.data.CrashLog.install(this)
        com.gitplay.app.data.CrashLog.recoverIfLooping(this) // before anything reads saved state
        container = AppContainer(this)
        // Staying up for 20 seconds counts as healthy and forgets earlier crashes.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ com.gitplay.app.data.CrashLog.markStable(this) }, 20_000)
        // Each start-up step is on its own: one that fails (a notification channel, a widget, a shortcut) must
        // never stop the app from opening.
        step("channels") { RunNotifier.ensureChannels(this) }
        step("download channel") { com.gitplay.app.ui.downloads.Downloads.ensureChannel(this) }
        step("download count") { com.gitplay.app.ui.downloads.Downloads.refreshUnseen(this) }
        step("network") { com.gitplay.app.data.NetworkMonitor.start(this) }
        step("watching") { RunWatcher.sync(this) } // picks the watching back up after a reboot or an app update
        step("pipeline watching") { com.gitplay.app.notify.PipelineWatcher.sync(this) }
        step("shortcuts") { com.gitplay.app.shortcuts.AppShortcuts.start(this) }
        step("widgets") { com.gitplay.app.widget.WidgetSync.start(this) }
    }

    private inline fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            android.util.Log.w("GitPlay", "Start-up step failed: $name", e)
        }
    }
}

/** Saved GitHub answers: never more than 24 MB, emptied when above 16 MB at start and at least every 3 days. */
private const val CACHE_LIMIT_BYTES = 24L * 1024 * 1024
private const val CACHE_CLEAN_ABOVE_BYTES = 16L * 1024 * 1024
private const val CACHE_MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val tokenStore = TokenStore(context)
    val prefs = UserPrefs(context).also { it.bindAccount(tokenStore.activeLogin.value) }

    /** Which Space (Personal or an organization) each account was last viewing. Never touches the token. */
    val spaces = com.gitplay.app.data.SpaceStore(
        object : com.gitplay.app.data.SpaceStorage {
            override fun get(key: String): String? = prefs.spaceGet(key)
            override fun put(key: String, value: String?) = prefs.spacePut(key, value)
        },
        tokenStore.activeLogin.value,
    )

    /** The biometric / screen-lock gate in front of the whole app (Settings > Security). */
    val lock = com.gitplay.app.ui.lock.AppLock(prefs)

    /** Local, on-device usage statistics for the Statistics screen. */
    val stats = UsageStats(context)

    /** Set when a github.com link is opened with GitPlay; consumed by the navigation host. */
    val pendingLink = MutableStateFlow<DeepLink?>(null)

    /** Set by a shortcut or widget that needs Home to do something (open Work, start a new issue); Home clears it. */
    val homeCommand = MutableStateFlow<com.gitplay.app.data.LaunchTarget?>(null)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = false
    }
    private val converter = json.asConverterFactory("application/json".toMediaType())

    /** GitHub answers conditional requests (ETag) for free, so a disk cache saves rate limit and data. */
    private val httpCache = Cache(File(context.cacheDir, "http-v2"), CACHE_LIMIT_BYTES).also {
        // Responses saved by older versions carry the old freshness rules and would keep showing stale lists.
        runCatching { File(context.cacheDir, "http").deleteRecursively() }
    }

    init {
        // The cache cleans itself: emptied every few days and whenever it grows past a limit.
        // Off the main thread, because it touches the disk. OkHttp's own limit below still trims the oldest entries.
        Thread {
            runCatching {
                val state = appContext.getSharedPreferences("gitplay_cache", Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val last = state.getLong("last_purge", 0L)
                val tooOld = last != 0L && (now - last > CACHE_MAX_AGE_MS || last > now)
                if (tooOld || httpCache.size() > CACHE_CLEAN_ABOVE_BYTES) httpCache.evictAll()
                if (last == 0L || tooOld) state.edit().putLong("last_purge", now).apply()
            }
        }.apply { isDaemon = true }.start()
    }

    val apiClient = OkHttpClient.Builder()
        .cache(httpCache)
        .addInterceptor(StatsInterceptor(stats))
        .addInterceptor(AuthInterceptor(tokenStore))
        .addInterceptor(com.gitplay.app.data.RateGateInterceptor()) // stops asking while GitHub says to wait
        .addInterceptor(com.gitplay.app.data.RetryInterceptor()) // repeats a read when the connection drops
        .addNetworkInterceptor(RevalidateInterceptor())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val plainClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(GitHubApi::class.java)

    /** Collaborators, keys, webhooks and the other repository administration calls. */
    val repoAdmin = com.gitplay.app.data.RepoAdmin(
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(apiClient)
            .addConverterFactory(converter)
            .build()
            .create(com.gitplay.app.data.RepoAdminApi::class.java),
    )

    private val oauthApi: GitHubOAuthApi = Retrofit.Builder()
        .baseUrl("https://github.com/")
        .client(plainClient)
        .addConverterFactory(converter)
        .build()
        .create(GitHubOAuthApi::class.java)

    /** Public feedback board on the website. */
    val feedback = com.gitplay.app.data.FeedbackClient(plainClient)

    val gitHub = GitHubRepository(api)
    /** Deleted things, and repositories that haven't been published. Both live in app-private storage. */
    val trash = com.gitplay.app.data.TrashStore(File(context.filesDir, "trash"))
    val localRepos = com.gitplay.app.local.LocalRepoStore(File(context.filesDir, "local-repos"))

    init {
        gitHub.trash = trash
        gitHub.account = { tokenStore.activeLogin.value }
    }

    val releaseUploader = com.gitplay.app.data.upload.ReleaseUploader(appContext, apiClient, gitHub, tokenStore)
    val projects = com.gitplay.app.data.ProjectsClient(api)
    val auth = AuthRepository(oauthApi, tokenStore, context)
    val providers = com.gitplay.app.data.ProviderStore(context, tokenStore, plainClient)

    /** Pinned pipelines, their last results and the review list the widgets show. */
    val pipelines = com.gitplay.app.data.PipelineStore(context)

    init {
        com.gitplay.app.ui.report.BlockList.remote = object : com.gitplay.app.ui.report.BlockRemote {
            override suspend fun block(login: String) = gitHub.blockUser(login)
            override suspend fun unblock(login: String) = gitHub.unblockUser(login)
            override suspend fun list() = gitHub.myBlockedLogins()
            override fun explain(e: Throwable) = e.toUserMessage()
            override suspend fun approve(context: Context, open: (String) -> Unit) = auth.approveInBrowser(context, open)
        }
    }

    /** Disk size of cached responses, in bytes. */
    fun cacheSize(): Long = runCatching { httpCache.size() }.getOrDefault(0L)

    /**
     * Settings > Reset > Erase everything. Signs out every account, forgets every setting and statistic, empties the
     * cache and stops all notifications. Files you downloaded stay where they are. The caller restarts the app afterwards.
     * Call off the main thread.
     */
    fun eraseEverything() {
        prefs.stopAllWatching()
        tokenStore.removeAll()
        providers.removeAll()
        pipelines.clear()
        com.gitplay.app.notify.PipelineWatcher.sync(appContext)
        RunWatcher.sync(appContext) // cancels polling while the watch list is already empty
        androidx.core.app.NotificationManagerCompat.from(appContext).cancelAll()
        stats.reset()
        clearCache()
        prefs.wipeEverything()
        // Unsaved editor text is kept in app-private drafts; erasing everything must take them too.
        runCatching { java.io.File(appContext.filesDir, "editor-drafts").deleteRecursively() }
        runCatching { java.io.File(appContext.filesDir, "trash").deleteRecursively() }
        runCatching { java.io.File(appContext.filesDir, "local-repos").deleteRecursively() }
        listOf("gitplay_stats", "gitplay_login", "feedback_card", "gitplay_widgets", "gitplay_studio").forEach {
            appContext.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    /** Wipes cached API responses (used on sign-out and from Settings). Call off the main thread. */
    fun clearCache() {
        runCatching { httpCache.evictAll() }
    }
}
