package com.gitplay.app.widget

import android.content.Context

/** The last counts the Work widget showed, kept on this device so the widget has something to draw offline. */
internal object WidgetData {
    private const val FILE = "gitplay_widgets"
    private const val UNKNOWN = -1

    class Counts(val assigned: Int?, val pulls: Int?, val reviews: Int?, val at: Long)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Counts for [login]; a different account's numbers are never shown. */
    fun load(context: Context, login: String?): Counts {
        val sp = prefs(context)
        if (login == null || !login.equals(sp.getString("login", null), ignoreCase = true)) return Counts(null, null, null, 0L)
        fun get(key: String) = sp.getInt(key, UNKNOWN).takeIf { it >= 0 }
        return Counts(get("assigned"), get("pulls"), get("reviews"), sp.getLong("at", 0L))
    }

    /** Keeps the old number for anything that failed to load (null). Starts fresh when the account changed. */
    fun save(context: Context, login: String?, assigned: Int?, pulls: Int?, reviews: Int?) {
        if (login == null) return
        val sp = prefs(context)
        val same = login.equals(sp.getString("login", null), ignoreCase = true)
        fun merged(key: String, fresh: Int?) = fresh ?: if (same) sp.getInt(key, UNKNOWN) else UNKNOWN
        val edit = sp.edit()
            .putString("login", login)
            .putInt("assigned", merged("assigned", assigned))
            .putInt("pulls", merged("pulls", pulls))
            .putInt("reviews", merged("reviews", reviews))
        if (assigned != null || pulls != null || reviews != null) edit.putLong("at", System.currentTimeMillis())
        edit.apply()
    }
}
