package com.gitplay.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

enum class Provider(val label: String, val mark: String, val color: Long, val tokenPage: String, val hint: String) {
    GitLab("GitLab", "GL", 0xFFE8590C, "https://gitlab.com/-/user_settings/personal_access_tokens", "Personal access token with api (or read_api to only read)"),
    Bitbucket("Bitbucket", "BB", 0xFF1D6FE0, "https://id.atlassian.com/manage-profile/security/api-tokens", "API token with Bitbucket scopes: read user, workspace, repository and pull request (write pull request to comment)"),
    Azure("Azure DevOps", "AZ", 0xFF0A7CBD, "https://dev.azure.com", "Token for this organization with Code and Work Items read (write too, to comment)"),
}

/** [id] is provider + the platform's own user id, so equal usernames never collide. */
data class ProviderAccount(val id: String, val provider: Provider, val handle: String, val name: String, val avatarUrl: String, val extra: String)

/** GitLab, Bitbucket and Azure DevOps accounts. GitHub stays in [TokenStore], untouched. */
class ProviderStore(context: Context, private val tokens: TokenStore, private val http: OkHttpClient) {
    private val prefs = context.applicationContext.getSharedPreferences("gitplay_auth", Context.MODE_PRIVATE)
    private val _accounts = MutableStateFlow(read())
    val accounts = _accounts.asStateFlow()
    private val _active = MutableStateFlow(_accounts.value.firstOrNull { it.id == prefs.getString("provider_active", null) })
    /** Null while a GitHub account (or no account) is in use. */
    val active = _active.asStateFlow()

    /** Repository access for a connected account; null where the platform's screens aren't built yet. */
    fun host(a: ProviderAccount): CodeHost? {
        val o = array().firstOrNull { it.getString("id") == a.id } ?: return null
        val token = tokens.decrypt(o.getString("iv"), o.getString("data")) ?: return null
        return when (a.provider) {
            Provider.GitLab -> GitLabHost(token, http)
            Provider.Bitbucket -> BitbucketHost(a.extra, token, http)
            Provider.Azure -> AzureHost(a.extra, token, http)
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

    /** Checks the token with the platform, then stores it encrypted. [extra] is the Atlassian email or Azure organization. */
    suspend fun connect(provider: Provider, token: String, extra: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
        when (provider) {
            Provider.GitLab -> request.url("https://gitlab.com/api/v4/user").header("PRIVATE-TOKEN", token)
            Provider.Bitbucket -> request.url("https://api.bitbucket.org/2.0/user").header("Authorization", Credentials.basic(extra, token))
            Provider.Azure -> {
                require(extra.matches(Regex("[A-Za-z0-9][A-Za-z0-9-]*"))) { "Enter just the organization name" }
                request.url("https://dev.azure.com/$extra/_apis/connectionData?api-version=7.1-preview")
                    .header("Authorization", Credentials.basic("", token))
            }
        }
        val json = http.newCall(request.build()).execute().use {
            require(it.code == 200) { "${provider.label} refused the sign-in (${it.code}). Check the details and the token's access." }
            JSONObject(it.body?.string().orEmpty())
        }
        val account = when (provider) {
            Provider.GitLab -> entry(provider, json.getString("id"), json.getString("username"), json.optString("name"),
                if (json.isNull("avatar_url")) "" else json.optString("avatar_url"), extra)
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
        val (iv, data) = tokens.encrypt(token)
        account.put("iv", iv).put("data", data)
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
