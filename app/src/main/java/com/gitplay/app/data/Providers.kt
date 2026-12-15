package com.gitplay.app.data

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class Provider(val label: String, val mark: String, val color: Long, val tokenPage: String, val hint: String) {
    GitLab("GitLab", "GL", 0xFFE8590C, "https://gitlab.com/-/user_settings/personal_access_tokens", "Personal access token with the api scope (read and write)"),
    Bitbucket("Bitbucket", "BB", 0xFF1D6FE0, "https://id.atlassian.com/manage-profile/security/api-tokens", "API token with Bitbucket scopes: read user, workspace and project; read and write repository, pull request and pipeline"),
    Azure("Azure DevOps", "AZ", 0xFF0A7CBD, "https://dev.azure.com", "Token for this organization with Code, Work Items and Build (read and write)"),
}

val Provider.slug get() = name.lowercase()

const val GITLAB_COM = "https://gitlab.com"

/**
 * What a person typed for a self-hosted GitLab server, made into `https://host[:port][/path]` with no trailing slash and
 * no `/api/v4`. Returns "" for gitlab.com (or nothing typed). Only https is accepted, as the app never uses plain http.
 */
fun cleanGitLabAddress(input: String): String {
    var s = input.trim()
    if (s.isEmpty()) return ""
    require(!s.startsWith("http://", ignoreCase = true)) { "Use an https address. GitPlay only talks to servers over a secure connection." }
    if (!s.startsWith("https://", ignoreCase = true)) s = "https://$s"
    val url = s.toHttpUrlOrNull() ?: throw IllegalArgumentException("That doesn't look like a server address.")
    require(url.query == null && url.fragment == null && url.username.isEmpty()) { "Enter just the server address, for example gitlab.example.com." }
    val path = url.encodedPath.trimEnd('/').removeSuffix("/api/v4")
    val host = if (':' in url.host) "[${url.host}]" else url.host
    val base = "https://" + host + (if (url.port != 443) ":${url.port}" else "") + path
    return if (base.equals(GITLAB_COM, ignoreCase = true)) "" else base
}
private const val B64 = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

/** [id] is provider + the platform's own user id, so equal usernames never collide. */
data class ProviderAccount(val id: String, val provider: Provider, val handle: String, val name: String, val avatarUrl: String, val extra: String)

/** Where this account's web pages and clone addresses live. For GitLab that is gitlab.com or the self-hosted server in [ProviderAccount.extra]. */
val ProviderAccount.webBase: String get() = when (provider) {
    Provider.GitLab -> extra.ifBlank { GITLAB_COM }
    Provider.Bitbucket -> "https://bitbucket.org"
    Provider.Azure -> "https://dev.azure.com/$extra"
}

/** The name of a self-hosted GitLab server ("git.acme.com"); empty for gitlab.com and every other platform. */
val ProviderAccount.server: String get() = if (provider == Provider.GitLab) extra.removePrefix("https://") else ""

/** GitLab, Bitbucket and Azure DevOps accounts. GitHub stays in [TokenStore], untouched. */
class ProviderStore(context: Context, private val tokens: TokenStore, private val http: OkHttpClient) {
    private val prefs = context.applicationContext.getSharedPreferences("gitplay_auth", Context.MODE_PRIVATE)
    private val _accounts = MutableStateFlow(read())
    val accounts = _accounts.asStateFlow()
    private val _active = MutableStateFlow(_accounts.value.firstOrNull { it.id == prefs.getString("provider_active", null) })
    private val renewing = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** A browser sign-in problem waiting to be shown. */
    val error = MutableStateFlow<String?>(null)
    /** Null while a GitHub account (or no account) is in use. */
    val active = _active.asStateFlow()

    /** Repository access for a connected account; null if its saved sign-in can't be read. */
    fun host(a: ProviderAccount): CodeHost? {
        val saved = record(a.id) ?: return null
        val secret = tokens.decrypt(saved.getString("iv"), saved.getString("data")) ?: return null
        val auth: suspend () -> String =
            if (saved.optBoolean("oauth")) ({ bearer(a) }) else ({ header(a.provider, secret, a.extra) })
        return when (a.provider) {
            Provider.GitLab -> GitLabHost(auth, http, a.extra.ifBlank { GITLAB_COM })
            Provider.Bitbucket -> BitbucketHost(auth, http)
            Provider.Azure -> AzureHost(a.extra, auth, http)
        }
    }

    private fun record(id: String) = array().firstOrNull { it.getString("id") == id }

    private fun header(p: Provider, token: String, extra: String) = when (p) {
        Provider.GitLab -> "Bearer $token"
        Provider.Bitbucket -> Credentials.basic(extra, token)
        Provider.Azure -> Credentials.basic("", token)
    }

    /** The current OAuth access token, renewed first when it is about to run out. One renewal at a time. */
    private suspend fun bearer(a: ProviderAccount): String = renewing.withLock {
        withContext(Dispatchers.IO) {
            val saved = record(a.id) ?: throw IllegalArgumentException("This account was logged out.")
            var t = JSONObject(tokens.decrypt(saved.getString("iv"), saved.getString("data")) ?: "{}")
            if (System.currentTimeMillis() > t.optLong("expires") - 60_000) {
                val request = Request.Builder().url("$WEB_BASE_URL/api/oauth/${a.provider.slug}/refresh")
                    .post(JSONObject().put("refresh_token", t.optString("refresh_token")).toString().toRequestBody("application/json".toMediaType()))
                t = http.newCall(request.build()).execute().use {
                    require(it.code == 200) { "Sign-in expired. Connect this account again." }
                    stamped(JSONObject(it.body?.string().orEmpty()))
                }
                val (iv, data) = tokens.encrypt(t.toString())
                saved.put("iv", iv).put("data", data)
                write(array().map { if (it.getString("id") == a.id) saved else it })
            }
            "Bearer ${t.getString("access_token")}"
        }
    }

    private fun stamped(t: JSONObject) = t.put("expires", System.currentTimeMillis() + t.optLong("expires_in", 3600) * 1000)

    /** Starts browser sign-in: remembers a one-time key and returns the page to open. */
    fun beginOAuth(p: Provider, organization: String = ""): String {
        val key = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, B64)
        prefs.edit().putString("oauth_key", key).putString("oauth_provider", p.name).putString("oauth_org", organization)
            .putLong("oauth_at", System.currentTimeMillis()).apply()
        return "$WEB_BASE_URL/api/oauth/${p.slug}/start?k=$key"
    }

    /** Called with the `d` value of gitplay://oauth. Only a reply to our own, recent request can be opened. */
    fun finishOAuth(payload: String?) {
        val key = prefs.getString("oauth_key", null)
        val provider = prefs.getString("oauth_provider", null)
        val organization = prefs.getString("oauth_org", "").orEmpty()
        val fresh = System.currentTimeMillis() - prefs.getLong("oauth_at", 0) < 10 * 60_000
        prefs.edit().remove("oauth_key").remove("oauth_provider").remove("oauth_org").remove("oauth_at").apply() // single use
        scope.launch {
            try {
                require(fresh && key != null && provider != null && payload != null) { "Sign-in expired. Try again." }
                val raw = Base64.decode(payload, B64)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(Base64.decode(key, B64), "AES"), GCMParameterSpec(128, raw, 0, 12))
                val t = stamped(JSONObject(String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)))
                val p = Provider.valueOf(provider)
                save(p, "Bearer ${t.getString("access_token")}", t.toString(), organization, oauth = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = if (e is IllegalArgumentException) e.message else "Sign-in failed. Try again."
            }
        }
    }

    fun activate(id: String?) {
        prefs.edit().putString("provider_active", id).apply()
        _active.value = _accounts.value.firstOrNull { it.id == id }
    }

    fun remove(id: String) {
        write(array().filter { it.getString("id") != id })
        if (_active.value?.id == id) activate(null)
    }

    fun removeAll() { write(emptyList()); activate(null) }

    /** Token sign-in. [extra] is the Atlassian email, the Azure organization, or a self-hosted GitLab address (empty for gitlab.com). */
    suspend fun connect(provider: Provider, token: String, extra: String): Unit {
        val address = if (provider == Provider.GitLab) cleanGitLabAddress(extra) else extra
        save(provider, header(provider, token, address), token, address, oauth = false)
    }

    /** Checks the sign-in with the platform, then stores the secret encrypted. */
    private suspend fun save(provider: Provider, auth: String, secret: String, extra: String, oauth: Boolean) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
        when (provider) {
            Provider.GitLab -> request.url("${extra.ifBlank { GITLAB_COM }}/api/v4/user").header("Authorization", auth)
            Provider.Bitbucket -> request.url("https://api.bitbucket.org/2.0/user").header("Authorization", auth)
            Provider.Azure -> {
                require(extra.matches(Regex("[A-Za-z0-9][A-Za-z0-9-]*"))) { "Enter just the organization name" }
                request.url("https://dev.azure.com/$extra/_apis/connectionData?api-version=7.1-preview")
                    .header("Authorization", auth)
            }
        }
        val json = http.newCall(request.build()).execute().use {
            require(it.code == 200) { "${provider.label} refused the sign-in (${it.code}). Check the details and the token's access." }
            try { JSONObject(it.body?.string().orEmpty()) } catch (e: org.json.JSONException) {
                throw IllegalArgumentException("${provider.label} didn't answer as expected. Check the address.")
            }
        }
        val account = when (provider) {
            Provider.GitLab -> entry(provider, if (extra.isBlank()) json.getString("id") else "${extra.removePrefix("https://")}/${json.getString("id")}", json.getString("username"), json.optString("name"),
                (if (json.isNull("avatar_url")) "" else json.optString("avatar_url")).let { if (it.startsWith("/")) extra + it else it }, extra)
            Provider.Bitbucket -> entry(provider, json.getString("uuid"), json.optString("username").ifBlank { json.optString("nickname") },
                json.optString("display_name"), json.optJSONObject("links")?.optJSONObject("avatar")?.optString("href").orEmpty(), extra)
            Provider.Azure -> json.getJSONObject("authenticatedUser").let { user ->
                val id = user.getString("id")
                require(!id.startsWith("aaaaaaaa")) { "Azure DevOps did not accept the token." }
                val name = user.optString("providerDisplayName")
                // The organization is part of the identity: each token only opens one.
                entry(provider, "$extra/$id", extra, name, "", extra)
            }
        }
        val (iv, data) = tokens.encrypt(secret)
        account.put("iv", iv).put("data", data).put("oauth", oauth)
        val id = account.getString("id")
        write(array().filter { it.getString("id") != id } + account)
        activate(id)
    }

    private fun entry(p: Provider, userId: String, handle: String, name: String, avatar: String, extra: String) = JSONObject()
        .put("id", "${p.name}:$userId").put("provider", p.name).put("handle", handle)
        .put("name", name.ifBlank { handle }).put("avatar", avatar).put("extra", extra)

    private fun array(): List<JSONObject> = runCatching {
        val a = JSONArray(prefs.getString("provider_accounts", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun read() = array().mapNotNull { o ->
        runCatching {
            ProviderAccount(o.getString("id"), Provider.valueOf(o.getString("provider")), o.getString("handle"),
                o.getString("name"), o.optString("avatar"), o.optString("extra"))
        }.getOrNull()
    }

    private fun write(list: List<JSONObject>) {
        prefs.edit().putString("provider_accounts", JSONArray(list).toString()).apply()
        _accounts.value = read()
    }
}
