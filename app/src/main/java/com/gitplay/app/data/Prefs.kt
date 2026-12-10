package com.gitplay.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Which tab GitPlay opens on. */
enum class StartTab(val label: String) {
    HOME("Home"), REPOS("Repositories"), WORK("Work"), EXPLORE("Explore")
}

/** A GitHub link opened from outside the app. */
sealed interface DeepLink {
    data class Repo(val owner: String, val name: String) : DeepLink
    data class User(val login: String) : DeepLink
    data class Thread(val owner: String, val name: String, val number: Int) : DeepLink
    data class Commit(val owner: String, val name: String, val sha: String) : DeepLink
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

    private val _dynamicColor = MutableStateFlow(sp.getBoolean(KEY_DYNAMIC, false))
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

    // ----- Reading -----

    private val _wrapLines = MutableStateFlow(sp.getBoolean(KEY_WRAP, false))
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

    // ----- History -----

    private val _recents = MutableStateFlow(readList(KEY_RECENTS))
    /** Recently opened repositories ("owner/name"), newest first. */
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    fun markViewed(fullName: String) {
        val next = (listOf(fullName) + _recents.value.filterNot { it.equals(fullName, true) }).take(MAX_RECENTS)
        _recents.value = next
        writeList(KEY_RECENTS, next)
    }

    fun clearRecents() {
        _recents.value = emptyList()
        sp.edit().remove(KEY_RECENTS).apply()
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
        sp.edit().remove(KEY_INSTALL_PROMPTED).apply() // the next sign-in asks for repository access again
    }

    /** True once we have sent the user to GitHub's "choose repositories" page after sign-in. */
    var installPrompted: Boolean
        get() = sp.getBoolean(KEY_INSTALL_PROMPTED, false)
        set(value) { sp.edit().putBoolean(KEY_INSTALL_PROMPTED, value).apply() }

    private fun readList(key: String): List<String> =
        sp.getString(key, "").orEmpty().split('\n').filter { it.isNotBlank() }

    private fun writeList(key: String, list: List<String>) {
        sp.edit().putString(key, list.joinToString("\n")).apply()
    }

    companion object {
        const val MIN_FONT_SIZE = 10f
        const val MAX_FONT_SIZE = 18f
        const val DEFAULT_FONT_SIZE = 12.5f

        private const val KEY_THEME = "theme"
        private const val KEY_DYNAMIC = "dynamic"
        private const val KEY_BLACK = "black"
        private const val KEY_INSTALL_PROMPTED = "install_prompted"
        private const val KEY_WRAP = "wrap"
        private const val KEY_LINE_NUMBERS = "line_numbers"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_RENDER_MD = "render_md"
        private const val KEY_START = "start_tab"
        private const val KEY_RECENTS = "recents"
        private const val KEY_SEARCHES = "searches"
        private const val MAX_RECENTS = 10
        private const val MAX_SEARCHES = 8
    }
}
