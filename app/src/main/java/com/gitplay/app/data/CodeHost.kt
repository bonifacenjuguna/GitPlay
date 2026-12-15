package com.gitplay.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class HostRepo(val id: String, val name: String, val path: String, val about: String, val branch: String)
data class HostEntry(val name: String, val path: String, val dir: Boolean)
data class HostNote(val author: String, val body: String)
data class HostCommit(val title: String, val author: String, val date: String)
data class HostThread(val number: String, val title: String, val author: String, val state: String, val body: String)

/** What the shared repository screens need from a platform. Bitbucket and Azure DevOps implement this next. */
interface CodeHost {
    val changeName: String
    suspend fun repos(search: String): List<HostRepo>
    suspend fun tree(repo: HostRepo, ref: String, dir: String): List<HostEntry>
    suspend fun file(repo: HostRepo, ref: String, path: String): String
    suspend fun branches(repo: HostRepo): List<String>
    suspend fun commits(repo: HostRepo, ref: String): List<HostCommit>
    suspend fun threads(repo: HostRepo, changes: Boolean): List<HostThread>
    suspend fun notes(repo: HostRepo, changes: Boolean, number: String): List<HostNote>
    suspend fun comment(repo: HostRepo, changes: Boolean, number: String, text: String)
}

class GitLabHost(private val token: String, private val http: OkHttpClient) : CodeHost {
    override val changeName = "Merge requests"

    private fun url(vararg parts: String, query: Map<String, String> = emptyMap()): HttpUrl {
        val b = "https://gitlab.com/api/v4".toHttpUrl().newBuilder()
        parts.forEach { b.addPathSegment(it) } // a "/" inside a file path is encoded, as GitLab expects
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private suspend fun call(url: HttpUrl, post: FormBody? = null): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("PRIVATE-TOKEN", token)
        if (post != null) request.post(post)
        http.newCall(request.build()).execute().use {
            require(it.isSuccessful) {
                if (it.code == 403 && post != null) "Commenting needs a token with the api scope. Reconnect with one."
                else "GitLab answered ${it.code}."
            }
            it.peekBody(1_000_000).string()
        }
    }

    private suspend fun <T> list(url: HttpUrl, map: (JSONObject) -> T): List<T> {
        val a = JSONArray(call(url))
        return (0 until a.length()).map { map(a.getJSONObject(it)) }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.author() = optJSONObject("author")?.text("name").orEmpty()
    private fun kind(changes: Boolean) = if (changes) "merge_requests" else "issues"

    override suspend fun repos(search: String) = list(
        url("projects", query = mapOf("membership" to "true", "order_by" to "last_activity_at", "per_page" to "50", "search" to search))
    ) { HostRepo(it.getString("id"), it.text("name"), it.text("path_with_namespace"), it.text("description"), it.text("default_branch")) }

    override suspend fun tree(repo: HostRepo, ref: String, dir: String) = list(
        url("projects", repo.id, "repository", "tree", query = mapOf("ref" to ref, "path" to dir, "per_page" to "100"))
    ) { HostEntry(it.text("name"), it.text("path"), it.text("type") == "tree") }.sortedBy { !it.dir }

    override suspend fun file(repo: HostRepo, ref: String, path: String) =
        call(url("projects", repo.id, "repository", "files", path, "raw", query = mapOf("ref" to ref)))

    override suspend fun branches(repo: HostRepo) =
        list(url("projects", repo.id, "repository", "branches", query = mapOf("per_page" to "100"))) { it.text("name") }

    override suspend fun commits(repo: HostRepo, ref: String) = list(
        url("projects", repo.id, "repository", "commits", query = mapOf("ref_name" to ref, "per_page" to "50"))
    ) { HostCommit(it.text("title"), it.text("author_name"), it.text("committed_date").take(10)) }

    override suspend fun threads(repo: HostRepo, changes: Boolean) = list(
        url("projects", repo.id, kind(changes), query = mapOf("per_page" to "50"))
    ) { HostThread(it.getString("iid"), it.text("title"), it.author(), it.text("state"), it.text("description")) }

    override suspend fun notes(repo: HostRepo, changes: Boolean, number: String) = list(
        url("projects", repo.id, kind(changes), number, "notes", query = mapOf("sort" to "asc", "per_page" to "100"))
    ) { if (it.optBoolean("system")) null else HostNote(it.author(), it.text("body")) }.filterNotNull()

    override suspend fun comment(repo: HostRepo, changes: Boolean, number: String, text: String) {
        call(url("projects", repo.id, kind(changes), number, "notes"), FormBody.Builder().add("body", text).build())
    }
}
