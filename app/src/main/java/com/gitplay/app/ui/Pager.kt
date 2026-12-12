package com.gitplay.app.ui

import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.report.BlockList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State of any paged list in the app (commits, issues, releases, followers …). */
data class PageState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
    /** Total matches when the API reports one (search endpoints). */
    val total: Int? = null,
)

/**
 * One paged list. [fetch] returns a page of items and, optionally, the server's total count.
 * It may read mutable filters from its owner; call [refresh] after changing them.
 */
class Pager<T>(
    private val scope: CoroutineScope,
    private val pageSize: Int = 30,
    private val fetch: suspend (page: Int) -> Pair<List<T>, Int?>,
) {
    private val _state = MutableStateFlow(PageState<T>())
    val state: StateFlow<PageState<T>> = _state.asStateFlow()
    private var page = 1
    private var job: Job? = null
    /** Bumped whenever the list is reloaded or reset, so a quiet refresh that was in flight can tell it is out of date. */
    private var generation = 0

    /** Loads the first page the first time it's needed. */
    fun ensureLoaded() {
        val s = _state.value
        if (!s.loaded && !s.loading) refresh()
    }

    fun refresh() {
        generation++
        job?.cancel()
        page = 1
        _state.value = PageState(loading = true)
        launchFetch(reset = true)
    }

    /** Pull to refresh: keeps what is on screen until the new first page arrives. */
    fun reload() {
        if (!_state.value.loaded) return refresh()
        generation++
        job?.cancel()
        _state.update { it.copy(refreshing = true, loading = false, loadingMore = false, error = null) }
        launchFetch(reset = true)
    }

    /**
     * Auto refresh: fetches the first page in the background and swaps it in only if something changed.
     * No spinner, no flicker. It stays out of the way when the user has scrolled on to later pages,
     * or while another load is running, and ignores failures (the list on screen is still right).
     */
    fun quietReload() {
        val s = _state.value
        if (!s.loaded || s.loading || s.refreshing || s.loadingMore || s.items.size > pageSize) return
        val started = generation
        scope.launch {
            val (fresh, total) = try {
                fetch(1)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return@launch
            }
            _state.update { cur ->
                when {
                    started != generation || cur.loading || cur.refreshing || cur.loadingMore || cur.items.size > pageSize -> cur
                    cur.items == fresh && (total == null || cur.total == total) -> cur
                    else -> cur.copy(items = fresh.filterNot(BlockList::hides), total = total ?: cur.total, endReached = fresh.size < pageSize, error = null)
                }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (!s.loaded || s.loading || s.loadingMore || s.refreshing || s.endReached) return
        _state.update { it.copy(loadingMore = true, error = null) }
        launchFetch(reset = false)
    }

    fun reset() {
        generation++
        job?.cancel()
        page = 1
        _state.value = PageState()
    }

    /** Applies a local edit (for example prepending a freshly created issue). */
    fun update(transform: (List<T>) -> List<T>) {
        _state.update { it.copy(items = transform(it.items)) }
    }

    private fun launchFetch(reset: Boolean) {
        val requested = if (reset) 1 else page
        job = scope.launch {
            try {
                val (items, total) = fetch(requested)
                page = requested + 1
                _state.update {
                    it.copy(
                        items = (if (reset) items else it.items + items).filterNot(BlockList::hides),
                        loading = false,
                        refreshing = false,
                        loadingMore = false,
                        loaded = true,
                        error = null,
                        endReached = items.size < pageSize,
                        total = total ?: it.total,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update {
                    it.copy(loading = false, refreshing = false, loadingMore = false, loaded = true, error = e.toUserMessage())
                }
            }
        }
    }
}
