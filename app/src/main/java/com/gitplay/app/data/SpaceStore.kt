package com.gitplay.app.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** A tiny key-value store, so the logic below can be tested without Android. */
interface SpaceStorage {
    fun get(key: String): String?

    /** A null [value] removes the key. */
    fun put(key: String, value: String?)
}

enum class OrgsStatus { LOADING, LOADED, FAILED }

/** The organizations of the active account: fresh, still loading (showing the saved copy) or failed (same copy). */
data class OrgsState(val orgs: List<SpaceOrg> = emptyList(), val status: OrgsStatus = OrgsStatus.LOADING)

/**
 * Which Space the app shows, per account. Switching Space never touches the token and never resets anything:
 * only an account change loads another saved Space.
 *
 * Saved as `space@<account>`, `space_prev@<account>`, `space_orgs@<account>` and `space_recents@<account>`.
 */
class SpaceStore(private val storage: SpaceStorage, initialAccount: String?) {
    private var account: String? = initialAccount?.lowercase()

    private val _current = MutableStateFlow<Space>(Space.Personal)
    val current: StateFlow<Space> = _current.asStateFlow()

    private val _previous = MutableStateFlow<Space?>(null)
    /** Where long-pressing the pill goes back to. */
    val previous: StateFlow<Space?> = _previous.asStateFlow()

    private val _orgs = MutableStateFlow(OrgsState())
    val orgs: StateFlow<OrgsState> = _orgs.asStateFlow()

    private val _recents = MutableStateFlow<List<String>>(emptyList())
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** One-off messages, such as "You’re no longer in X". */
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private val _request = MutableStateFlow<SpaceRequest?>(null)
    /** A wish from outside Home (an organization row, a Pulse button). Home clears it once it has acted. */
    val request: StateFlow<SpaceRequest?> = _request.asStateFlow()

    init { load() }

    private fun key(base: String) = "$base@${account ?: ""}"

    private fun put(base: String, value: String?) {
        if (account == null) return
        storage.put(key(base), value)
    }

    private fun load() {
        val acct = account
        if (acct == null) {
            _current.value = Space.Personal
            _previous.value = null
            _orgs.value = OrgsState()
            _recents.value = emptyList()
            return
        }
        _current.value = Space.fromKey(storage.get(key(KEY_SPACE)))
        _previous.value = storage.get(key(KEY_PREVIOUS))?.let { Space.fromKey(it) }
        _orgs.value = OrgsState(decodeOrgCache(storage.get(key(KEY_ORGS))), OrgsStatus.LOADING)
        _recents.value = storage.get(key(KEY_RECENTS))?.split(',')?.filter { validOrgLogin(it) }.orEmpty().take(MAX_RECENTS)
    }

    /** Enters [space]. The one we leave becomes the "previous" one. */
    fun enter(space: Space) {
        val before = _current.value
        if (space == before) return
        _previous.value = before
        _current.value = space
        put(KEY_SPACE, space.key())
        put(KEY_PREVIOUS, before.key())
        if (space is Space.Org) {
            val next = (listOf(space.login.lowercase()) + _recents.value.filterNot { it.equals(space.login, ignoreCase = true) }).take(MAX_RECENTS)
            _recents.value = next
            put(KEY_RECENTS, next.joinToString(","))
        }
    }

    /** Back to where you just were (long-press on the pill). */
    fun swapBack() {
        val target = _previous.value ?: return
        enter(target)
    }

    /** The organization list arrived. A saved organization that is no longer in it drops you back to Personal. */
    fun onOrgsLoaded(list: List<SpaceOrg>) {
        val clean = list.filter { validOrgLogin(it.login) }
        _orgs.value = OrgsState(clean, OrgsStatus.LOADED)
        put(KEY_ORGS, encodeOrgCache(clean))
        val resolution = resolveSpace(_current.value, clean.map { it.login })
        resolution.left?.let { left ->
            _current.value = Space.Personal
            _previous.value = null
            put(KEY_SPACE, "")
            put(KEY_PREVIOUS, null)
            _notices.tryEmit(leftSpaceNotice(displayLogin(left)))
        }
        val prev = _previous.value
        if (prev is Space.Org && clean.none { it.login.equals(prev.login, ignoreCase = true) }) {
            _previous.value = null
            put(KEY_PREVIOUS, null)
        }
    }

    /** Loading failed: keep the saved copy and say so. */
    fun onOrgsFailed() {
        _orgs.value = OrgsState(_orgs.value.orgs, OrgsStatus.FAILED)
    }

    /** You left [login] from the app. Falls back to Personal if you were viewing it. */
    fun onLeft(login: String) {
        val remaining = _orgs.value.orgs.filterNot { it.login.equals(login, ignoreCase = true) }
        _orgs.value = _orgs.value.copy(orgs = remaining)
        put(KEY_ORGS, encodeOrgCache(remaining))
        val here = _current.value
        if (here is Space.Org && here.login.equals(login, ignoreCase = true)) {
            _current.value = Space.Personal
            _previous.value = null
            put(KEY_SPACE, "")
            put(KEY_PREVIOUS, null)
            _notices.tryEmit(leftSpaceNotice(displayLogin(login)))
        } else {
            val prev = _previous.value
            if (prev is Space.Org && prev.login.equals(login, ignoreCase = true)) {
                _previous.value = null
                put(KEY_PREVIOUS, null)
            }
        }
    }

    /** The active account changed: show that account's saved Space, and drop the other account's list at once. */
    fun onAccountChanged(login: String?) {
        val id = login?.lowercase()
        if (id == account) return
        account = id
        _request.value = null
        load()
    }

    /** Forgets everything saved for [login] (sign-out or removing the account). */
    fun clearAccount(login: String?) {
        val id = login?.lowercase() ?: return
        ALL_KEYS.forEach { storage.put("$it@$id", null) }
        if (id == account) {
            _current.value = Space.Personal
            _previous.value = null
            _orgs.value = OrgsState()
            _recents.value = emptyList()
        }
    }

    fun request(request: SpaceRequest) { _request.value = request }
    fun consumeRequest() { _request.value = null }

    /** The login as GitHub spells it, when the list knows it. */
    fun displayLogin(login: String): String =
        _orgs.value.orgs.firstOrNull { it.login.equals(login, ignoreCase = true) }?.login ?: login

    companion object {
        const val KEY_SPACE = "space"
        const val KEY_PREVIOUS = "space_prev"
        const val KEY_ORGS = "space_orgs"
        const val KEY_RECENTS = "space_recents"
        val ALL_KEYS = listOf(KEY_SPACE, KEY_PREVIOUS, KEY_ORGS, KEY_RECENTS)
        private const val MAX_RECENTS = 5
    }
}
