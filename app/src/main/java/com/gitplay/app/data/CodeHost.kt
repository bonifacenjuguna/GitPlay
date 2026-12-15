package com.gitplay.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import android.util.Base64
import okhttp3.FormBody
import okhttp3.MultipartBody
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
import com.gitplay.app.data.upload.DiffKind
import com.gitplay.app.data.upload.LineDiff

data class HostRepo(val id: String, val name: String, val path: String, val about: String, val branch: String)
data class HostEntry(val name: String, val path: String, val dir: Boolean)
data class HostNote(val author: String, val body: String)
data class HostCommit(val title: String, val author: String, val date: String, val id: String = "")
data class HostThread(
    val number: String, val title: String, val author: String, val state: String, val body: String,
    val repo: HostRepo? = null, val changes: Boolean = false, val todo: String = "",
)
data class HostRun(val id: String, val status: String, val ref: String, val date: String, val label: String = id) {
    val running get() = status == "running" || status == "pending" || status == "in progress"
}

/** One code search match: the file, its first matching line number and a few lines around it. */
data class HostHit(val path: String, val line: Int, val snippet: String)

/** Merge request approvals: how many, whether you approved, and whether you are allowed to. */
data class HostApproval(val count: Int, val mine: Boolean, val canApprove: Boolean)

/** A tag on a repository. Bitbucket and GitLab know its message and date; Azure DevOps lists only the name, commit and creator. */
data class HostTag(val name: String, val sha: String = "", val message: String = "", val date: String = "", val author: String = "", val released: Boolean = false)

/** A file or link attached to a release. [url] opens in the browser. */
data class HostAsset(val name: String, val url: String)

/** A published release (GitLab). Bitbucket and Azure DevOps have tags only. */
data class HostRelease(val tag: String, val title: String, val body: String, val date: String, val author: String, val upcoming: Boolean = false, val assets: List<HostAsset> = emptyList())

/** What [to] has that [from] does not: its commits, and all of the file changes as one unified diff. */
data class HostCompare(val commits: List<HostCommit>, val diff: String)

/**
 * Where a review comment sits: a file, a line and which side of the diff. [line] counts on the new side unless [old] is true.
 * [pair] is the other side's line number for an unchanged line (GitLab wants both). [oldPath] differs from [path] on a renamed file.
 */
data class HostAnchor(val path: String, val line: Int, val old: Boolean = false, val oldPath: String = "", val pair: Int = 0)

/** One message in a review thread. */
data class HostReply(val id: String, val author: String, val body: String, val date: String)

/**
 * A review thread: a conversation on a diff line ([anchor] set) or on the whole request (null). [resolvable] is false for
 * plain comments the platform cannot resolve.
 */
data class HostReview(val id: String, val anchor: HostAnchor?, val resolvable: Boolean, val resolved: Boolean, val comments: List<HostReply>)

/** One check on a merge or pull request: a pipeline job, a build policy or a status. [status] uses the words of [HostRun]. */
data class HostCheck(val name: String, val status: String, val detail: String = "", val url: String = "")

/** A label (GitLab, Azure pull requests) or tag (Azure work items). [color] is a hex string like "428BCA", or empty when the platform has none. */
data class HostLabel(val name: String, val color: String = "")

/** A person who can be assigned or asked to review. [handle] is the platform's own name for them (username, email) where it differs from [name]. */
data class HostPerson(val id: String, val name: String, val handle: String = "")

/** The labels and people attached to one issue, work item, merge request or pull request. */
data class HostMeta(val labels: List<HostLabel> = emptyList(), val people: List<HostPerson> = emptyList())

/**
 * Labels and assignees. GitLab has both on issues and merge requests; Azure DevOps has tags and an assignee on work items,
 * and labels and reviewers on pull requests; Bitbucket has reviewers only. A null name means the platform has no such thing.
 */
interface MetaHost {
    fun labelsName(changes: Boolean): String?
    fun peopleName(changes: Boolean): String?
    /** True where a label can be typed in freely, as Azure DevOps tags are. */
    fun canAddLabels(changes: Boolean): Boolean
    /** True where only one person can be assigned. */
    fun singlePerson(changes: Boolean): Boolean
    suspend fun meta(repo: HostRepo, changes: Boolean, number: String): HostMeta
    suspend fun labelOptions(repo: HostRepo, changes: Boolean): List<HostLabel>
    suspend fun peopleOptions(repo: HostRepo, changes: Boolean): List<HostPerson>
    suspend fun setLabels(repo: HostRepo, changes: Boolean, number: String, labels: List<String>)
    suspend fun setPeople(repo: HostRepo, changes: Boolean, number: String, people: List<HostPerson>)
}

/** What the shared repository screens need from a platform. GitLab, Bitbucket and Azure DevOps implement it. */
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
    /** Applies every change in one commit on [branch]. */
    suspend fun commit(repo: HostRepo, branch: String, message: String, changes: List<FileChange>)
    /** The file's exact bytes, for download. */
    suspend fun raw(repo: HostRepo, ref: String, path: String): ByteArray
    suspend fun merge(repo: HostRepo, number: String)
    suspend fun mine(changes: Boolean): List<HostThread>
    suspend fun pipelines(repo: HostRepo, ref: String): List<HostRun>

    // ----- Tags, releases, compare and search: the same on every platform -----
    /** True where releases exist beyond tags (GitLab), so the tab is called Releases and has a Tags switch. */
    val hasReleases: Boolean get() = false
    suspend fun releases(repo: HostRepo): List<HostRelease> = emptyList()
    suspend fun createRelease(repo: HostRepo, tag: String, title: String, notes: String): Unit =
        throw UnsupportedOperationException("This platform has tags only.")
    suspend fun tags(repo: HostRepo): List<HostTag>
    /** Tags the latest commit of [ref]. A blank [message] makes a plain tag, otherwise an annotated one. */
    suspend fun createTag(repo: HostRepo, name: String, ref: String, message: String)
    suspend fun deleteTag(repo: HostRepo, name: String)
    suspend fun compare(repo: HostRepo, from: String, to: String): HostCompare
    suspend fun searchCode(repo: HostRepo, query: String, ref: String): List<HostHit>
    /** Issues or change requests whose title matches [query]. */
    suspend fun searchThreads(repo: HostRepo, changes: Boolean, query: String): List<HostThread>
}

/** Code review: comments on diff lines, resolving threads, checks, and a quick approve. The same on every platform. */
interface ReviewHost : WriteHost {
    /** Every review thread on a merge or pull request, with the diff line it is attached to where there is one. */
    suspend fun reviews(repo: HostRepo, number: String): List<HostReview>
    suspend fun commentOnLine(repo: HostRepo, number: String, anchor: HostAnchor, text: String)
    suspend fun reply(repo: HostRepo, number: String, thread: String, text: String)
    suspend fun setResolved(repo: HostRepo, number: String, thread: String, resolved: Boolean)
    /** Pipeline jobs, build policies and statuses of a merge or pull request. */
    suspend fun checks(repo: HostRepo, number: String): List<HostCheck>
    /** Approves without opening the request. Throws where the platform refuses. */
    suspend fun approveQuick(repo: HostRepo, number: String)
    /** The request's address on the web. */
    fun pullLink(repo: HostRepo, number: String): String
}

/** A CI log made readable: terminal colour codes and progress overwrites removed, and only the last 100,000 characters kept. */
private fun cleanLog(raw: String) = raw.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "").replace("\r\n", "\n")
    .replace(Regex("[^\n]*\\r(?!\n)"), "").takeLast(100_000)

private const val MAX_FILE = 1_000_000L
private const val MAX_JSON = 4_000_000L
/** The most one file may weigh when it is uploaded or downloaded on the phone. */
const val MAX_TRANSFER = 25_000_000L

private fun Response.bytesWhole(max: Long): ByteArray {
    val body = body ?: return ByteArray(0)
    require(body.contentLength() <= max) { "This file is too large to move on the phone (limit 25 MB)." }
    val data = body.source().readByteArray(max + 1)
    require(data.size <= max) { "This file is too large to move on the phone (limit 25 MB)." }
    return data
}

private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

/** One change in a single commit: add or replace a file, delete one, or move one to a new path. */
sealed interface FileChange {
    class Put(val path: String, val bytes: ByteArray, val replace: Boolean) : FileChange
    class Remove(val path: String) : FileChange
    class Move(val from: String, val to: String) : FileChange
}

/** The full paths that already exist in [dir], so an upload knows what it replaces. */
suspend fun CodeHost.existing(repo: HostRepo, ref: String, dir: String): Set<String> =
    runCatching { tree(repo, ref, dir).map { it.path } }.getOrDefault(emptyList()).toSet()

/** A cut-off body must never be shown or committed back, so anything over the limit is refused. */
private fun Response.whole(max: Long): String {
    val body = peekBody(max + 1)
    require(body.contentLength() <= max) { "This is too large to open on the phone." }
    return body.string()
}

/** GitLab. [base] is `https://gitlab.com` or the address of a self-hosted server. */
class GitLabHost(private val auth: suspend () -> String, private val http: OkHttpClient, val base: String = GITLAB_COM) : ReviewHost, MetaHost {
    override val changeName = "Merge requests"
    override val issuesName = "Issues"

    private fun url(vararg parts: String, query: Map<String, String> = emptyMap()): HttpUrl {
        val b = "$base/api/v4".toHttpUrl().newBuilder()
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
    private fun threadOf(it: JSONObject) = HostThread(it.getString("iid"), it.text("title"), it.author(), it.text("state"), it.text("description"))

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
    ) { HostCommit(it.text("title"), it.text("author_name"), it.text("committed_date").take(10), it.text("id")) }

    override suspend fun threads(repo: HostRepo, changes: Boolean) = list(
        url("projects", repo.id, kind(changes), query = mapOf("per_page" to "50"))
    ) { threadOf(it) }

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

    /** Open merge requests where you were asked to review. [handle] is your GitLab username. */
    suspend fun toReview(handle: String) = list(url("merge_requests", query = mapOf("scope" to "all", "state" to "opened", "reviewer_username" to handle, "per_page" to "50"))) {
        val full = it.optJSONObject("references")?.text("full").orEmpty().split('#', '!').first()
        HostThread(it.getString("iid"), it.text("title"), it.author(), it.text("state"), it.text("description"), HostRepo(it.getString("project_id"), full, full, "", ""), true)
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

    // ---------- GitLab extras: CI jobs, diffs, approvals, merge options ----------

    /** The jobs of a pipeline, shown with the same status pills as pipelines. The stage rides in [HostRun.ref]. */
    suspend fun jobs(repo: HostRepo, pipeline: String) = list(url("projects", repo.id, "pipelines", pipeline, "jobs", query = mapOf("per_page" to "100"))) {
        val seconds = it.optDouble("duration", 0.0).toInt()
        val took = if (seconds <= 0) "" else if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
        HostRun(it.getString("id"), it.text("status").replace('_', ' '), it.text("stage"), took, it.text("name"))
    }

    /** The end of a job log with the terminal colour codes removed. Long logs keep only their last 100,000 characters. */
    suspend fun jobLog(repo: HostRepo, job: String): String {
        val raw = call(url("projects", repo.id, "jobs", job, "trace"), max = 8_000_000L)
        return cleanLog(raw)
    }

    suspend fun jobAction(repo: HostRepo, job: String, action: String) { call(url("projects", repo.id, "jobs", job, action), "POST") }

    private fun unified(changes: JSONArray) = (0 until changes.length()).joinToString("\n") {
        val c = changes.getJSONObject(it)
        "diff --git a/${c.text("old_path")} b/${c.text("new_path")}\n${c.text("diff")}"
    }

    /** A merge request's file changes as one unified diff, ready for the shared diff view. */
    suspend fun mergeChanges(repo: HostRepo, number: String) =
        unified(JSONObject(call(url("projects", repo.id, "merge_requests", number, "changes"))).getJSONArray("changes"))

    suspend fun commitDiff(repo: HostRepo, sha: String) =
        unified(JSONArray(call(url("projects", repo.id, "repository", "commits", sha, "diff"))))

    suspend fun approvals(repo: HostRepo, number: String): HostApproval {
        val o = JSONObject(call(url("projects", repo.id, "merge_requests", number, "approvals")))
        return HostApproval(o.optJSONArray("approved_by")?.length() ?: 0, o.optBoolean("user_has_approved"), o.optBoolean("user_can_approve"))
    }

    suspend fun approve(repo: HostRepo, number: String, on: Boolean) {
        call(url("projects", repo.id, "merge_requests", number, if (on) "approve" else "unapprove"), "POST")
    }

    suspend fun mergeWith(repo: HostRepo, number: String, squash: Boolean, removeBranch: Boolean) {
        call(url("projects", repo.id, "merge_requests", number, "merge"), "PUT",
            form("squash" to squash.toString(), "should_remove_source_branch" to removeBranch.toString()))
    }

    suspend fun createMerge(repo: HostRepo, title: String, text: String, source: String, target: String) {
        call(url("projects", repo.id, "merge_requests"), "POST",
            form("title" to title, "description" to text, "source_branch" to source, "target_branch" to target))
    }

    suspend fun deleteBranch(repo: HostRepo, name: String) { call(url("projects", repo.id, "repository", "branches", name), "DELETE") }

    /** Searches the code of one project on one branch. */
    // ---------- Code review ----------

    override suspend fun reviews(repo: HostRepo, number: String): List<HostReview> =
        list(url("projects", repo.id, "merge_requests", number, "discussions", query = mapOf("per_page" to "100"))) { d ->
            val all = d.optJSONArray("notes") ?: JSONArray()
            val notes = (0 until all.length()).map { all.getJSONObject(it) }.filter { !it.optBoolean("system") }
            if (notes.isEmpty()) return@list null
            val pos = notes.firstNotNullOfOrNull { it.optJSONObject("position") }
            val anchor = pos?.let {
                val file = it.text("new_path").ifBlank { it.text("old_path") }
                when {
                    file.isBlank() -> null
                    !it.isNull("new_line") -> HostAnchor(file, it.optInt("new_line"), false, it.text("old_path"), if (it.isNull("old_line")) 0 else it.optInt("old_line"))
                    !it.isNull("old_line") -> HostAnchor(it.text("old_path").ifBlank { file }, it.optInt("old_line"), true, it.text("old_path"))
                    else -> null
                }
            }
            val steps = notes.filter { it.optBoolean("resolvable") }
            HostReview(
                d.text("id"), anchor, steps.isNotEmpty(), steps.isNotEmpty() && steps.all { it.optBoolean("resolved") },
                notes.map { HostReply(it.text("id"), it.author(), it.text("body"), it.text("created_at").take(10)) },
            )
        }.filterNotNull()

    override suspend fun commentOnLine(repo: HostRepo, number: String, anchor: HostAnchor, text: String) {
        val refs = JSONObject(call(url("projects", repo.id, "merge_requests", number))).optJSONObject("diff_refs")
        require(refs != null) { "GitLab has no diff to attach this comment to yet. Try again in a moment." }
        val fields = mutableListOf(
            "body" to text, "position[position_type]" to "text",
            "position[base_sha]" to refs.text("base_sha"), "position[start_sha]" to refs.text("start_sha"), "position[head_sha]" to refs.text("head_sha"),
            "position[new_path]" to anchor.path, "position[old_path]" to anchor.oldPath.ifBlank { anchor.path },
        )
        if (anchor.old) fields += "position[old_line]" to anchor.line.toString()
        else {
            fields += "position[new_line]" to anchor.line.toString()
            if (anchor.pair > 0) fields += "position[old_line]" to anchor.pair.toString()
        }
        call(url("projects", repo.id, "merge_requests", number, "discussions"), "POST", form(*fields.toTypedArray()))
    }

    override suspend fun reply(repo: HostRepo, number: String, thread: String, text: String) {
        call(url("projects", repo.id, "merge_requests", number, "discussions", thread, "notes"), "POST", form("body" to text))
    }

    override suspend fun setResolved(repo: HostRepo, number: String, thread: String, resolved: Boolean) {
        call(url("projects", repo.id, "merge_requests", number, "discussions", thread), "PUT", form("resolved" to resolved.toString()))
    }

    /** The jobs of the merge request's latest pipeline, one check each. */
    override suspend fun checks(repo: HostRepo, number: String): List<HostCheck> {
        val pipeline = JSONObject(call(url("projects", repo.id, "merge_requests", number))).optJSONObject("head_pipeline") ?: return emptyList()
        return list(url("projects", repo.id, "pipelines", pipeline.text("id"), "jobs", query = mapOf("per_page" to "100"))) {
            val failedButAllowed = it.optBoolean("allow_failure") && it.text("status") == "failed"
            HostCheck(it.text("name"), if (failedButAllowed) "skipped" else it.text("status").replace('_', ' '), it.text("stage"), it.text("web_url"))
        }
    }

    override suspend fun approveQuick(repo: HostRepo, number: String) { approve(repo, number, true) }

    override fun pullLink(repo: HostRepo, number: String) = "$base/${repo.path}/-/merge_requests/$number"

    override suspend fun searchCode(repo: HostRepo, query: String, ref: String) = list(
        url("projects", repo.id, "search", query = mapOf("scope" to "blobs", "search" to query, "ref" to ref, "per_page" to "30"))
    ) { HostHit(it.text("path").ifBlank { it.text("filename") }, it.optInt("startline"), it.text("data").trim().lines().take(3).joinToString("\n") { l -> l.trim() }) }

    suspend fun markAllDone() { call(url("todos", "mark_as_done"), "POST") }

    suspend fun assignToMe(repo: HostRepo, changes: Boolean, number: String) {
        val me = JSONObject(call(url("user"))).getString("id")
        call(url("projects", repo.id, kind(changes), number), "PUT", form("assignee_ids" to me))
    }

    suspend fun addTodo(repo: HostRepo, changes: Boolean, number: String) { call(url("projects", repo.id, kind(changes), number, "todo"), "POST") }

    // ---------- Releases, tags, compare and search ----------

    override val hasReleases: Boolean get() = true

    override suspend fun releases(repo: HostRepo) = list(url("projects", repo.id, "releases", query = mapOf("per_page" to "30"))) { r ->
        val assets = r.optJSONObject("assets")
        val links = assets?.optJSONArray("links")?.let { a -> (0 until a.length()).map { HostAsset(a.getJSONObject(it).text("name"), a.getJSONObject(it).text("url")) } }.orEmpty()
        val zip = assets?.optJSONArray("sources")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.text("format") == "zip" } }
        HostRelease(
            r.text("tag_name"), r.text("name"), r.text("description"), r.text("released_at"), r.author(), r.optBoolean("upcoming_release"),
            links + listOfNotNull(zip?.let { HostAsset("Source code (zip)", it.text("url")) }),
        )
    }

    override suspend fun createRelease(repo: HostRepo, tag: String, title: String, notes: String) {
        call(url("projects", repo.id, "releases"), "POST", form("tag_name" to tag, "name" to title.ifBlank { tag }, "description" to notes))
    }

    override suspend fun tags(repo: HostRepo) = list(url("projects", repo.id, "repository", "tags", query = mapOf("per_page" to "50"))) {
        val c = it.optJSONObject("commit")
        HostTag(it.text("name"), c?.text("id") ?: it.text("target"), it.text("message").ifBlank { c?.text("title").orEmpty() }, c?.text("committed_date").orEmpty(), c?.text("author_name").orEmpty(), it.optJSONObject("release") != null)
    }

    override suspend fun createTag(repo: HostRepo, name: String, ref: String, message: String) {
        val fields = mutableListOf("tag_name" to name, "ref" to ref)
        if (message.isNotBlank()) fields += "message" to message
        call(url("projects", repo.id, "repository", "tags"), "POST", form(*fields.toTypedArray()))
    }

    override suspend fun deleteTag(repo: HostRepo, name: String) { call(url("projects", repo.id, "repository", "tags", name), "DELETE") }

    override suspend fun compare(repo: HostRepo, from: String, to: String): HostCompare {
        val o = JSONObject(call(url("projects", repo.id, "repository", "compare", query = mapOf("from" to from, "to" to to)), max = 8_000_000L))
        val all = o.optJSONArray("commits") ?: JSONArray()
        val commits = (0 until all.length()).map { all.getJSONObject(it) }.map { HostCommit(it.text("title"), it.text("author_name"), it.text("committed_date").take(10), it.text("id")) }
        return HostCompare(commits, unified(o.optJSONArray("diffs") ?: JSONArray()))
    }

    override suspend fun searchThreads(repo: HostRepo, changes: Boolean, query: String) =
        list(url("projects", repo.id, kind(changes), query = mapOf("search" to query, "scope" to "all", "per_page" to "30"))) { threadOf(it) }

    // ---------- Labels and assignees ----------

    override fun labelsName(changes: Boolean): String? = "Labels"
    override fun peopleName(changes: Boolean): String? = "Assignees"
    override fun canAddLabels(changes: Boolean) = false
    override fun singlePerson(changes: Boolean) = false

    private fun person(o: JSONObject) = HostPerson(o.getString("id"), o.text("name").ifBlank { o.text("username") }, o.text("username"))

    override suspend fun labelOptions(repo: HostRepo, changes: Boolean) =
        list(url("projects", repo.id, "labels", query = mapOf("per_page" to "100"))) { HostLabel(it.text("name"), it.text("color").removePrefix("#")) }

    override suspend fun peopleOptions(repo: HostRepo, changes: Boolean) =
        list(url("projects", repo.id, "members", "all", query = mapOf("per_page" to "100"))) {
            val state = it.text("state")
            if (state.isNotEmpty() && state != "active") null else person(it)
        }.filterNotNull()

    override suspend fun meta(repo: HostRepo, changes: Boolean, number: String): HostMeta = coroutineScope {
        val item = async { JSONObject(call(url("projects", repo.id, kind(changes), number))) }
        val known = async { runCatching { labelOptions(repo, changes) }.getOrDefault(emptyList()) }
        val o = item.await()
        val colors = known.await().associate { it.name to it.color }
        val names = o.optJSONArray("labels")?.let { a -> (0 until a.length()).map { i -> a.optString(i) } }.orEmpty()
        val who = o.optJSONArray("assignees")?.let { a -> (0 until a.length()).map { i -> person(a.getJSONObject(i)) } }.orEmpty()
        HostMeta(names.map { HostLabel(it, colors[it].orEmpty()) }, who)
    }

    override suspend fun setLabels(repo: HostRepo, changes: Boolean, number: String, labels: List<String>) {
        call(url("projects", repo.id, kind(changes), number), "PUT", form("labels" to labels.joinToString(",")))
    }

    override suspend fun setPeople(repo: HostRepo, changes: Boolean, number: String, people: List<HostPerson>) {
        // "0" is how GitLab is told to clear every assignee.
        val body = FormBody.Builder().apply { if (people.isEmpty()) add("assignee_ids[]", "0") else people.forEach { add("assignee_ids[]", it.id) } }.build()
        call(url("projects", repo.id, kind(changes), number), "PUT", body)
    }

    override suspend fun editFile(repo: HostRepo, branch: String, path: String, content: String, message: String) {
        val action = JSONObject().put("action", "update").put("file_path", path).put("content", content)
        val body = JSONObject().put("branch", branch).put("commit_message", message).put("actions", JSONArray().put(action))
        call(url("projects", repo.id, "repository", "commits"), "POST", body.toString().toRequestBody("application/json".toMediaType()))
    }

    override suspend fun commit(repo: HostRepo, branch: String, message: String, changes: List<FileChange>) {
        val actions = JSONArray()
        changes.forEach { c ->
            actions.put(when (c) {
                is FileChange.Put -> JSONObject().put("action", if (c.replace) "update" else "create").put("file_path", c.path)
                    .put("content", b64(c.bytes)).put("encoding", "base64")
                is FileChange.Remove -> JSONObject().put("action", "delete").put("file_path", c.path)
                is FileChange.Move -> JSONObject().put("action", "move").put("file_path", c.to).put("previous_path", c.from)
            })
        }
        val body = JSONObject().put("branch", branch).put("commit_message", message).put("actions", actions)
        call(url("projects", repo.id, "repository", "commits"), "POST", body.toString().toRequestBody("application/json".toMediaType()))
    }

    override suspend fun raw(repo: HostRepo, ref: String, path: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url("projects", repo.id, "repository", "files", path, "raw", query = mapOf("ref" to ref))).header("Authorization", auth()).build()
        http.newCall(request).execute().use {
            require(it.isSuccessful) { "GitLab answered ${it.code}." }
            it.bytesWhole(MAX_TRANSFER)
        }
    }
}

/** Bitbucket Cloud. Repositories are listed one workspace at a time, and there is no issue tracker. */
class BitbucketHost(private val auth: suspend () -> String, private val http: OkHttpClient) : ReviewHost, MetaHost {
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

    private fun commitOf(it: JSONObject): HostCommit {
        val author = it.child("author")
        return HostCommit(it.text("message").substringBefore('\n'), author.child("user").text("display_name").ifBlank { author.text("raw") }, it.text("date").take(10), it.text("hash"))
    }

    private fun simplePull(it: JSONObject) =
        HostThread(it.getString("id"), it.text("title"), it.child("author").text("display_name"), it.text("state").lowercase(), it.child("summary").text("raw"))

    override suspend fun commits(repo: HostRepo, ref: String) =
        values(repoUrl(repo, "commits", query = listOf("include" to ref, "pagelen" to "50"))).map(::commitOf)

    override suspend fun threads(repo: HostRepo, changes: Boolean) = values(
        repoUrl(repo, "pullrequests", query = listOf("state" to "OPEN", "state" to "MERGED", "state" to "DECLINED", "pagelen" to "50"))
    ).map(::simplePull)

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

    override suspend fun commit(repo: HostRepo, branch: String, message: String, changes: List<FileChange>) {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("message", message).addFormDataPart("branch", branch)
        // Bitbucket has no move: write the file at its new path, then delete the old one.
        changes.forEach { c ->
            when (c) {
                is FileChange.Put -> form.addFormDataPart("/${c.path}", c.path.substringAfterLast('/'), c.bytes.toRequestBody("application/octet-stream".toMediaType()))
                is FileChange.Remove -> form.addFormDataPart("files", c.path)
                is FileChange.Move -> {
                    form.addFormDataPart("/${c.to}", c.to.substringAfterLast('/'), raw(repo, branch, c.from).toRequestBody("application/octet-stream".toMediaType()))
                    form.addFormDataPart("files", c.from)
                }
            }
        }
        call(repoUrl(repo, "src"), form.build())
    }

    override suspend fun raw(repo: HostRepo, ref: String, path: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(repoUrl(repo, "src", head(repo, ref), *path.split('/').toTypedArray())).header("Authorization", auth()).build()
        http.newCall(request).execute().use {
            require(it.isSuccessful) { "Bitbucket answered ${it.code}." }
            it.bytesWhole(MAX_TRANSFER)
        }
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

    // ---------- Code review ----------

    override suspend fun reviews(repo: HostRepo, number: String): List<HostReview> {
        val all = values(repoUrl(repo, "pullrequests", number, "comments", query = listOf("pagelen" to "100"))).filter { !it.optBoolean("deleted") }
        fun entry(it: JSONObject) = HostReply(it.text("id"), it.child("user").text("display_name"), it.child("content").text("raw"), it.text("created_on").take(10))
        val byParent = all.filter { it.has("parent") && !it.isNull("parent") }.groupBy { it.child("parent").text("id") }
        return all.filter { !it.has("parent") || it.isNull("parent") }.map { root ->
            val inline = root.optJSONObject("inline")
            val anchor = inline?.let {
                val path = it.text("path")
                when {
                    path.isBlank() -> null
                    !it.isNull("to") -> HostAnchor(path, it.optInt("to"))
                    !it.isNull("from") -> HostAnchor(path, it.optInt("from"), true)
                    else -> null // a comment on the whole file
                }
            }
            val id = root.text("id")
            HostReview(id, anchor, true, root.has("resolution") && !root.isNull("resolution"), listOf(entry(root)) + (byParent[id] ?: emptyList()).map(::entry))
        }
    }

    override suspend fun commentOnLine(repo: HostRepo, number: String, anchor: HostAnchor, text: String) {
        val inline = JSONObject().put("path", anchor.path).put(if (anchor.old) "from" else "to", anchor.line)
        val body = JSONObject().put("content", JSONObject().put("raw", text)).put("inline", inline)
        call(repoUrl(repo, "pullrequests", number, "comments"), json(body))
    }

    override suspend fun reply(repo: HostRepo, number: String, thread: String, text: String) {
        val body = JSONObject().put("content", JSONObject().put("raw", text)).put("parent", JSONObject().put("id", thread.toLong()))
        call(repoUrl(repo, "pullrequests", number, "comments"), json(body))
    }

    override suspend fun setResolved(repo: HostRepo, number: String, thread: String, resolved: Boolean) {
        call(repoUrl(repo, "pullrequests", number, "comments", thread, "resolve"), method = if (resolved) "POST" else "DELETE")
    }

    override suspend fun checks(repo: HostRepo, number: String): List<HostCheck> =
        values(repoUrl(repo, "pullrequests", number, "statuses", query = listOf("pagelen" to "50"))).map {
            val status = when (it.text("state")) {
                "SUCCESSFUL" -> "success"
                "FAILED" -> "failed"
                "INPROGRESS" -> "running"
                "STOPPED" -> "cancelled"
                else -> it.text("state").lowercase()
            }
            HostCheck(it.text("name").ifBlank { it.text("key") }, status, it.text("description"), it.text("url"))
        }

    override suspend fun approveQuick(repo: HostRepo, number: String) { review(repo, number, "approve", true) }

    override fun pullLink(repo: HostRepo, number: String) = "https://bitbucket.org/${repo.path}/pull-requests/$number"

    // ---------- Tags, compare and search ----------

    override suspend fun tags(repo: HostRepo) = values(repoUrl(repo, "refs", "tags", query = listOf("sort" to "-target.date", "pagelen" to "50"))).map {
        val target = it.child("target")
        val author = target.child("author")
        HostTag(
            it.text("name"), target.text("hash"), it.text("message").ifBlank { target.text("message").substringBefore('\n') }, target.text("date"),
            author.child("user").text("display_name").ifBlank { author.text("raw").substringBefore(" <") },
        )
    }

    override suspend fun createTag(repo: HostRepo, name: String, ref: String, message: String) {
        val body = JSONObject().put("name", name).put("target", JSONObject().put("hash", head(repo, ref)))
        if (message.isNotBlank()) body.put("message", message)
        call(repoUrl(repo, "refs", "tags"), json(body))
    }

    override suspend fun deleteTag(repo: HostRepo, name: String) { call(repoUrl(repo, "refs", "tags", name), method = "DELETE") }

    /** Commits on [to] that are not on [from], and the diff of [to] against where it left [from]. */
    override suspend fun compare(repo: HostRepo, from: String, to: String): HostCompare {
        val base = head(repo, from)
        val tip = head(repo, to)
        val commits = values(repoUrl(repo, "commits", query = listOf("include" to tip, "exclude" to base, "pagelen" to "50"))).map(::commitOf)
        // Bitbucket reads "a..b" as what a adds on top of b, the same order its pull request diffs use.
        val diff = if (commits.isEmpty()) "" else call(repoUrl(repo, "diff", "$tip..$base"), max = MAX_FILE)
        return HostCompare(commits, diff)
    }

    /** Bitbucket indexes the main branch only, so [ref] is not used. The search is workspace-wide and narrowed to this repository. */
    override suspend fun searchCode(repo: HostRepo, query: String, ref: String): List<HostHit> =
        values(url("workspaces", repo.id.substringBefore('/'), "search", "code", query = listOf("search_query" to "$query repo:${repo.id.substringAfter('/')}", "pagelen" to "30"))).map { r ->
            val first = r.optJSONArray("content_matches")?.optJSONObject(0)?.optJSONArray("lines")
            val lines = first?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            val snippet = lines.take(3).joinToString("\n") { l ->
                val parts = l.optJSONArray("segments")
                (if (parts == null) "" else (0 until parts.length()).joinToString("") { parts.getJSONObject(it).text("text") }).trim()
            }
            HostHit(r.child("file").text("path"), lines.firstOrNull()?.optInt("line") ?: 0, snippet)
        }

    override suspend fun searchThreads(repo: HostRepo, changes: Boolean, query: String) = values(
        repoUrl(repo, "pullrequests", query = listOf("q" to "title ~ \"${query.replace("\"", "")}\"", "state" to "OPEN", "state" to "MERGED", "state" to "DECLINED", "pagelen" to "30"))
    ).map(::simplePull)

    // ---------- Reviewers (Bitbucket has no labels) ----------

    override fun labelsName(changes: Boolean): String? = null
    override fun peopleName(changes: Boolean): String? = "Reviewers"
    override fun canAddLabels(changes: Boolean) = false
    override fun singlePerson(changes: Boolean) = false

    private fun person(u: JSONObject) = HostPerson(u.text("uuid"), u.text("display_name").ifBlank { u.text("nickname") }, u.text("nickname"))

    override suspend fun labelOptions(repo: HostRepo, changes: Boolean) = emptyList<HostLabel>()
    override suspend fun setLabels(repo: HostRepo, changes: Boolean, number: String, labels: List<String>) {}

    override suspend fun meta(repo: HostRepo, changes: Boolean, number: String): HostMeta {
        val all = JSONObject(call(repoUrl(repo, "pullrequests", number))).optJSONArray("reviewers")
        return HostMeta(emptyList(), if (all == null) emptyList() else (0 until all.length()).map { person(all.getJSONObject(it)) })
    }

    override suspend fun peopleOptions(repo: HostRepo, changes: Boolean) =
        values(url("workspaces", repo.id.substringBefore('/'), "members", query = listOf("pagelen" to "100")))
            .map { person(it.child("user")) }.filter { it.id.isNotBlank() }

    override suspend fun setPeople(repo: HostRepo, changes: Boolean, number: String, people: List<HostPerson>) {
        val current = JSONObject(call(repoUrl(repo, "pullrequests", number)))
        val body = JSONObject().put("title", current.text("title")).put("reviewers", JSONArray(people.map { JSONObject().put("uuid", it.id) }))
        call(repoUrl(repo, "pullrequests", number), json(body), "PUT")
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

    // ---------- Bitbucket extras: pipeline steps and logs, commit diffs, merge options, approval count ----------

    /** The steps of a pipeline, shown with the same status pills as pipelines. Their position rides in [HostRun.ref]. */
    suspend fun steps(repo: HostRepo, pipeline: String) = values(repoUrl(repo, "pipelines", pipeline, "steps", "")).mapIndexed { i, it ->
        val state = it.child("state")
        val status = state.child("result").text("name").ifBlank { state.text("name") }.lowercase().replace('_', ' ')
        val seconds = it.optInt("duration_in_seconds", 0)
        val took = if (seconds <= 0) "" else if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
        HostRun(it.getString("uuid"), status, "Step ${i + 1}", took, it.text("name").ifBlank { "Step ${i + 1}" })
    }

    /** The end of a step log with terminal colour codes removed. Long logs keep only their last 100,000 characters. */
    suspend fun stepLog(repo: HostRepo, pipeline: String, step: String): String {
        val raw = call(repoUrl(repo, "pipelines", pipeline, "steps", step, "log"), max = 8_000_000L)
        return cleanLog(raw)
    }

    suspend fun commitDiff(repo: HostRepo, hash: String) = call(repoUrl(repo, "diff", hash), max = MAX_FILE)

    /** How many reviewers have approved a pull request. */
    suspend fun approvedCount(repo: HostRepo, number: String): Int {
        val all = JSONObject(call(repoUrl(repo, "pullrequests", number))).optJSONArray("participants") ?: return 0
        return (0 until all.length()).count { all.getJSONObject(it).optBoolean("approved") }
    }

    suspend fun mergeWith(repo: HostRepo, number: String, squash: Boolean, closeBranch: Boolean) {
        val body = JSONObject().put("merge_strategy", if (squash) "squash" else "merge_commit").put("close_source_branch", closeBranch)
        call(repoUrl(repo, "pullrequests", number, "merge"), json(body))
    }
}


/** Azure DevOps, one organization per token. A repository id is "project/repositoryId". */
class AzureHost(private val org: String, private val auth: suspend () -> String, private val http: OkHttpClient) : ReviewHost, MetaHost {
    override val changeName = "Pull requests"
    override val issuesName = "Work items"

    private fun url(vararg parts: String, query: List<Pair<String, String>> = emptyList(), version: String = "7.1"): HttpUrl {
        val b = "https://dev.azure.com".toHttpUrl().newBuilder().addPathSegment(org)
        parts.forEach { b.addPathSegment(it) }
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.addQueryParameter("api-version", version).build()
    }

    private fun project(repo: HostRepo) = repo.id.substringBefore('/')
    private fun git(repo: HostRepo, vararg parts: String, query: List<Pair<String, String>> = emptyList()) =
        url(project(repo), "_apis", "git", "repositories", repo.id.substringAfter('/'), *parts, query = query)

    private fun at(ref: String, type: String = "branch") = listOf("versionDescriptor.version" to ref, "versionDescriptor.versionType" to type)

    private suspend fun send(url: HttpUrl, body: String? = null, method: String = if (body == null) "GET" else "POST", type: String = "application/json"): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", auth()).header("Accept", "application/json")
        if (method != "GET") request.method(method, (body ?: "").toRequestBody(type.toMediaType()))
        http.newCall(request.build()).execute().use {
            require(it.code == 200 || it.code == 201 || it.code == 204) {
                if (it.code == 203 || it.code == 401 || it.code == 403) "Azure DevOps refused this. Check the token's scopes (Code, Work Items and Build, with write access) and expiry."
                else runCatching { JSONObject(it.peekBody(20_000).string()).getString("message") }.getOrDefault("Azure DevOps answered ${it.code}.")
            }
            it.whole(MAX_JSON)
        }
    }

    private suspend fun call(url: HttpUrl, post: Any? = null, method: String = if (post == null) "GET" else "POST") = JSONObject(send(url, post?.toString(), method))

    private fun JSONObject.items(key: String = "value"): List<JSONObject> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.person(key: String) = optJSONObject(key)?.text("displayName").orEmpty()

    /** Work item text arrives as HTML. */
    private fun plain(html: String) = html.replace(Regex("(?i)<br\\s*/?>|</(p|div|li)>"), "\n\n").replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&").trim()

    private fun html(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")

    private fun repoOf(project: String, it: JSONObject) =
        HostRepo("$project/${it.getString("id")}", it.text("name"), "$project/${it.text("name")}", "", it.text("defaultBranch").removePrefix("refs/heads/"))

    override suspend fun repos(search: String) = call(url("_apis", "git", "repositories")).items()
        .filter { it.text("name").contains(search, ignoreCase = true) }
        .map { repoOf(it.getJSONObject("project").getString("name"), it) }

    override suspend fun tree(repo: HostRepo, ref: String, dir: String) =
        call(git(repo, "items", query = at(ref) + listOf("scopePath" to "/$dir", "recursionLevel" to "OneLevel"))).items()
            .map { it.text("path").removePrefix("/") to it.optBoolean("isFolder") }
            .filter { it.first != dir }
            .map { (path, folder) -> HostEntry(path.substringAfterLast('/'), path, folder) }
            .sortedBy { !it.dir }

    override suspend fun file(repo: HostRepo, ref: String, path: String) =
        call(git(repo, "items", query = at(ref) + listOf("path" to "/$path", "includeContent" to "true"))).text("content")
            .also { require(it.length <= MAX_FILE) { "This is too large to open on the phone." } }

    override suspend fun branches(repo: HostRepo) =
        call(git(repo, "refs", query = listOf("filter" to "heads/"))).items().map { it.text("name").removePrefix("refs/heads/") }

    override suspend fun commits(repo: HostRepo, ref: String) =
        call(git(repo, "commits", query = listOf("searchCriteria.itemVersion.version" to ref, "searchCriteria.\$top" to "50"))).items().map(::commitOf)

    private fun commitOf(it: JSONObject): HostCommit {
        val author = it.optJSONObject("author") ?: JSONObject()
        return HostCommit(it.text("comment").substringBefore('\n'), author.text("name"), author.text("date").take(10), it.text("commitId"))
    }

    // ----- Work items -----

    private suspend fun workItems(ids: List<String>): List<HostThread> {
        if (ids.isEmpty()) return emptyList()
        val fields = "System.Id,System.Title,System.State,System.CreatedBy,System.Description,System.WorkItemType,System.TeamProject"
        val found = call(url("_apis", "wit", "workitems", query = listOf("ids" to ids.joinToString(","), "fields" to fields))).items().associateBy { it.getString("id") }
        return ids.mapNotNull { id ->
            found[id]?.getJSONObject("fields")?.let {
                val project = it.text("System.TeamProject")
                HostThread(
                    id, it.text("System.Title"), it.person("System.CreatedBy"), it.text("System.State"), plain(it.text("System.Description")),
                    HostRepo("$project/work", project, project, "", ""), false, it.text("System.WorkItemType"),
                )
            }
        }
    }

    private suspend fun wiql(query: String, top: Int = 50) =
        workItems(call(url("_apis", "wit", "wiql", query = listOf("\$top" to "$top")), JSONObject().put("query", query)).items("workItems").map { it.getString("id") })

    override suspend fun threads(repo: HostRepo, changes: Boolean): List<HostThread> {
        if (changes) return call(git(repo, "pullrequests", query = listOf("searchCriteria.status" to "all", "\$top" to "50"))).items().map(::pull)
        return wiql("SELECT [System.Id] FROM WorkItems WHERE [System.TeamProject] = '${project(repo).replace("'", "''")}' ORDER BY [System.ChangedDate] DESC")
    }

    private fun itemComments(repo: HostRepo, number: String) =
        url(project(repo), "_apis", "wit", "workItems", number, "comments", version = "7.1-preview.4")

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
        } else call(itemComments(repo, number), JSONObject().put("text", html(text)))
    }

    private fun patchOp(path: String, value: String) = JSONObject().put("op", "add").put("path", path).put("value", value)
    private suspend fun patchItem(url: HttpUrl, ops: JSONArray, method: String) { send(url, ops.toString(), method, "application/json-patch+json") }

    suspend fun itemTypes(repo: HostRepo) = call(url(project(repo), "_apis", "wit", "workitemtypes")).items().map { it.text("name") }

    suspend fun createItem(repo: HostRepo, type: String, title: String, text: String) {
        val ops = JSONArray().put(patchOp("/fields/System.Title", title))
        if (text.isNotBlank()) ops.put(patchOp("/fields/System.Description", html(text)))
        patchItem(url(project(repo), "_apis", "wit", "workitems", "\$$type"), ops, "POST")
    }

    suspend fun itemStates(repo: HostRepo, type: String) =
        call(url(project(repo), "_apis", "wit", "workitemtypes", type, "states", version = "7.1-preview.1")).items().map { it.text("name") }

    suspend fun setItemState(repo: HostRepo, number: String, state: String) {
        patchItem(url(project(repo), "_apis", "wit", "workitems", number), JSONArray().put(patchOp("/fields/System.State", state)), "PATCH")
    }

    // ----- Projects, and what is assigned to the signed-in person -----

    private var me = ""
    private suspend fun me() = me.ifEmpty {
        call(url("_apis", "connectionData", version = "7.1-preview.1")).getJSONObject("authenticatedUser").getString("id").also { me = it }
    }

    private suspend fun projectNames() = call(url("_apis", "projects", query = listOf("\$top" to "100"))).items().map { it.text("name") }

    suspend fun projects() = call(url("_apis", "projects", query = listOf("\$top" to "100"))).items()
        .map { HostRepo(it.text("name"), it.text("name"), it.text("name"), it.text("description"), "") }

    suspend fun projectRepos(project: HostRepo) = call(url(project.id, "_apis", "git", "repositories")).items().map { repoOf(project.id, it) }

    private fun pull(it: JSONObject): HostThread {
        val r = it.optJSONObject("repository") ?: JSONObject()
        val project = r.optJSONObject("project")?.text("name").orEmpty()
        val repo = HostRepo("$project/${r.text("id")}", r.text("name"), "$project/${r.text("name")}", "", "")
        return HostThread(it.getString("pullRequestId"), it.text("title"), it.person("createdBy"), it.text("status"), it.text("description"), repo, true)
    }

    /** Pull requests are asked for one project at a time, as the platform has no single list across them. */
    private suspend fun pullsWhere(vararg criteria: Pair<String, String>): List<HostThread> = coroutineScope {
        projectNames().map { name ->
            async {
                runCatching {
                    call(url(name, "_apis", "git", "pullrequests", query = listOf("searchCriteria.status" to "active", "\$top" to "50") + criteria)).items().map(::pull)
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    override suspend fun mine(changes: Boolean): List<HostThread> =
        if (changes) pullsWhere("searchCriteria.creatorId" to me())
        else wiql("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = @Me AND [System.State] NOT IN ('Closed', 'Done', 'Removed', 'Completed') ORDER BY [System.ChangedDate] DESC")

    suspend fun toReview(): List<HostThread> = pullsWhere("searchCriteria.reviewerId" to me())

    // ----- Branches and files -----

    private suspend fun head(repo: HostRepo, branch: String) =
        call(git(repo, "refs", query = listOf("filter" to "heads/$branch"))).items().firstOrNull { it.text("name") == "refs/heads/$branch" }
            ?.text("objectId") ?: throw IllegalArgumentException("This repository has no such branch yet.")

    override suspend fun createBranch(repo: HostRepo, name: String, from: String) {
        val update = JSONObject().put("name", "refs/heads/$name").put("oldObjectId", "0".repeat(40)).put("newObjectId", head(repo, from))
        val result = call(git(repo, "refs"), JSONArray().put(update))
        require(result.items().all { it.optBoolean("success") }) { "Couldn't create that branch. It may already exist." }
    }

    override suspend fun editFile(repo: HostRepo, branch: String, path: String, content: String, message: String) {
        val change = JSONObject().put("changeType", "edit").put("item", JSONObject().put("path", "/$path"))
            .put("newContent", JSONObject().put("content", content).put("contentType", "rawtext"))
        val commit = JSONObject().put("comment", message).put("changes", JSONArray().put(change))
        val update = JSONObject().put("name", "refs/heads/$branch").put("oldObjectId", head(repo, branch))
        call(git(repo, "pushes"), JSONObject().put("refUpdates", JSONArray().put(update)).put("commits", JSONArray().put(commit)))
    }

    override suspend fun commit(repo: HostRepo, branch: String, message: String, changes: List<FileChange>) {
        val list = JSONArray()
        changes.forEach { c ->
            list.put(when (c) {
                is FileChange.Put -> JSONObject().put("changeType", if (c.replace) "edit" else "add").put("item", JSONObject().put("path", "/${c.path}"))
                    .put("newContent", JSONObject().put("content", b64(c.bytes)).put("contentType", "base64encoded"))
                is FileChange.Remove -> JSONObject().put("changeType", "delete").put("item", JSONObject().put("path", "/${c.path}"))
                is FileChange.Move -> JSONObject().put("changeType", "rename").put("sourceServerItem", "/${c.from}").put("item", JSONObject().put("path", "/${c.to}"))
            })
        }
        val commit = JSONObject().put("comment", message).put("changes", list)
        val update = JSONObject().put("name", "refs/heads/$branch").put("oldObjectId", head(repo, branch))
        call(git(repo, "pushes"), JSONObject().put("refUpdates", JSONArray().put(update)).put("commits", JSONArray().put(commit)))
    }

    override suspend fun raw(repo: HostRepo, ref: String, path: String): ByteArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().header("Authorization", auth()).header("Accept", "application/octet-stream")
            .url(git(repo, "items", query = at(ref) + listOf("path" to "/$path", "download" to "true", "\$format" to "octetStream"))).build()
        http.newCall(request).execute().use {
            require(it.isSuccessful) { "Azure DevOps answered ${it.code}." }
            it.bytesWhole(MAX_TRANSFER)
        }
    }

    // ----- Pull requests -----

    private fun pullUrl(repo: HostRepo, number: String) = git(repo, "pullRequests", number)

    suspend fun createPull(repo: HostRepo, title: String, text: String, source: String, target: String) {
        call(git(repo, "pullrequests"), JSONObject().put("title", title).put("description", text)
            .put("sourceRefName", "refs/heads/$source").put("targetRefName", "refs/heads/$target"))
    }

    /** Completing a pull request merges it; branch policies on the server still apply. */
    override suspend fun merge(repo: HostRepo, number: String) = mergeWith(repo, number, false, false)

    suspend fun mergeWith(repo: HostRepo, number: String, squash: Boolean, deleteBranch: Boolean) {
        val pr = call(pullUrl(repo, number))
        require(pr.text("mergeStatus") != "conflicts") { "This pull request has merge conflicts. Resolve them on Azure DevOps first." }
        val tip = JSONObject().put("commitId", pr.getJSONObject("lastMergeSourceCommit").getString("commitId"))
        val options = JSONObject().put("mergeStrategy", if (squash) "squash" else "noFastForward").put("deleteSourceBranch", deleteBranch)
        call(pullUrl(repo, number), JSONObject().put("status", "completed").put("lastMergeSourceCommit", tip).put("completionOptions", options), "PATCH")
    }

    suspend fun abandon(repo: HostRepo, number: String) { call(pullUrl(repo, number), JSONObject().put("status", "abandoned"), "PATCH") }
    suspend fun reactivate(repo: HostRepo, number: String) { call(pullUrl(repo, number), JSONObject().put("status", "active"), "PATCH") }

    /** 10 approved, 5 approved with suggestions, 0 none, -5 waiting for the author, -10 rejected. */
    suspend fun myVote(repo: HostRepo, number: String): Int {
        val id = me()
        return call(pullUrl(repo, number)).items("reviewers").firstOrNull { it.text("id") == id }?.optInt("vote") ?: 0
    }

    suspend fun vote(repo: HostRepo, number: String, vote: Int) {
        call(git(repo, "pullRequests", number, "reviewers", me()), JSONObject().put("vote", vote), "PUT")
    }

    /** Azure DevOps has no unified diff, so both versions of each changed file are fetched and compared here. */
    suspend fun diff(repo: HostRepo, number: String): String {
        val iteration = call(git(repo, "pullRequests", number, "iterations")).items().lastOrNull() ?: return ""
        val base = iteration.optJSONObject("commonRefCommit")?.text("commitId").orEmpty()
        val tip = iteration.optJSONObject("sourceRefCommit")?.text("commitId").orEmpty()
        val changed = call(git(repo, "pullRequests", number, "iterations", iteration.getString("id"), "changes", query = listOf("\$top" to "100"))).items("changeEntries")
        return changesDiff(repo, base, tip, changed)
    }

    /** What one commit changed, as a unified diff against its first parent. */
    suspend fun commitDiff(repo: HostRepo, sha: String): String {
        val parent = call(git(repo, "commits", sha)).optJSONArray("parents")?.optString(0).orEmpty()
        val changed = call(git(repo, "commits", sha, "changes", query = listOf("\$top" to "100"))).items("changes")
        return changesDiff(repo, parent, sha, changed)
    }

    /** Compares the two versions of each changed file, for at most 25 files. */
    private suspend fun changesDiff(repo: HostRepo, base: String, tip: String, changed: List<JSONObject>): String {
        val all = changed.filter { it.optJSONObject("item")?.optBoolean("isFolder") != true && it.optJSONObject("item")?.has("path") == true }
        val shown = all.take(25)
        val parts = coroutineScope {
            shown.map { c ->
                async {
                    val type = c.text("changeType")
                    val path = c.getJSONObject("item").text("path")
                    val old = if ("add" in type) "" else blob(repo, base, c.text("originalPath").ifBlank { path })
                    val new = if ("delete" in type) "" else blob(repo, tip, path)
                    val shownPath = path.removePrefix("/")
                    val body = if (old == null || new == null) "@@ -0,0 +0,0 @@ $shownPath (binary or too large to show)" else patch(shownPath, old, new)
                    "diff --git a/$shownPath b/$shownPath\n$body"
                }
            }.awaitAll()
        }
        val more = if (all.size > shown.size) "\n@@ -0,0 +0,0 @@ ${all.size - shown.size} more files are not shown" else ""
        return parts.joinToString("\n") + more
    }

    private suspend fun blob(repo: HostRepo, commit: String, path: String): String? = try {
        call(git(repo, "items", query = at(commit, "commit") + listOf("path" to path, "includeContent" to "true"))).text("content")
            .takeIf { it.length <= 200_000 && '\u0000' !in it }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    private fun patch(path: String, old: String, new: String): String {
        val d = LineDiff.compute(old, new)
        if (!d.changed) return "@@ -0,0 +0,0 @@ $path (no text changes)"
        val out = StringBuilder()
        val hunk = mutableListOf<com.gitplay.app.data.upload.DiffLine>()
        fun flush() {
            if (hunk.isEmpty()) return
            val before = hunk.filter { it.kind != DiffKind.ADD }
            val after = hunk.filter { it.kind != DiffKind.DEL }
            out.append("@@ -${before.firstOrNull()?.oldNo ?: 0},${before.size} +${after.firstOrNull()?.newNo ?: 0},${after.size} @@ $path\n")
            hunk.forEach { out.append(if (it.kind == DiffKind.ADD) '+' else if (it.kind == DiffKind.DEL) '-' else ' ').append(it.text).append('\n') }
            hunk.clear()
        }
        d.lines.forEach { if (it.kind == DiffKind.GAP) flush() else hunk += it }
        flush()
        return out.toString().trimEnd('\n')
    }

    // ----- Code review -----

    override suspend fun reviews(repo: HostRepo, number: String): List<HostReview> =
        call(git(repo, "pullRequests", number, "threads")).items().mapNotNull { t ->
            if (t.optBoolean("isDeleted")) return@mapNotNull null
            val comments = t.items("comments").filter { it.text("commentType") != "system" && !it.optBoolean("isDeleted") }
            if (comments.isEmpty()) return@mapNotNull null
            val context = t.optJSONObject("threadContext")
            val anchor = context?.let {
                val path = it.text("filePath").removePrefix("/")
                val right = it.optJSONObject("rightFileStart")?.optInt("line", 0) ?: 0
                val left = it.optJSONObject("leftFileStart")?.optInt("line", 0) ?: 0
                when {
                    path.isBlank() -> null
                    right > 0 -> HostAnchor(path, right)
                    left > 0 -> HostAnchor(path, left, true)
                    else -> null
                }
            }
            val status = t.text("status")
            HostReview(
                t.get("id").toString(), anchor, status.isNotBlank() && status != "unknown", status in setOf("fixed", "closed", "wontFix", "byDesign"),
                comments.map { HostReply(it.get("id").toString(), it.person("author"), it.text("content"), it.text("publishedDate").take(10)) },
            )
        }

    override suspend fun commentOnLine(repo: HostRepo, number: String, anchor: HostAnchor, text: String) {
        fun spot() = JSONObject().put("line", anchor.line).put("offset", 1)
        val side = if (anchor.old) "left" else "right"
        val context = JSONObject().put("filePath", "/" + anchor.path).put("${side}FileStart", spot()).put("${side}FileEnd", spot())
        val first = JSONObject().put("parentCommentId", 0).put("content", text).put("commentType", 1)
        call(git(repo, "pullRequests", number, "threads"), JSONObject().put("comments", JSONArray().put(first)).put("status", 1).put("threadContext", context))
    }

    override suspend fun reply(repo: HostRepo, number: String, thread: String, text: String) {
        call(git(repo, "pullRequests", number, "threads", thread, "comments"), JSONObject().put("content", text).put("parentCommentId", 1).put("commentType", 1))
    }

    override suspend fun setResolved(repo: HostRepo, number: String, thread: String, resolved: Boolean) {
        call(git(repo, "pullRequests", number, "threads", thread), JSONObject().put("status", if (resolved) "fixed" else "active"), "PATCH")
    }

    /** Branch policies (build validation, reviewers, comments) and statuses posted by other tools. */
    override suspend fun checks(repo: HostRepo, number: String): List<HostCheck> = coroutineScope {
        val pr = call(pullUrl(repo, number))
        val projectId = pr.optJSONObject("repository")?.optJSONObject("project")?.text("id").orEmpty()
        val policies = async {
            if (projectId.isBlank()) emptyList<HostCheck>() else runCatching {
                call(url(project(repo), "_apis", "policy", "evaluations", query = listOf("artifactId" to "vstfs:///CodeReview/CodeReviewId/$projectId/$number"), version = "7.1-preview.1")).items().mapNotNull {
                    val type = it.optJSONObject("configuration")?.optJSONObject("type")?.text("displayName").orEmpty()
                    val settings = it.optJSONObject("configuration")?.optJSONObject("settings")
                    val status = when (it.text("status")) {
                        "approved" -> "success"
                        "rejected", "broken" -> "failed"
                        "queued", "running" -> "running"
                        "notApplicable" -> null
                        else -> "pending"
                    }
                    status?.let { s -> HostCheck(settings?.text("displayName").orEmpty().ifBlank { type }, s, type) }
                }
            }.getOrDefault(emptyList())
        }
        val statuses = async {
            runCatching {
                call(git(repo, "pullRequests", number, "statuses")).items().map {
                    val ctx = it.optJSONObject("context")
                    val status = when (it.text("state")) {
                        "succeeded" -> "success"
                        "failed", "error" -> "failed"
                        "pending" -> "running"
                        else -> "skipped"
                    }
                    HostCheck(ctx?.text("name").orEmpty(), status, it.text("description"), it.optJSONObject("_links")?.optJSONObject("target")?.text("href").orEmpty())
                }
            }.getOrDefault(emptyList())
        }
        policies.await() + statuses.await()
    }

    override suspend fun approveQuick(repo: HostRepo, number: String) { vote(repo, number, 10) }

    override fun pullLink(repo: HostRepo, number: String) = "${webUrl(repo)}/pullrequest/$number"

    // ----- Pipelines (builds) -----

    override suspend fun pipelines(repo: HostRepo, ref: String) = call(
        url(project(repo), "_apis", "build", "builds", query = listOf(
            "repositoryId" to repo.id.substringAfter('/'), "repositoryType" to "TfsGit", "branchName" to "refs/heads/$ref",
            "queryOrder" to "queueTimeDescending", "\$top" to "30",
        ))
    ).items().map {
        val state = it.text("status")
        val status = when (state) {
            "inProgress", "cancelling" -> "running"
            "notStarted", "postponed" -> "pending"
            else -> it.text("result").ifBlank { state }.replace(Regex("([a-z])([A-Z])"), "\$1 \$2").lowercase()
        }
        HostRun(it.getString("id"), status, ref, it.text("queueTime").take(10), it.text("buildNumber"))
    }

    /** The pipelines that build this repository, as id to name. */
    suspend fun definitions(repo: HostRepo) = call(
        url(project(repo), "_apis", "build", "definitions", query = listOf("repositoryId" to repo.id.substringAfter('/'), "repositoryType" to "TfsGit", "\$top" to "50"))
    ).items().map { it.getString("id") to it.text("name") }

    suspend fun runBuild(repo: HostRepo, ref: String, definition: String) {
        val body = JSONObject().put("definition", JSONObject().put("id", definition.toInt())).put("sourceBranch", "refs/heads/$ref")
        call(url(project(repo), "_apis", "build", "builds"), body)
    }

    // ---------- Azure DevOps extras: build tasks and logs, retry, approvals, assigning, links ----------

    private suspend fun plainText(url: HttpUrl, max: Long): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Authorization", auth()).header("Accept", "text/plain").build()
        http.newCall(request).execute().use {
            require(it.code == 200) {
                if (it.code == 203 || it.code == 401 || it.code == 403) "Azure DevOps refused this. Check the token's scopes (Code, Work Items and Build, with write access) and expiry."
                else "Azure DevOps answered ${it.code}."
            }
            it.whole(max)
        }
    }

    /** The tasks of a build that wrote a log, shown with the same status pills as pipelines. The log id is the run id. */
    suspend fun steps(repo: HostRepo, build: String): List<HostRun> =
        call(url(project(repo), "_apis", "build", "builds", build, "timeline")).items("records")
            .filter { it.optJSONObject("log") != null }
            .sortedBy { it.optInt("order") }
            .map {
                val state = it.text("state")
                val status = when (state) {
                    "inProgress" -> "running"
                    "pending" -> "pending"
                    else -> it.text("result").ifBlank { state }.replace(Regex("([a-z])([A-Z])"), "\$1 \$2").lowercase()
                }
                HostRun(it.getJSONObject("log").getString("id"), status, it.text("type"), "", it.text("name"))
            }

    suspend fun stepLog(repo: HostRepo, build: String, log: String) =
        cleanLog(plainText(url(project(repo), "_apis", "build", "builds", build, "logs", log), 8_000_000L))

    /** Queues the same pipeline again on the same branch. */
    suspend fun rerunBuild(repo: HostRepo, id: String) {
        val build = call(url(project(repo), "_apis", "build", "builds", id))
        val body = JSONObject().put("definition", JSONObject().put("id", build.getJSONObject("definition").getInt("id"))).put("sourceBranch", build.text("sourceBranch"))
        call(url(project(repo), "_apis", "build", "builds"), body)
    }

    /** How many reviewers approved, with or without suggestions. */
    suspend fun approvedCount(repo: HostRepo, number: String) = call(pullUrl(repo, number)).items("reviewers").count { it.optInt("vote") >= 5 }

    suspend fun assignToMe(repo: HostRepo, number: String) {
        val name = call(url("_apis", "connectionData", version = "7.1-preview.1")).getJSONObject("authenticatedUser").text("providerDisplayName")
        require(name.isNotBlank()) { "Couldn't find your name on Azure DevOps." }
        patchItem(url(project(repo), "_apis", "wit", "workitems", number), JSONArray().put(patchOp("/fields/System.AssignedTo", name)), "PATCH")
    }

    // ---------- Tags, compare and search ----------

    private val noObject = "0".repeat(40)

    override suspend fun tags(repo: HostRepo) = call(git(repo, "refs", query = listOf("filter" to "tags/", "peelTags" to "true"))).items().map {
        HostTag(it.text("name").removePrefix("refs/tags/"), it.text("peeledObjectId").ifBlank { it.text("objectId") }, author = it.optJSONObject("creator")?.text("displayName").orEmpty())
    }.sortedByDescending { it.name }

    private suspend fun moveRef(repo: HostRepo, ref: String, old: String, new: String, failure: String) {
        val update = JSONObject().put("name", ref).put("oldObjectId", old).put("newObjectId", new)
        require(call(git(repo, "refs"), JSONArray().put(update)).items().all { it.optBoolean("success") }) { failure }
    }

    /** A message makes an annotated tag: its tag object is created first, then the tag points at it. */
    override suspend fun createTag(repo: HostRepo, name: String, ref: String, message: String) {
        val tip = head(repo, ref)
        val target = if (message.isBlank()) tip else call(git(repo, "annotatedtags"), JSONObject().put("name", name).put("message", message).put("taggedObject", JSONObject().put("objectId", tip))).getString("objectId")
        moveRef(repo, "refs/tags/$name", noObject, target, "Couldn't create that tag. It may already exist.")
    }

    override suspend fun deleteTag(repo: HostRepo, name: String) {
        val old = call(git(repo, "refs", query = listOf("filter" to "tags/$name"))).items().firstOrNull { it.text("name") == "refs/tags/$name" }?.text("objectId")
            ?: throw IllegalArgumentException("That tag no longer exists.")
        moveRef(repo, "refs/tags/$name", old, noObject, "Couldn't delete that tag.")
    }

    override suspend fun compare(repo: HostRepo, from: String, to: String): HostCompare {
        val d = call(git(repo, "diffs", "commits", query = listOf("baseVersion" to from, "baseVersionType" to "branch", "targetVersion" to to, "targetVersionType" to "branch", "\$top" to "100")))
        val changed = d.items("changes").filter { it.optJSONObject("item")?.text("gitObjectType") != "tree" }
        val commits = call(git(repo, "commits", query = listOf(
            "searchCriteria.itemVersion.version" to to, "searchCriteria.itemVersion.versionType" to "branch",
            "searchCriteria.compareVersion.version" to from, "searchCriteria.compareVersion.versionType" to "branch", "searchCriteria.\$top" to "50",
        ))).items().map(::commitOf)
        return HostCompare(commits, if (changed.isEmpty()) "" else changesDiff(repo, d.text("commonCommit"), head(repo, to), changed))
    }

    /** Needs the Code Search extension on the organization. Azure DevOps does not say which line matched, so the line is 0. */
    override suspend fun searchCode(repo: HostRepo, query: String, ref: String): List<HostHit> {
        val filters = JSONObject().put("Project", JSONArray().put(project(repo))).put("Repository", JSONArray().put(repo.path.substringAfter('/'))).put("Branch", JSONArray().put(ref))
        val body = JSONObject().put("searchText", query).put("\$top", 30).put("filters", filters)
        val address = "https://almsearch.dev.azure.com".toHttpUrl().newBuilder().addPathSegment(org).addPathSegment(project(repo))
            .addPathSegments("_apis/search/codesearchresults").addQueryParameter("api-version", "7.1").build()
        return call(address, body).items("results").map { HostHit(it.text("path").removePrefix("/"), 0, "") }
    }

    override suspend fun searchThreads(repo: HostRepo, changes: Boolean, query: String): List<HostThread> {
        if (changes) {
            val wanted = query.trim().removePrefix("#")
            return call(git(repo, "pullrequests", query = listOf("searchCriteria.status" to "all", "\$top" to "100"))).items().map(::pull)
                .filter { it.title.contains(query.trim(), ignoreCase = true) || it.number == wanted }.take(30)
        }
        val text = query.trim().replace("'", "''")
        return wiql("SELECT [System.Id] FROM WorkItems WHERE [System.TeamProject] = '${project(repo).replace("'", "''")}' AND [System.Title] CONTAINS '$text' ORDER BY [System.ChangedDate] DESC", 30)
    }

    // ---------- Tags, labels, assignee and reviewers ----------

    override fun labelsName(changes: Boolean): String? = if (changes) "Labels" else "Tags"
    override fun peopleName(changes: Boolean): String? = if (changes) "Reviewers" else "Assignee"
    override fun canAddLabels(changes: Boolean) = true
    override fun singlePerson(changes: Boolean) = !changes

    private fun identity(o: JSONObject) = HostPerson(o.text("id").ifBlank { o.text("uniqueName") }, o.text("displayName"), o.text("uniqueName"))

    override suspend fun meta(repo: HostRepo, changes: Boolean, number: String): HostMeta {
        if (changes) {
            val people = call(pullUrl(repo, number)).items("reviewers").map(::identity)
            val labels = call(git(repo, "pullRequests", number, "labels")).items().filter { it.optBoolean("active", true) }.map { HostLabel(it.text("name")) }
            return HostMeta(labels, people)
        }
        val fields = call(url(project(repo), "_apis", "wit", "workitems", number, query = listOf("fields" to "System.Tags,System.AssignedTo"))).optJSONObject("fields") ?: JSONObject()
        val tags = fields.text("System.Tags").split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val who = fields.optJSONObject("System.AssignedTo")?.let(::identity)
        return HostMeta(tags.map { HostLabel(it) }, listOfNotNull(who))
    }

    /** Tags already used in the project. Pull request labels are free text, so there is nothing to list. */
    override suspend fun labelOptions(repo: HostRepo, changes: Boolean): List<HostLabel> =
        if (changes) emptyList()
        else call(url(project(repo), "_apis", "wit", "tags", version = "7.1-preview.1")).items().map { HostLabel(it.text("name")) }

    /** People on the project's teams, as Azure DevOps has no single list of who can be assigned. */
    override suspend fun peopleOptions(repo: HostRepo, changes: Boolean): List<HostPerson> {
        val teams = call(url("_apis", "projects", project(repo), "teams", query = listOf("\$top" to "5"))).items()
        return coroutineScope {
            teams.map { team ->
                async {
                    runCatching {
                        call(url("_apis", "projects", project(repo), "teams", team.getString("id"), "members", query = listOf("\$top" to "200")))
                            .items().mapNotNull { it.optJSONObject("identity")?.let(::identity) }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    override suspend fun setLabels(repo: HostRepo, changes: Boolean, number: String, labels: List<String>) {
        if (!changes) {
            val op = if (labels.isEmpty()) JSONObject().put("op", "remove").put("path", "/fields/System.Tags")
            else patchOp("/fields/System.Tags", labels.joinToString("; "))
            patchItem(url(project(repo), "_apis", "wit", "workitems", number), JSONArray().put(op), "PATCH")
            return
        }
        val now = meta(repo, true, number).labels.map { it.name }
        labels.filter { it !in now }.forEach { call(git(repo, "pullRequests", number, "labels"), JSONObject().put("name", it)) }
        now.filter { it !in labels }.forEach { send(git(repo, "pullRequests", number, "labels", it), method = "DELETE") }
    }

    override suspend fun setPeople(repo: HostRepo, changes: Boolean, number: String, people: List<HostPerson>) {
        if (!changes) {
            val first = people.firstOrNull()
            val op = if (first == null) JSONObject().put("op", "remove").put("path", "/fields/System.AssignedTo")
            else patchOp("/fields/System.AssignedTo", first.handle.ifBlank { first.name })
            patchItem(url(project(repo), "_apis", "wit", "workitems", number), JSONArray().put(op), "PATCH")
            return
        }
        val now = meta(repo, true, number).people
        people.filter { p -> now.none { it.id == p.id } }.forEach { call(git(repo, "pullRequests", number, "reviewers", it.id), JSONObject().put("vote", 0), "PUT") }
        now.filter { n -> people.none { it.id == n.id } }.forEach { send(git(repo, "pullRequests", number, "reviewers", it.id), method = "DELETE") }
    }

    /** The web address of a repository, which is also its clone address. */
    fun webUrl(repo: HostRepo) = "https://dev.azure.com/$org/${repo.path.substringBefore('/')}/_git/${repo.path.substringAfter('/')}".replace(" ", "%20")

    suspend fun stopBuild(repo: HostRepo, id: String) { call(url(project(repo), "_apis", "build", "builds", id), JSONObject().put("status", "cancelling"), "PATCH") }
}
