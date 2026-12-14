package com.gitplay.app.ui.editor

import android.content.Context

/** Studio's pins, projects and sort order, kept on the phone. Files themselves live in Downloads/GitPlay. */
object StudioStore {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("gitplay_studio", Context.MODE_PRIVATE)

    fun load(c: Context): StudioState = StudioCodec.decode(runCatching { sp(c).getString("state", null) }.getOrNull())

    fun save(c: Context, state: StudioState) {
        runCatching { sp(c).edit().putString("state", StudioCodec.encode(state)).apply() }
    }

    /** The file that was open in the editor and wasn't closed (app killed, or left with unsaved work). Null once closed. */
    fun resume(c: Context): String? = runCatching { sp(c).getString("resume", null) }.getOrNull()

    fun setResume(c: Context, uri: String?) {
        runCatching { sp(c).edit().apply { if (uri == null) remove("resume") else putString("resume", uri) }.apply() }
    }

    fun sort(c: Context): StudioSort =
        runCatching { StudioSort.valueOf(sp(c).getString("sort", null).orEmpty()) }.getOrDefault(StudioSort.RECENT)

    fun setSort(c: Context, sort: StudioSort) {
        runCatching { sp(c).edit().putString("sort", sort.name).apply() }
    }
}
