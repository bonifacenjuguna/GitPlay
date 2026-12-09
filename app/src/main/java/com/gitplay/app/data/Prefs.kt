package com.gitplay.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** A repository (optionally one issue or pull request) from a GitHub link opened outside the app. */
data class RepoRef(
    val owner: String,
    val name: String,
    /** "issue" or "pull" when the link points at one; otherwise null. */
    val kind: String? = null,
    val number: Int? = null,
)

/** Small on-device preferences: appearance, code viewer, favorites and recently viewed repositories. */
class UserPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("gitplay_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        sp.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    private val _wrapLines = MutableStateFlow(sp.getBoolean(KEY_WRAP, false))
    val wrapLines: StateFlow<Boolean> = _wrapLines.asStateFlow()

    fun setWrapLines(wrap: Boolean) {
        sp.edit().putBoolean(KEY_WRAP, wrap).apply()
        _wrapLines.value = wrap
    }

    private val _favorites = MutableStateFlow(readList(KEY_FAVORITES))
    /** Full names ("owner/name"), newest first. */
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun toggleFavorite(fullName: String) {
        val current = _favorites.value
        val next = if (current.any { it.equals(fullName, true) }) {
            current.filterNot { it.equals(fullName, true) }
        } else {
            listOf(fullName) + current
        }
        _favorites.value = next
        writeList(KEY_FAVORITES, next)
    }

    private val _recents = MutableStateFlow(readList(KEY_RECENTS))
    /** Recently opened repositories, newest first. */
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    fun markViewed(fullName: String) {
        val next = (listOf(fullName) + _recents.value.filterNot { it.equals(fullName, true) }).take(MAX_RECENTS)
        _recents.value = next
        writeList(KEY_RECENTS, next)
    }

    /** Called on sign-out so the next account doesn't inherit the previous one's history. */
    fun clearPersonal() {
        _favorites.value = emptyList()
        _recents.value = emptyList()
        sp.edit().remove(KEY_FAVORITES).remove(KEY_RECENTS).apply()
    }

    private fun readList(key: String): List<String> =
        sp.getString(key, "").orEmpty().split('\n').filter { it.isNotBlank() }

    private fun writeList(key: String, list: List<String>) {
        sp.edit().putString(key, list.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_WRAP = "wrap"
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENTS = "recents"
        const val MAX_RECENTS = 8
    }
}
