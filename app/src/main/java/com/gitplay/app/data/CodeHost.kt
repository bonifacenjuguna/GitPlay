package com.gitplay.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

data class HostRepo(val id: String, val name: String, val path: String, val about: String, val branch: String)
data class HostEntry(val name: String, val path: String, val dir: Boolean)
data class HostNote(val author: String, val body: String)
data class HostCommit(val title: String, val author: String, val date: String)
data class HostThread(
    val number: String, val title: String, val author: String, val state: String, val body: String,
    val repo: HostRepo? = null, val changes: Boolean = false, val todo: String = "",
)
data class HostRun(val id: String, val status: String, val ref: String, val date: String, val label: String = id) {
    val running get() = status == "running" || status == "pending" || status == "in progress"
}

/** What the shared repository screens need from a platform. Bitbucket and Azure DevOps implement this next. */
interface CodeHost {
    val changeName: String
    /** The issue tracker's name, or null where the platform has none. */
    val issuesName: String?
    suspend fun repos(search: String): List<HostRepo>
    suspend fun tree(repo: HostRepo, ref: String, dir: String): List<HostEntry>
    suspend fun file(repo: HostRepo, ref: String, path: String): String
    suspend fun branches(repo: HostRepo): List<String>
    suspend fun commits(repo: HostRepo, ref: String): List<HostCommit>
    suspend fun threads(repo: HostRepo, changes: Boolean): List<HostThread>
    suspend fun notes(repo: HostRepo, changes: Boolean, number: String): List<HostNote>
    suspend fun comment(repo: HostRepo, changes: Boolean, number: String, text: String)
}

/** Platforms that can also change things: branches, files, merges and pipelines. */
interface WriteHost : CodeHost {
    suspend fun createBranch(repo: HostRepo, name: String, from: String)
    suspend fun editFile(repo: HostRepo, branch: String, path: String, content: String, message: String)
    suspend fun merge(repo: HostRepo, number: String)
    suspend fun mine(changes: Boolean): List<HostThread>
    suspend fun pipelines(repo: HostRepo, ref: String): List<HostRun>
}

private const val MAX_FILE = 1_000_000L
private const val MAX_JSON = 4_000_000L

/** A cut-off body must never be shown or committed back, so anything over the limit is refused. */
private fun Response.whole(max: Long): String {
    val body = peekBody(max + 1)
    require(body.contentLength() <= max) { "This is too large to open on the phone." }
    return body.string()
}

class GitLabHost(private val auth: suspend () -> String, private val http: OkHttpClient) : WriteHost {
    override val changeName = "Merge requests"
    override val issuesName = "Issues"

    private fun url(vararg parts: String, query: Map<String, String> = emptyMap()): HttpUrl {
        val b = "https://gitlab.com/api/v4".toHttpUrl().newBuilder()
        parts.forEach { b.addPathSegment(it) } // a "/" inside a file path is encoded, as GitLab expects
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private suspend fun call(url: HttpUrl, method: String = "GET", body: RequestBody? = null, max: Long = MAX_JSON): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", auth())
        if (method != "GET") request.method(method, body ?: ByteArray(0).toRequestBody(null))
        http.newCall(request.build()).execute().use {
            require(it.isSuccessful || it.code == 304) { // 304: already starred or unstarred
                if (it.code == 403 && method != "GET") "That needs a token with the api scope. Reconnect with one."
                else "GitLab answered ${it.code}."
            }
            it.whole(max)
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
        call(url("projects", repo.id, "repository", "files", path, "raw", query = mapOf("ref" to ref)), max = MAX_FILE)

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
        call(url("projects", repo.id, kind(changes), number, "notes"), "POST", form("body" to text))
    }

    // GitLab-only tools: the menu sections and the write actions.
    private fun form(vararg p: Pair<String, String>) = FormBody.Builder().apply { p.forEach { add(it.first, it.second) } }.build()
    private fun repoOf(it: JSONObject) = HostRepo(it.getString("id"), it.text("name"), it.text("path_with_namespace").ifBlank { it.text("full_path") }, it.text("description"), it.text("default_branch"))
    private fun projects(q: Map<String, String>) = url("projects", query = mapOf("per_page" to "50") + q)

    suspend fun starred() = list(projects(mapOf("starred" to "true", "order_by" to "last_activity_at")), ::repoOf)
    suspend fun starredIds() = list(projects(mapOf("starred" to "true", "per_page" to "100", "simple" to "true"))) { it.getString("id") }
    suspend fun groups() = list(url("groups", query = mapOf("per_page" to "50", "top_level_only" to "true")), ::repoOf)
    suspend fun groupProjects(g: HostRepo) = list(url("groups", g.id, "projects", query = mapOf("include_subgroups" to "true", "per_page" to "50", "order_by" to "last_activity_at")), ::repoOf)

    override suspend fun mine(changes: Boolean) = list(url(kind(changes), query = mapOf("scope" to "assigned_to_me", "state" to "opened", "per_page" to "50"))) {
        val full = it.optJSONObject("references")?.text("full").orEmpty().split('#', '!').first()
        HostThread(it.getString("iid"), it.text("title"), it.author(), it.text("state"), it.text("description"), HostRepo(it.getString("project_id"), full, full, "", ""), changes)
    }

    suspend fun todos() = list(url("todos", query = mapOf("state" to "pending", "per_page" to "50"))) { t ->
        val p = t.optJSONObject("project")
        val target = t.optJSONObject("target") ?: JSONObject()
        HostThread(
            target.text("iid"), target.text("title").ifBlank { t.text("body") }, p?.text("path_with_namespace").orEmpty(),
            t.text("action_name").replace('_', ' '), t.text("body"),
            p?.let { HostRepo(it.text("id"), it.text("name"), it.text("path_with_namespace"), "", "") }, t.text("target_type") == "MergeRequest", t.text("id"),
        )
    }.filter { it.number.isNotBlank() && it.repo != null }

    suspend fun done(todo: String) { call(url("todos", todo, "mark_as_done"), "POST") }
    suspend fun star(repo: HostRepo, on: Boolean) { call(url("projects", repo.id, if (on) "star" else "unstar"), "POST") }
    suspend fun createIssue(repo: HostRepo, title: String, text: String) { call(url("projects", repo.id, "issues"), "POST", form("title" to title, "description" to text)) }
    suspend fun setOpen(repo: HostRepo, changes: Boolean, number: String, open: Boolean) {
        call(url("projects", repo.id, kind(changes), number), "PUT", form("state_event" to if (open) "reopen" else "close"))
    }
    override suspend fun merge(repo: HostRepo, number: String) { call(url("projects", repo.id, "merge_requests", number, "merge"), "PUT") }
    override suspend fun createBranch(repo: HostRepo, name: String, from: String) {
        call(url("projects", repo.id, "repository", "branches", query = mapOf("branch" to name, "ref" to from)), "POST")
    }

    override suspend fun pipelines(repo: HostRepo, ref: String) = list(url("projects", repo.id, "pipelines", query = mapOf("ref" to ref, "per_page" to "30"))) {
        HostRun(it.getString("id"), it.text("status"), it.text("ref"), it.text("created_at").take(10))
    }
    suspend fun pipelineAction(repo: HostRepo, id: String, retry: Boolean) { call(url("projects", repo.id, "pipelines", id, if (retry) "retry" else "cancel"), "POST") }

    override suspend fun editFile(repo: HostRepo, branch: String, path: String, content: String, message: String) {
        val action = JSONObject().put("action", "update").put("file_path", path).put("content", content)
        val body = JSONObject().put("branch", branch).put("commit_message", message).put("actions", JSONArray().put(action))
        call(url("projects", repo.id, "repository", "commits"), "POST", body.toString().toRequestBody("application/json".toMediaType()))
    }
}

/** Bitbucket Cloud. Repositories are listed one workspace at a time, and there is no issue tracker. */
class BitbucketHost(private val auth: suspend () -> String, private val http: OkHttpClient) : WriteHost {
    override val changeName = "Pull requests"
    override val issuesName: String? = null

    private fun url(vararg parts: String, query: List<Pair<String, String>> = emptyList()): HttpUrl {
        val b = "https://api.bitbucket.org/2.0".toHttpUrl().newBuilder()
        parts.forEach { b.addPathSegment(it) }
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun repoUrl(repo: HostRepo, vararg parts: String, query: List<Pair<String, String>> = emptyList()) =
        url("repositories", repo.id.substringBefore('/'), repo.id.substringAfter('/'), *parts, query = query)

    private suspend fun call(url: HttpUrl, post: RequestBody? = null, method: String = if (post == null) "GET" else "POST", max: Long = MAX_JSON): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", auth())
        if (method != "GET") request.method(method, if (method == "DELETE") post else post ?: ByteArray(0).toRequestBody(null))
        http.newCall(request.build()).execute().use {
            require(it.isSuccessful) {
                if (it.code == 401 || it.code == 403) "Bitbucket refused this. Reconnect with the write permissions, and check your access to this repository."
                else runCatching { JSONObject(it.peekBody(20_000).string()).getJSONObject("error").getString("message") }.getOrDefault("Bitbucket answered ${it.code}.")
            }
            it.whole(max)
        }
    }

    private fun json(o: JSONObject) = o.toString().toRequestBody("application/json".toMediaType())

    private suspend fun values(url: HttpUrl): List<JSONObject> {
        val a = JSONObject(call(url)).getJSONArray("values")
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.child(key: String) = optJSONObject(key) ?: JSONObject()

    override suspend fun repos(search: String): List<HostRepo> {
        val filter = if (search.isBlank()) "" else "name~\"${search.replace("\"", "")}\""
        return workspaces().flatMap { reposIn(it, filter) }
    }

    private suspend fun workspaces() = values(url("user", "workspaces", query = listOf("pagelen" to "20")))
        .map { it.optJSONObject("workspace")?.text("slug") ?: it.text("slug") }

    private suspend fun reposIn(workspace: String, filter: String = "", count: Int = 50): List<HostRepo> {
        val query = mutableListOf("pagelen" to "$count", "sort" to "-updated_on")
        if (filter.isNotEmpty()) query += "q" to filter
        return values(url("repositories", workspace, query = query)).map {
            HostRepo(it.getString("full_name"), it.text("name"), it.text("full_name"), it.text("description"), it.child("mainbranch").text("name"))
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
        call(repoUrl(repo, "src", head(repo, ref), *path.split('/').toTypedArray()), max = MAX_FILE)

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

    // Bitbucket-only tools: the menu sections and the write actions.
    private var uuid = ""
    private suspend fun me() = uuid.ifEmpty { JSONObject(call(url("user"))).getString("uuid").also { uuid = it } }

    private fun pull(it: JSONObject): HostThread {
        val full = it.child("destination").child("repository").text("full_name")
        return HostThread(it.getString("id"), it.text("title"), it.child("author").text("display_name"), it.text("state").lowercase(),
            it.child("summary").text("raw"), HostRepo(full, full.substringAfter('/'), full, "", ""), true)
    }

    override suspend fun mine(changes: Boolean): List<HostThread> {
        val user = me()
        return workspaces().flatMap { values(url("workspaces", it, "pullrequests", user, query = listOf("state" to "OPEN", "pagelen" to "50"))) }.map(::pull)
    }

    /** Bitbucket has no single "to review" list, so the most recently updated repositories are asked one by one. */
    suspend fun toReview(): List<HostThread> {
        val filter = "reviewers.uuid=\"${me()}\" AND state=\"OPEN\""
        val repos = workspaces().flatMap { reposIn(it, count = 20) }
        return repos.chunked(5).flatMap { group ->
            coroutineScope { group.map { async { values(repoUrl(it, "pullrequests", query = listOf("q" to filter))).map(::pull) } }.awaitAll() }.flatten()
        }
    }

    suspend fun projects() = workspaces().flatMap { ws ->
        values(url("workspaces", ws, "projects", query = listOf("pagelen" to "50"))).map {
            HostRepo("$ws/${it.text("key")}", it.text("name"), "$ws/${it.text("key")}", it.text("description"), "")
        }
    }

    suspend fun projectRepos(project: HostRepo) = reposIn(project.id.substringBefore('/'), "project.key=\"${project.id.substringAfter('/')}\"")

    override suspend fun createBranch(repo: HostRepo, name: String, from: String) {
        call(repoUrl(repo, "refs", "branches"), json(JSONObject().put("name", name).put("target", JSONObject().put("hash", head(repo, from)))))
    }

    suspend fun deleteBranch(repo: HostRepo, name: String) { call(repoUrl(repo, "refs", "branches", name), method = "DELETE") }

    override suspend fun editFile(repo: HostRepo, branch: String, path: String, content: String, message: String) {
        // The leading "/" keeps a file called "message" or "branch" from colliding with those fields.
        call(repoUrl(repo, "src"), FormBody.Builder().add("message", message).add("branch", branch).add("/$path", content).build())
    }

    suspend fun createPull(repo: HostRepo, title: String, text: String, source: String, target: String) {
        fun branch(name: String) = JSONObject().put("branch", JSONObject().put("name", name))
        call(repoUrl(repo, "pullrequests"), json(JSONObject().put("title", title).put("description", text).put("source", branch(source)).put("destination", branch(target))))
    }

    /** "approved", "changes_requested" or "" for the signed-in person. */
    suspend fun myReview(repo: HostRepo, number: String): String {
        val user = me()
        val all = JSONObject(call(repoUrl(repo, "pullrequests", number))).optJSONArray("participants") ?: return ""
        val mine = (0 until all.length()).map { all.getJSONObject(it) }.firstOrNull { it.child("user").text("uuid") == user } ?: return ""
        return if (mine.optBoolean("approved")) "approved" else mine.text("state")
    }

    /** [action] is "approve" or "request-changes"; [on] false withdraws it. */
    suspend fun review(repo: HostRepo, number: String, action: String, on: Boolean) {
        call(repoUrl(repo, "pullrequests", number, action), method = if (on) "POST" else "DELETE")
    }

    override suspend fun merge(repo: HostRepo, number: String) { call(repoUrl(repo, "pullrequests", number, "merge"), method = "POST") }
    suspend fun decline(repo: HostRepo, number: String) { call(repoUrl(repo, "pullrequests", number, "decline"), method = "POST") }
    suspend fun diff(repo: HostRepo, number: String) = call(repoUrl(repo, "pullrequests", number, "diff"), max = MAX_FILE)

    override suspend fun pipelines(repo: HostRepo, ref: String) =
        values(repoUrl(repo, "pipelines", "", query = listOf("sort" to "-created_on", "pagelen" to "50", "target.branch" to ref)))
            .filter { it.child("target").text("ref_name") == ref }
            .map {
                val state = it.child("state")
                val status = state.child("result").text("name").ifBlank { state.text("name") }.lowercase().replace('_', ' ')
                HostRun(it.getString("uuid"), status, ref, it.text("created_on").take(10), it.text("build_number"))
            }

    suspend fun runPipeline(repo: HostRepo, ref: String) {
        val target = JSONObject().put("type", "pipeline_ref_target").put("ref_type", "branch").put("ref_name", ref)
        call(repoUrl(repo, "pipelines", ""), json(JSONObject().put("target", target)))
    }

    suspend fun stopPipeline(repo: HostRepo, id: String) { call(repoUrl(repo, "pipelines", id, "stopPipeline"), method = "POST") }
}


/** Azure DevOps, one organization per token. A repository id is "project/repositoryId". */
class AzureHost(private val org: String, private val auth: suspend () -> String, private val http: OkHttpClient) : CodeHost {
    override val changeName = "Pull requests"
    override val issuesName = "Work items"

    private fun url(vararg parts: String, query: List<Pair<String, String>> = emptyList(), version: String = "7.1"): HttpUrl {
        val b = "https://dev.azure.com".toHttpUrl().newBuilder().addPathSegment(org)
        parts.forEach { b.addPathSegment(it) }
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.addQueryParameter("api-version", version).build()
    }

    private fun git(repo: HostRepo, vararg parts: String, query: List<Pair<String, String>> = emptyList()) =
        url(repo.id.substringBefore('/'), "_apis", "git", "repositories", repo.id.substringAfter('/'), *parts, query = query)

    private fun at(ref: String) = listOf("versionDescriptor.version" to ref, "versionDescriptor.versionType" to "branch")

    private suspend fun call(url: HttpUrl, post: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", auth()).header("Accept", "application/json")
        if (post != null) request.post(post.toString().toRequestBody("application/json".toMediaType()))
        http.newCall(request.build()).execute().use {
            require(it.code == 200 || it.code == 201) {
                if (it.code == 203 || it.code == 401 || it.code == 403) "Azure DevOps refused this. Check the token's scopes and expiry."
                else "Azure DevOps answered ${it.code}."
            }
            JSONObject(it.peekBody(4_000_000).string())
        }
    }

    private fun JSONObject.items(key: String = "value"): List<JSONObject> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.person(key: String) = optJSONObject(key)?.text("displayName").orEmpty()

    /** Work item text arrives as HTML. */
    private fun plain(html: String) = html.replace(Regex("(?i)<br\\s*/?>|</(p|div|li)>"), "\n\n").replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&").trim()

    override suspend fun repos(search: String) = call(url("_apis", "git", "repositories")).items()
        .filter { it.text("name").contains(search, ignoreCase = true) }
        .map {
            val project = it.getJSONObject("project").getString("name")
            HostRepo("$project/${it.getString("id")}", it.text("name"), "$project/${it.text("name")}", "", it.text("defaultBranch").removePrefix("refs/heads/"))
        }

    override suspend fun tree(repo: HostRepo, ref: String, dir: String) =
        call(git(repo, "items", query = at(ref) + listOf("scopePath" to "/$dir", "recursionLevel" to "OneLevel"))).items()
            .map { it.text("path").removePrefix("/") to it.optBoolean("isFolder") }
            .filter { it.first != dir }
            .map { (path, folder) -> HostEntry(path.substringAfterLast('/'), path, folder) }
            .sortedBy { !it.dir }

    override suspend fun file(repo: HostRepo, ref: String, path: String) =
        call(git(repo, "items", query = at(ref) + listOf("path" to "/$path", "includeContent" to "true"))).text("content")

    override suspend fun branches(repo: HostRepo) =
        call(git(repo, "refs", query = listOf("filter" to "heads/"))).items().map { it.text("name").removePrefix("refs/heads/") }

    override suspend fun commits(repo: HostRepo, ref: String) =
        call(git(repo, "commits", query = listOf("searchCriteria.itemVersion.version" to ref, "searchCriteria.\$top" to "50"))).items().map {
            val author = it.optJSONObject("author") ?: JSONObject()
            HostCommit(it.text("comment").substringBefore('\n'), author.text("name"), author.text("date").take(10))
        }

    override suspend fun threads(repo: HostRepo, changes: Boolean): List<HostThread> {
        if (changes) return call(git(repo, "pullrequests", query = listOf("searchCriteria.status" to "all", "\$top" to "50"))).items()
            .map { HostThread(it.getString("pullRequestId"), it.text("title"), it.person("createdBy"), it.text("status"), it.text("description")) }
        val project = repo.id.substringBefore('/')
        val wiql = JSONObject().put("query", "SELECT [System.Id] FROM WorkItems WHERE [System.TeamProject] = @project ORDER BY [System.ChangedDate] DESC")
        val ids = call(url(project, "_apis", "wit", "wiql", query = listOf("\$top" to "50")), wiql).items("workItems").map { it.getString("id") }
        if (ids.isEmpty()) return emptyList()
        val found = call(url("_apis", "wit", "workitems", query = listOf("ids" to ids.joinToString(",")))).items().associateBy { it.getString("id") }
        return ids.mapNotNull { id ->
            found[id]?.getJSONObject("fields")?.let {
                HostThread(id, it.text("System.Title"), it.person("System.CreatedBy"), it.text("System.State"), plain(it.text("System.Description")))
            }
        }
    }

    private fun itemComments(repo: HostRepo, number: String) =
        url(repo.id.substringBefore('/'), "_apis", "wit", "workItems", number, "comments", version = "7.1-preview.4")

    override suspend fun notes(repo: HostRepo, changes: Boolean, number: String): List<HostNote> =
        if (changes) call(git(repo, "pullRequests", number, "threads")).items()
            .filter { !it.optBoolean("isDeleted") }
            .flatMap { it.items("comments") }
            .filter { it.text("commentType") != "system" && !it.optBoolean("isDeleted") }
            .map { HostNote(it.person("author"), it.text("content")) }
        else call(itemComments(repo, number)).items("comments")
            .map { HostNote(it.person("createdBy"), plain(it.text("text"))) }.reversed()

    override suspend fun comment(repo: HostRepo, changes: Boolean, number: String, text: String) {
        if (changes) {
            val first = JSONObject().put("parentCommentId", 0).put("content", text).put("commentType", 1)
            call(git(repo, "pullRequests", number, "threads"), JSONObject().put("comments", JSONArray().put(first)).put("status", 1))
        } else {
            val html = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
            call(itemComments(repo, number), JSONObject().put("text", html))
        }
    }
}
