package com.gitplay.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A GitHub account that is signed in on this device. The token itself never leaves [TokenStore]. */
data class Account(val login: String, val name: String?, val avatarUrl: String)

/**
 * Stores GitHub access tokens encrypted with an Android Keystore AES-256-GCM key.
 *
 * One token is *active* (the one every request uses). Any number of accounts can be remembered; each keeps its own
 * encrypted copy of its token, so switching accounts is instant and needs no new sign-in.
 */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gitplay_auth", Context.MODE_PRIVATE)
    private val lock = Any()
    private val _token = MutableStateFlow(read())
    val tokenFlow: StateFlow<String?> = _token.asStateFlow()

    private val _active = MutableStateFlow(prefs.getString(KEY_ACTIVE, null))
    /** Login of the account in use. Null while a brand-new sign-in is in progress or before the profile has loaded. */
    val activeLogin: StateFlow<String?> = _active.asStateFlow()

    private val _accounts = MutableStateFlow(readEntries().map { it.account })
    /** Every account remembered on this device, in the order they were added. */
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    fun get(): String? = _token.value

    /** Where Back on the sign-in screen goes: a GitHub login, or "provider:<id>". Not saved. */
    @Volatile var returnTo: String? = null

    /** A new sign-in just produced [token]. Which account it belongs to is learned when the profile loads ([register]). */
    fun save(token: String) = synchronized(lock) {
        // If the Keystore is broken (some devices after a lock-screen change), stay signed in for this session
        // instead of crashing; the next launch asks to sign in again.
        val sealed = runCatching { encrypt(token) }.getOrNull()
        val edit = prefs.edit().remove(KEY_ACTIVE)
        if (sealed != null) edit.putString(KEY_IV, sealed.first).putString(KEY_DATA, sealed.second) else edit.remove(KEY_IV).remove(KEY_DATA)
        edit.apply()
        _active.value = null
        _token.value = token
        _scopes.value = null
    }

    /** Attaches the active token to the account it belongs to, and keeps its name and picture fresh. */
    fun register(login: String, name: String?, avatarUrl: String) = synchronized(lock) {
        val token = _token.value ?: return@synchronized
        val sealed = runCatching { encrypt(token) }.getOrNull()
        if (sealed == null) {
            _active.value = login // session only: nothing could be stored safely
            return@synchronized
        }
        val entry = Entry(Account(login, name, avatarUrl), sealed.first, sealed.second)
        val all = readEntries()
        val at = all.indexOfFirst { it.account.login.equals(login, ignoreCase = true) }
        writeEntries(if (at >= 0) all.toMutableList().also { it[at] = entry } else all + entry)
        prefs.edit().putString(KEY_ACTIVE, login).apply()
        _active.value = login
        _sessionExpired.value = false
    }

    /** Makes a remembered account the active one. False if it is unknown or its token can no longer be read. */
    fun switchTo(login: String): Boolean = synchronized(lock) {
        val entry = readEntries().firstOrNull { it.account.login.equals(login, ignoreCase = true) } ?: return false
        val token = decrypt(entry.iv, entry.data) ?: return false
        prefs.edit().putString(KEY_IV, entry.iv).putString(KEY_DATA, entry.data).putString(KEY_ACTIVE, entry.account.login).apply()
        _active.value = entry.account.login
        _sessionExpired.value = false
        _token.value = token
        _scopes.value = null
        true
    }

    /** Leaves the current account signed in (but inactive) so another one can sign in. Shows the sign-in screen. */
    fun beginAdd() = synchronized(lock) {
        prefs.edit().remove(KEY_IV).remove(KEY_DATA).remove(KEY_ACTIVE).apply()
        _active.value = null
        _token.value = null
        _scopes.value = null
    }

    /** Signs the active account out. If another account is remembered, it takes over. Returns true in that case. */
    fun signOutActive(): Boolean = synchronized(lock) {
        val gone = _active.value
        val rest = readEntries().filterNot { gone != null && it.account.login.equals(gone, ignoreCase = true) }
        writeEntries(rest)
        clearActive()
        rest.firstOrNull()?.let { return switchTo(it.account.login) }
        false
    }

    /** Forgets every remembered account and signs out. Used by Settings > Reset > Erase everything. */
    fun removeAll() = synchronized(lock) {
        writeEntries(emptyList())
        clearActive()
    }

    /** Forgets one remembered account. Removing the active one signs it out. */
    fun remove(login: String) = synchronized(lock) {
        if (login.equals(_active.value, ignoreCase = true)) signOutActive()
        else writeEntries(readEntries().filterNot { it.account.login.equals(login, ignoreCase = true) })
    }

    /** The token was rejected (revoked or expired): drop that account. Other accounts stay available on the sign-in screen. */
    fun clear() = synchronized(lock) {
        _sessionExpired.value = true
        val gone = _active.value
        if (gone != null) writeEntries(readEntries().filterNot { it.account.login.equals(gone, ignoreCase = true) })
        clearActive()
    }

    private val _scopes = kotlinx.coroutines.flow.MutableStateFlow<Set<String>?>(null)

    /** The OAuth permissions of the token in use, learned from GitHub's answers. Null until known, and for GitHub App tokens. */
    val scopes: kotlinx.coroutines.flow.StateFlow<Set<String>?> = _scopes

    /** Remembers the permissions GitHub reported for [forToken]; ignored if the account changed meanwhile. */
    fun setScopes(forToken: String, granted: Set<String>) {
        if (_token.value == forToken && _scopes.value != granted) _scopes.value = granted
    }

    private val _sessionExpired = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** True after GitHub refused the saved sign-in, until the person signs in again. The sign-in screen explains it. */
    val sessionExpired: kotlinx.coroutines.flow.StateFlow<Boolean> = _sessionExpired

    private fun clearActive() {
        prefs.edit().remove(KEY_IV).remove(KEY_DATA).remove(KEY_ACTIVE).apply()
        _active.value = null
        _token.value = null
        _scopes.value = null
    }

    // ----- storage -----

    private class Entry(val account: Account, val iv: String, val data: String)

    private fun readEntries(): List<Entry> = runCatching {
        val array = JSONArray(prefs.getString(KEY_ACCOUNTS, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Entry(
                Account(o.getString("login"), if (o.isNull("name")) null else o.getString("name"), o.optString("avatar")),
                o.getString("iv"),
                o.getString("data"),
            )
        }
    }.getOrDefault(emptyList())

    private fun writeEntries(list: List<Entry>) {
        val array = JSONArray()
        list.forEach { e ->
            array.put(
                JSONObject()
                    .put("login", e.account.login)
                    .put("name", e.account.name ?: JSONObject.NULL)
                    .put("avatar", e.account.avatarUrl)
                    .put("iv", e.iv)
                    .put("data", e.data),
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, array.toString()).apply()
        _accounts.value = list.map { it.account }
    }

    internal fun encrypt(token: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val data = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        return encode(cipher.iv) to encode(data)
    }

    internal fun decrypt(iv: String, data: String): String? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, decode(iv)))
        }
        String(cipher.doFinal(decode(data)), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private fun read(): String? {
        val iv = prefs.getString(KEY_IV, null)
        val data = prefs.getString(KEY_DATA, null)
        if (iv == null || data == null) return null
        return decrypt(iv, data) ?: run {
            prefs.edit().remove(KEY_IV).remove(KEY_DATA).remove(KEY_ACTIVE).apply()
            null
        }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "gitplay_token_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_IV = "iv"
        const val KEY_DATA = "data"
        const val KEY_ACTIVE = "active_login"
        const val KEY_ACCOUNTS = "accounts"
    }
}
