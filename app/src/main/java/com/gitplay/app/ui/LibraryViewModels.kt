package com.gitplay.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.safeCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Details for repositories that are only remembered by name (bookmarks, recently viewed).
 * Rows ask for what they show as they scroll into view, so a long list never fires a burst of requests.
 * Answers come from GitHub's HTTP cache whenever they can.
 */
class SavedReposViewModel(private val gitHub: GitHubRepository) : ViewModel() {
    private val _repos = MutableStateFlow<Map<String, GhRepo>>(emptyMap())
    /** Loaded repositories by lower-case "owner/name". */
    val repos: StateFlow<Map<String, GhRepo>> = _repos.asStateFlow()
    private val inFlight = HashSet<String>()

    /** Starts loading [fullName] unless it is loaded or on its way. */
    fun request(fullName: String) {
        val key = fullName.lowercase()
        val owner = fullName.substringBefore('/')
        val name = fullName.substringAfter('/', "")
        if (name.isEmpty() || key in _repos.value || !inFlight.add(key)) return
        viewModelScope.launch {
            safeCall { gitHub.repo(owner, name) }.onSuccess { repo -> _repos.update { it + (key to repo) } }
            inFlight.remove(key)
        }
    }

    /** Pull to refresh: forget what was loaded, rows ask for it again. */
    fun refresh() {
        _repos.value = emptyMap()
    }
}
