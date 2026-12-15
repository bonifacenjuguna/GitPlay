package com.gitplay.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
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
    val hasIssues: Boolean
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
    override val hasIssues = true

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

/** Bitbucket Cloud. Repositories are listed one workspace at a time, and there is no issue tracker. */
class BitbucketHost(private val email: String, private val token: String, private val http: OkHttpClient) : CodeHost {
    override val changeName = "Pull requests"
    override val hasIssues = false

    private fun url(vararg parts: String, query: List<Pair<String, String>> = emptyList()): HttpUrl {
        val b = "https://api.bitbucket.org/2.0".toHttpUrl().newBuilder()
        parts.forEach { b.addPathSegment(it) }
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun repoUrl(repo: HostRepo, vararg parts: String, query: List<Pair<String, String>> = emptyList()) =
        url("repositories", repo.id.substringBefore('/'), repo.id.substringAfter('/'), *parts, query = query)

    private suspend fun call(url: HttpUrl, post: RequestBody? = null): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", Credentials.basic(email, token))
        if (post != null) request.post(post)
        http.newCall(request.build()).execute().use {
            require(it.isSuccessful) {
                if (it.code == 401 || it.code == 403) "Bitbucket refused this. Check the token's scopes."
                else "Bitbucket answered ${it.code}."
            }
            it.peekBody(1_000_000).string()
        }
    }

    private suspend fun values(url: HttpUrl): List<JSONObject> {
        val a = JSONObject(call(url)).getJSONArray("values")
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.child(key: String) = optJSONObject(key) ?: JSONObject()

    override suspend fun repos(search: String): List<HostRepo> {
        val query = mutableListOf("pagelen" to "50", "sort" to "-updated_on")
        if (search.isNotBlank()) query += "q" to "name~\"${search.replace("\"", "")}\""
        return values(url("user", "workspaces", query = listOf("pagelen" to "20"))).flatMap { entry ->
            val slug = entry.optJSONObject("workspace")?.text("slug") ?: entry.text("slug")
            values(url("repositories", slug, query = query)).map {
                HostRepo(it.getString("full_name"), it.text("name"), it.text("full_name"), it.text("description"), it.child("mainbranch").text("name"))
            }
        }
    }

    /** Source URLs need a commit hash: a branch name containing "/" would be read as a folder. */
    private suspend fun head(repo: HostRepo, ref: String) =
        values(repoUrl(repo, "refs", "branches", query = listOf("q" to "name=\"$ref\""))).firstOrNull()
            ?.child("target")?.text("hash") ?: throw IllegalArgumentException("This repository has no such branch yet.")

    override suspend fun tree(repo: HostRepo, ref: String, dir: String): List<HostEntry> {
        val parts = dir.split('/').filter { it.isNotEmpty() }.toTypedArray()
        return values(repoUrl(repo, "src", head(repo, ref), *parts, "", query = listOf("pagelen" to "100"))).map {
            val path = it.text("path")
            HostEntry(path.substringAfterLast('/'), path, it.text("type") == "commit_directory")
        }.sortedBy { !it.dir }
    }

    override suspend fun file(repo: HostRepo, ref: String, path: String) =
        call(repoUrl(repo, "src", head(repo, ref), *path.split('/').toTypedArray()))

    override suspend fun branches(repo: HostRepo) =
        values(repoUrl(repo, "refs", "branches", query = listOf("pagelen" to "100"))).map { it.text("name") }

    override suspend fun commits(repo: HostRepo, ref: String) =
        values(repoUrl(repo, "commits", query = listOf("include" to ref, "pagelen" to "50"))).map {
            val author = it.child("author")
            HostCommit(it.text("message").substringBefore('\n'), author.child("user").text("display_name").ifBlank { author.text("raw") }, it.text("date").take(10))
        }

    override suspend fun threads(repo: HostRepo, changes: Boolean) = values(
        repoUrl(repo, "pullrequests", query = listOf("state" to "OPEN", "state" to "MERGED", "state" to "DECLINED", "pagelen" to "50"))
    ).map { HostThread(it.getString("id"), it.text("title"), it.child("author").text("display_name"), it.text("state").lowercase(), it.child("summary").text("raw")) }

    override suspend fun notes(repo: HostRepo, changes: Boolean, number: String) =
        values(repoUrl(repo, "pullrequests", number, "comments", query = listOf("pagelen" to "100")))
            .filter { !it.optBoolean("deleted") }
            .map { HostNote(it.child("user").text("display_name"), it.child("content").text("raw")) }

    override suspend fun comment(repo: HostRepo, changes: Boolean, number: String, text: String) {
        val body = JSONObject().put("content", JSONObject().put("raw", text)).toString()
        call(repoUrl(repo, "pullrequests", number, "comments"), body.toRequestBody("application/json".toMediaType()))
    }
}
