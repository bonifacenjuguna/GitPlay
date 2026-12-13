package com.gitplay.app.data

import android.content.Context
import android.os.Build
import com.gitplay.app.BuildConfig
import java.io.File

/**
 * Remembers the last crash so the next launch can say so and offer the details, instead of the app just vanishing.
 * The report stays on the phone until the person chooses to share it.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"

    private const val STATE = "gitplay_crashes"
    private const val KEY_TIMES = "times"
    private const val KEY_RECOVERED = "recovered_at"
    private const val KEY_NOTICE = "notice"
    private val KEEP = setOf("app_lock", "app_lock_timeout", "hide_in_recents") // the lock is never switched off by a clean-up

    private fun state(c: Context) = c.applicationContext.getSharedPreferences(STATE, Context.MODE_PRIVATE)

    private fun times(c: Context): List<Long> =
        state(c).getString(KEY_TIMES, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    fun install(context: Context) {
        val dir = context.applicationContext.filesDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val now = System.currentTimeMillis()
                val kept = (times(context) + now).filter { it > now - CrashLoop.WINDOW_MS }.takeLast(10)
                state(context).edit().putString(KEY_TIMES, kept.joinToString(",")).commit()
            }
            runCatching {
                val text = CrashReport.format(
                    thread.name, error, BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT,
                    "${Build.MANUFACTURER} ${Build.MODEL}", System.currentTimeMillis(),
                )
                File(dir, FILE).writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report from the last crash, once. Reading it deletes it. */
    fun take(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, FILE)
        if (!file.exists()) return null
        val text = file.readText()
        file.delete()
        text.ifBlank { null }
    }.getOrNull()

    /**
     * Call before anything reads saved state. If the app has crashed three times in five minutes, clear what could be
     * corrupt: first caches and widget data, and if that did not help, settings too (never accounts or the app lock).
     * Returns the level that was applied (0 = nothing).
     */
    fun recoverIfLooping(context: Context): Int {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val level = runCatching { CrashLoop.level(times(app), state(app).getLong(KEY_RECOVERED, 0L), now) }.getOrDefault(0)
        if (level == 0) return 0
        runCatching { File(app.cacheDir, "http-v2").deleteRecursively() }
        listOf("gitplay_widgets", "feedback_card", "gitplay_cache", "gitplay_stats").forEach {
            runCatching { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        }
        if (level == 2) runCatching {
            val prefs = app.getSharedPreferences("gitplay_prefs", Context.MODE_PRIVATE)
            val keep = prefs.all.filterKeys { it in KEEP }
            val edit = prefs.edit().clear()
            keep.forEach { (k, v) ->
                when (v) {
                    is Boolean -> edit.putBoolean(k, v)
                    is Int -> edit.putInt(k, v)
                    is Long -> edit.putLong(k, v)
                    is String -> edit.putString(k, v)
                }
            }
            edit.commit()
        }
        state(app).edit().putString(KEY_TIMES, "").putLong(KEY_RECOVERED, now)
            .putString(KEY_NOTICE, if (level == 2) "reset" else "cleaned").commit()
        return level
    }

    /** The app stayed up long enough to count as healthy: forget earlier crashes. */
    fun markStable(context: Context) {
        runCatching { state(context).edit().putString(KEY_TIMES, "").remove(KEY_RECOVERED).apply() }
    }

    /** What to tell the person after an automatic clean-up, once. */
    fun takeRecoveryNotice(context: Context): String? = runCatching {
        val s = state(context)
        val kind = s.getString(KEY_NOTICE, null) ?: return null
        s.edit().remove(KEY_NOTICE).apply()
        if (kind == "reset") "GitPlay kept crashing, so it reset its settings. Your accounts and app lock were kept, and files in Downloads are untouched."
        else "GitPlay kept crashing, so it cleared its saved data and widgets. Your accounts and settings were kept."
    }.getOrNull()
}
