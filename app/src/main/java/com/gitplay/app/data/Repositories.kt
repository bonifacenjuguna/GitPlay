package com.gitplay.app.data

import kotlinx.serialization.json.JsonElement
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.inspect.FileInspect
import com.gitplay.app.data.inspect.FileKind
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCodeItem
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhPermissions
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhCommitFull
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhContributor
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.data.model.GhInstallation
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhJob
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhRateLimit
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.model.IssueState
import com.gitplay.app.data.model.NewComment
import com.gitplay.app.data.model.NewIssue
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.gitplay.app.data.upload.RemoteBlob
import com.gitplay.app.data.upload.RemoteIndex
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.gitplay.app.data.model.GhCompare
import com.gitplay.app.data.model.GhFileWrite
import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.data.model.GhActor
import com.gitplay.app.data.model.GhOrgDetail
import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhOrgRole
import com.gitplay.app.data.model.GhTeam
import com.gitplay.app.data.model.GhMergeResult
import com.gitplay.app.data.model.GhTreeEntry
import com.gitplay.app.data.model.GhReview
import com.gitplay.app.data.model.GhWorkflow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import java.net.UnknownHostException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class AuthException(message: String) : Exception(message)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

suspend fun <T> safeCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

fun Throwable.toUserMessage(): String = when (this) {
    is AuthException -> message ?: "Sign-in failed."
    is HistoryException, is TrashConflict -> message.orEmpty()
    is UnknownHostException -> "$MSG_OFFLINE."
    is SocketTimeoutException -> "The request timed out. Try again."
    is HttpException -> httpMessage(this)
    is SerializationException -> "Unexpected response from GitHub."
    is SSLException -> "Couldn’t make a secure connection. Check your phone’s date and time, or try another network."
    is ConnectException -> "Couldn’t reach GitHub. Check your connection and try again."
    is IOException -> "Network error. Check your connection."
    is OutOfMemoryError -> "Not enough memory to finish that. Close other apps and try again."
    // Programming slips carry technical text nobody can act on.
    is NullPointerException, is ClassCastException, is IndexOutOfBoundsException, is NoSuchElementException,
    is NumberFormatException, is ArithmeticException, is UnsupportedOperationException ->
        "Something went wrong. Try again, and tell us in Feedback if it keeps happening."
    else -> message ?: "Something went wrong."
}

/** GitHub's own explanation of a failed request ("Validation Failed", "Protected branch…"), when it sent one. */
private fun errorDetail(e: HttpException): String? {
    val text = runCatching { e.response()?.errorBody()?.source()?.peek()?.readUtf8() }.getOrNull().orEmpty()
    if (text.isBlank()) return null
    return runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val top = root["message"]?.jsonPrimitive?.contentOrNull
        val inner = (root["errors"] as? JsonArray)?.mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull
                is JsonObject -> el["message"]?.jsonPrimitive?.contentOrNull
                else -> null
            }
        }?.firstOrNull()
        inner ?: top
    }.getOrNull()?.take(240)
}

/** The common ways a save collides with someone else's change, in words a person can act on. Null when it is something else. */
private fun writeConflict(detail: String?): String? {
    val d = detail?.lowercase() ?: return null
    return when {
        "does not match" in d || "is at" in d && "expected" in d ->
            "This file changed on GitHub after you opened it. Reload it, then make your change again."
        "not a fast forward" in d || "fast-forward" in d ->
            "The branch moved while you were working. Reload and try again."
        "reference already exists" in d -> "A branch with that name already exists. Choose another name."
        "protected branch" in d -> "That branch is protected, so you can’t commit to it directly. Use a new branch and a pull request."
        else -> null
    }
}

private fun httpMessage(e: HttpException): String {
    val detail = errorDetail(e)
    // A rate limit says how long to wait; check it first because 403 can also mean "no access".
    RateLimitWait.describe(e.code(), detail, { name -> e.response()?.raw()?.header(name) }, System.currentTimeMillis() / 1000)
        ?.let { return it }
    // An OAuth sign-in that lacks the permission GitHub names: say which one to approve.
    if (e.code() == 403 || e.code() == 404) {
        val raw = e.response()?.raw()
        val granted = OAuthScopes.parse(raw?.header("X-OAuth-Scopes"))
        val accepted = OAuthScopes.parse(raw?.header("X-Accepted-OAuth-Scopes")).orEmpty()
        if (granted != null) OAuthScopes.explain(granted, accepted)?.let { return it }
    }
    // 401/403/404: say whether it is repository access, a missing permission, or both (see AccessDiagnosis).
    if (e.code() == 401 || e.code() == 403 || e.code() == 404) {
        val raw = e.response()?.raw()
        val path = raw?.request?.url?.encodedPath.orEmpty()
        val denial = AccessDiagnosis.explain(e.code(), path, detail) { name -> raw?.header(name) }
        val integrationOnly = detail?.contains("not accessible by integration", ignoreCase = true) == true
        // With nothing more specific to say, keep the older wording below for "not accessible by integration".
        if (denial != null && !(denial.kind == DenialKind.NO_ACCESS && integrationOnly)) return denial.message
    }
    return when (e.code()) {
        401 -> "Your session expired. Sign in again."
        403 -> when {
            detail?.contains("not accessible by integration", ignoreCase = true) == true ->
                "GitPlay isn’t allowed to do that here. Check the GitHub App’s permissions, make sure it’s installed on this repository, then sign out and back in."
            detail?.contains("rate limit", ignoreCase = true) == true -> "GitHub rate limit reached. Try again in a few minutes."
            detail != null -> "Access denied: $detail"
            else -> "Access denied or rate limit reached."
        }
        404 -> "Not found, or GitPlay doesn’t have access to it."
        405 -> detail ?: "GitHub won’t allow that right now."
        409 -> writeConflict(detail) ?: detail ?: "Conflict. The file or branch changed on GitHub. Reload and try again."
        422 -> writeConflict(detail) ?: detail ?: "GitHub couldn’t process that request."
        408 -> "The request timed out. Try again."
        410 -> "This feature is disabled for the repository."
        451 -> "GitHub can’t show this for legal reasons."
        500, 502, 503, 504 -> "GitHub is having trouble right now. Try again in a moment."
        else -> "GitHub returned an error (${e.code()})."
    }
}

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "heif", "avif")
private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
private const val MAX_OPEN_BYTES = 40 * 1024 * 1024

/** The most runs one clean-up deletes; GitHub’s filtered lists stop at this many too. */
const val RUN_DELETE_LIMIT = 1000

class GitHubRepository(private val api: GitHubApi) {

    // ----- Account -----

    suspend fun user(): GhUser = api.getUser()

    suspend fun allRepos(): List<GhRepo> {
        val out = mutableListOf<GhRepo>()
        var page = 1
        while (page <= 10) {
            val batch = api.getRepos(perPage = 100, page = page)
            out += batch
            if (batch.size < 100) break
            page++
        }
        return out
    }

    /**
     * Your organizations. GitHub App sign-ins often get an empty answer from "user/orgs" without saying why, so this
     * also asks for your memberships and lists the organizations where GitPlay is installed, and merges them.
     * Fails only when every way of asking failed.
     */
    suspend fun orgs(): List<GhUser> = orgsWithRoles().map { (user, _) -> user }

    /** Same list as [orgs], with your role in each ("admin" or "member") where GitHub says it. Spaces use this. */
    suspend fun orgsWithRoles(): List<Pair<GhUser, String?>> {
        val found = LinkedHashMap<String, GhUser>()
        val roles = HashMap<String, String>()
        fun add(u: GhUser) { found.putIfAbsent(u.login.lowercase(), u) }
        val primary = runCatching { api.getOrgs() }
        primary.getOrNull()?.forEach(::add)
        val memberships = runCatching { api.getOrgMemberships() }
        memberships.getOrNull()?.filter { it.state == "active" }?.forEach {
            add(it.organization)
            roles[it.organization.login.lowercase()] = it.role
        }
        val installs = runCatching { api.getInstallations().installations }
        installs.getOrNull()?.mapNotNull { it.account }?.filter { it.type.equals("Organization", ignoreCase = true) }
            ?.forEach { add(GhUser(login = it.login, avatarUrl = it.avatarUrl, type = "Organization")) }
        if (found.isEmpty() && primary.isFailure && memberships.isFailure && installs.isFailure) {
            throw primary.exceptionOrNull() ?: IllegalStateException("Couldn’t load organizations.")
        }
        return found.values.map { it to roles[it.login.lowercase()] }
    }

    /**
     * Every repository of [org] you can see, newest push first, in pages of 100. Stops after ten pages (1,000 repositories).
     * Throws when GitHub refuses (no permission, or the app is not installed there): the caller keeps what it has.
     */
    suspend fun orgRepos(org: String): List<GhRepo> {
        require(validOrgLogin(org)) { "Not an organization login: $org" }
        val out = mutableListOf<GhRepo>()
        var page = 1
        while (page <= 10) {
            val batch = api.getOrgRepos(org, perPage = 100, page = page)
            out += batch
            if (batch.size < 100) break
            page++
        }
        return out
    }

    /** How many people are in [org], or null when GitHub won't say. */
    suspend fun orgMemberCount(org: String): Int? {
        if (!validOrgLogin(org)) return null
        val r = runCatching { api.getOrgMemberPage(org) }.getOrNull() ?: return null
        if (!r.isSuccessful) return null
        lastPageFromLink(r.headers()["Link"])?.let { return it }
        return r.body()?.size
    }

    /** Leaves [org]. GitHub refuses when you are its last owner and says so; that message is passed on. */
    suspend fun leaveOrg(org: String, me: String) = removeOrgMember(org, me)

    /**
     * The latest failed run of each of [repos], asked in parallel. A repository that refuses (no Actions permission,
     * Actions turned off) is skipped without a word and only counted.
     */
    suspend fun failedRunsFor(repos: List<GhRepo>): FailedRunsScan = kotlinx.coroutines.coroutineScope {
        val answers = repos.map { repo ->
            async {
                try {
                    val run = api.getFailedRuns(repo.owner.login, repo.name).runs.firstOrNull()
                    Triple(run?.let { FailedRun(repo, it) }, false, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    if (e.code() == 403 || e.code() == 404) Triple(null, true, false) else Triple(null, false, true)
                } catch (e: Exception) {
                    Triple(null, false, true)
                }
            }
        }.awaitAll()
        FailedRunsScan(
            runs = answers.mapNotNull { it.first },
            asked = answers.size,
            refused = answers.count { it.second },
            failed = answers.count { it.third },
        )
    }

    suspend fun installations(): List<GhInstallation> = api.getInstallations().installations

    suspend fun rateLimit(): GhRateLimit = api.getRateLimit()

    // ----- Stars & follows -----

    suspend fun starred(page: Int): List<GhRepo> = api.getStarred(page = page)

    suspend fun isStarred(owner: String, name: String): Boolean {
        val r = api.isStarred(owner, name)
        return when (r.code()) {
            204 -> true
            404 -> false
            else -> throw HttpException(r)
        }
    }

    suspend fun setStarred(owner: String, name: String, starred: Boolean) {
        val r = if (starred) api.star(owner, name) else api.unstar(owner, name)
        if (!r.isSuccessful) throw HttpException(r)
    }

    suspend fun isFollowing(login: String): Boolean {
        val r = api.isFollowing(login)
        return when (r.code()) {
            204 -> true
            404 -> false
            else -> throw HttpException(r)
        }
    }

    /** Whether [login] follows you. */
    suspend fun followsMe(login: String): Boolean {
        val me = myLogin() ?: return false
        return api.userFollows(login, me).code() == 204
    }

    /** Everyone you follow, lower case (up to 1,000). Null when there are more, so nobody is offered a wrong button. */
    suspend fun myFollowing(): Set<String>? {
        val me = myLogin() ?: return null
        val all = allPages(10) { api.getFollowing(me, perPage = 100, page = it) }
        return if (all.size >= 1000) null else all.mapTo(HashSet()) { it.login.lowercase() }
    }

    suspend fun setFollowing(login: String, follow: Boolean) {
        val r = if (follow) api.follow(login) else api.unfollow(login)
        if (!r.isSuccessful) throw HttpException(r)
    }

    // ----- Blocking (your own account, not an organization) -----

    /** Blocks [login] on GitHub itself. Needs the "user" permission. */
    suspend fun blockUser(login: String) {
        write { ensureOk(api.blockUser(login.trim().removePrefix("@"))) }
    }

    suspend fun unblockUser(login: String) {
        write { ensureOk(api.unblockUser(login.trim().removePrefix("@"))) }
    }

    /** Logins you have blocked on GitHub (first few pages is plenty). */
    suspend fun myBlockedLogins(): List<String> {
        val out = mutableListOf<String>()
        for (page in 1..5) {
            val chunk = api.myBlocks(page = page)
            out += chunk.map { it.login }
            if (chunk.size < 100) break
        }
        return out
    }

    // ----- People -----

    suspend fun userByLogin(login: String): GhUser = api.getUserByLogin(login)
    suspend fun userRepos(login: String, page: Int): List<GhRepo> = api.getUserRepos(login, page = page)
    suspend fun followers(login: String, page: Int): List<GhUser> = api.getFollowers(login, page = page)
    suspend fun following(login: String, page: Int): List<GhUser> = api.getFollowing(login, page = page)

    // ----- Repository -----

    private val repoCache = java.util.concurrent.ConcurrentHashMap<String, GhRepo>()
    private var cachedLogin: String? = null

    /** The signed-in user's login (remembered after the first lookup), or null when it can't be found. */
    suspend fun myLogin(): String? = cachedLogin
        ?: runCatching { user().login }.getOrNull()?.also { cachedLogin = it }

    /**
     * The repository, with the permissions it grants YOU. If GitHub leaves them out (some app tokens), your own
     * repositories are treated as fully yours and everyone else's as read-only.
     */
    suspend fun repo(owner: String, name: String): GhRepo {
        val fetched = api.getRepo(owner, name)
        val resolved = if (fetched.permissions == null && fetched.owner.login.equals(myLogin(), ignoreCase = true)) {
            fetched.copy(permissions = GhPermissions(admin = true, maintain = true, push = true, triage = true, pull = true))
        } else fetched
        repoCache["$owner/$name".lowercase()] = resolved
        return resolved
    }

    /** Whether you can change things in this repository (files, runs, releases). False while unknown or archived. */
    suspend fun canWrite(owner: String, name: String): Boolean {
        val known = repoCache["$owner/$name".lowercase()] ?: runCatching { repo(owner, name) }.getOrNull()
        return known != null && known.canWrite && !known.archived
    }

    suspend fun contents(owner: String, name: String, path: String, ref: String? = null): List<GhContent> {
        val list = try {
            if (path.isEmpty()) api.getRootContents(owner, name, ref)
            else api.getContents(owner, name, encodePath(path), ref)
        } catch (e: HttpException) {
            if (e.code() == 404 && path.isEmpty()) emptyList() else throw e // empty repository
        }
        return list.sortedWith(compareBy<GhContent> { it.type != "dir" }.thenBy { it.name.lowercase() })
    }

    suspend fun readme(owner: String, name: String, ref: String? = null): String? = try {
        withContext(Dispatchers.IO) { api.getReadme(owner, name, ref).use { it.string() } }
    } catch (e: HttpException) {
        if (e.code() == 404) null else throw e
    }

    suspend fun file(owner: String, name: String, path: String, ref: String? = null): FileResult = withContext(Dispatchers.IO) {
        val bytes = api.getRawFile(owner, name, encodePath(path), ref).use { body ->
            val length = body.contentLength()
            if (length > MAX_OPEN_BYTES) return@withContext FileResult(null, false, sizeBytes = length, tooLarge = true)
            body.bytes()
        }
        val size = bytes.size.toLong()
        if (size > MAX_OPEN_BYTES) return@withContext FileResult(null, false, sizeBytes = size, tooLarge = true)
        val fileName = path.substringAfterLast('/')
        if (FileInspect.extension(fileName) in IMAGE_EXTENSIONS && bytes.size <= MAX_IMAGE_BYTES) {
            return@withContext FileResult(null, false, image = bytes, sizeBytes = size)
        }
        val wide = FileInspect.utf16Text(bytes)
        if (wide == null && (FileInspect.kindOf(fileName, bytes) != FileKind.OTHER || FileInspect.isBinary(bytes))) {
            FileResult(null, false, sizeBytes = size, raw = bytes)
        } else {
            val text = wide ?: String(bytes, Charsets.UTF_8)
            if (text.length > MAX_CHARS) FileResult(text.take(MAX_CHARS), true, sizeBytes = size)
            else FileResult(text, false, sizeBytes = size)
        }
    }

    suspend fun branches(owner: String, name: String): List<GhBranch> = api.getBranches(owner, name)

    suspend fun languages(owner: String, name: String): Map<String, Long> = api.getLanguages(owner, name)

    suspend fun contributors(owner: String, name: String): List<GhContributor> = try {
        api.getContributors(owner, name)
    } catch (e: HttpException) {
        if (e.code() == 204 || e.code() == 403 || e.code() == 404) emptyList() else throw e
    }

    /** Every file path in the repository at [ref] (the default branch when null). */
    suspend fun filePaths(owner: String, name: String, ref: String?): List<String> =
        api.getTree(owner, name, ref ?: "HEAD").tree.filter { it.type == "blob" }.map { it.path }

    // ----- Commits -----

    suspend fun commits(owner: String, name: String, ref: String?, path: String?, page: Int): List<GhCommit> = try {
        api.getCommits(owner, name, ref, path, COMMITS_PAGE, page)
    } catch (e: HttpException) {
        if (e.code() == 409) emptyList() else throw e // empty repository
    }

    suspend fun commit(owner: String, name: String, sha: String): GhCommitFull = api.getCommit(owner, name, sha)

    // ----- Issues & pull requests -----

    suspend fun issue(owner: String, name: String, number: Int): GhIssue = api.getIssue(owner, name, number)
    suspend fun pull(owner: String, name: String, number: Int): GhPull = api.getPull(owner, name, number)
    suspend fun comments(owner: String, name: String, number: Int, page: Int): List<GhComment> =
        api.getComments(owner, name, number, page = page)

    suspend fun pullFiles(owner: String, name: String, number: Int, page: Int): List<GhFileChange> =
        api.getPullFiles(owner, name, number, page = page)

    suspend fun postComment(owner: String, name: String, number: Int, body: String): GhComment =
        api.postComment(owner, name, number, NewComment(body))

    suspend fun setIssueOpen(owner: String, name: String, number: Int, open: Boolean): GhIssue =
        api.setIssueState(owner, name, number, IssueState(if (open) "open" else "closed"))

    suspend fun createIssue(owner: String, name: String, title: String, body: String): GhIssue =
        api.createIssue(owner, name, NewIssue(title, body.ifBlank { null }))

    /** Issue / pull request search. Returns the items and GitHub's total match count. */
    suspend fun searchIssues(query: String, page: Int, perPage: Int = 30): Pair<List<GhIssue>, Int> {
        val r = api.searchIssues(query, perPage = perPage, page = page)
        return r.items to r.totalCount
    }

    // ----- Releases & Actions -----

    suspend fun releases(owner: String, name: String, page: Int): List<GhRelease> = api.getReleases(owner, name, page = page)

    suspend fun runs(owner: String, name: String, page: Int): Pair<List<GhRun>, Int> {
        val r = try {
            api.getRuns(owner, name, page = page)
        } catch (e: HttpException) {
            if (e.code() == 404) return emptyList<GhRun>() to 0 else throw e
        }
        return r.runs to r.totalCount
    }

    suspend fun run(owner: String, name: String, runId: Long, fresh: Boolean = false): GhRun =
        api.getRun(owner, name, runId, if (fresh) "no-cache" else null)

    suspend fun runJobs(owner: String, name: String, runId: Long, fresh: Boolean = false): List<GhJob> =
        api.getRunJobs(owner, name, runId, cacheControl = if (fresh) "no-cache" else null).jobs

    /** Newest runs of a repository, revalidated against the server (see [GitHubApi.pollRuns]). */
    suspend fun pollRuns(owner: String, name: String): List<GhRun> = try {
        api.pollRuns(owner, name).runs
    } catch (e: HttpException) {
        if (e.code() == 404) emptyList() else throw e
    }

    // ----- Search -----

    suspend fun searchRepos(query: String, sort: String?, page: Int): Pair<List<GhRepo>, Int> {
        val r = api.searchRepos(query, sort, page = page)
        return r.items to r.totalCount
    }

    suspend fun searchUsers(query: String, page: Int): Pair<List<GhUser>, Int> {
        val r = api.searchUsers(query, page = page)
        return r.items to r.totalCount
    }

    suspend fun searchCode(query: String, page: Int): Pair<List<GhCodeItem>, Int> {
        val r = api.searchCode(query, page = page)
        return r.items to r.totalCount
    }

    /** Called (off the main thread) after every successful write so cached reads can't show stale data. */
    var onWrite: (() -> Unit)? = null

    private val _writes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    /** Emits after every successful write, so open screens can refresh what they show. */
    val writes: SharedFlow<Unit> = _writes.asSharedFlow()

    private suspend fun <T> write(block: suspend () -> T): T {
        val result = block()
        withContext(Dispatchers.IO) { runCatching { onWrite?.invoke() } }
        _writes.tryEmit(Unit)
        return result
    }

    private fun ensureOk(r: retrofit2.Response<*>) {
        if (!r.isSuccessful) throw HttpException(r)
    }

    // =====================================================================
    // Writing
    // =====================================================================

    // ----- Profile -----

    suspend fun updateProfile(
        name: String, bio: String, company: String, location: String, blog: String, twitter: String,
    ): GhUser = write {
        api.updateProfile(
            buildJsonObject {
                put("name", name.trim())
                put("bio", bio.trim())
                put("company", company.trim())
                put("location", location.trim())
                put("blog", blog.trim())
                put("twitter_username", twitter.trim().removePrefix("@").ifBlank { null })
            }
        )
    }

    suspend fun socials(login: String): List<String> = api.socials(login).map { it.url }

    suspend fun setSocials(old: List<String>, new: List<String>) = write {
        fun body(urls: List<String>) = buildJsonObject { putJsonArray("account_urls") { urls.forEach { add(JsonPrimitive(it)) } } }
        val remove = old - new.toSet()
        val add = new - old.toSet()
        // Remove first: GitHub allows four links at most.
        if (remove.isNotEmpty()) ensureOk(api.removeSocials(body(remove)))
        if (add.isNotEmpty()) api.addSocials(body(add))
    }

    // ----- Organization management -----

    private suspend fun <T> allPages(maxPages: Int = 5, fetch: suspend (page: Int) -> List<T>): List<T> {
        val out = mutableListOf<T>()
        var page = 1
        while (page <= maxPages) {
            val batch = fetch(page)
            out += batch
            if (batch.size < 100) break
            page++
        }
        return out
    }

    suspend fun orgDetail(org: String): GhOrgDetail = api.orgDetail(org)

    /** Your role in [org], or null when GitHub won't say (for example a GitHub App sign-in). */
    suspend fun myOrgRole(org: String, me: String): GhOrgRole? = runCatching { api.orgRole(org, me) }.getOrNull()

    suspend fun orgMembers(org: String): List<GhUser> = allPages { api.orgMembers(org, "all", 100, it) }

    suspend fun orgOwners(org: String): List<GhUser> = allPages { api.orgMembers(org, "admin", 100, it) }

    suspend fun orgInvites(org: String): List<GhOrgInvite> = api.orgInvites(org)

    suspend fun outsideCollaborators(org: String): List<GhUser> = allPages { api.outsideCollaborators(org, 100, it) }

    suspend fun orgTeams(org: String): List<GhTeam> = allPages { api.orgTeams(org, 100, it) }

    suspend fun teamMembers(org: String, slug: String): List<GhUser> = allPages { api.teamMembers(org, slug, 100, it) }

    suspend fun orgBlocks(org: String): List<GhUser> = api.orgBlocks(org)

    suspend fun isPublicMember(org: String, me: String): Boolean = api.isPublicMember(org, me).code() == 204

    suspend fun updateOrgProfile(
        org: String, name: String, description: String, company: String, blog: String,
        location: String, email: String, twitter: String,
    ): GhOrgDetail = write {
        api.updateOrg(
            org,
            buildJsonObject {
                put("name", name.trim())
                put("description", description.trim())
                put("company", company.trim())
                put("blog", blog.trim())
                put("location", location.trim())
                put("email", email.trim())
                put("twitter_username", twitter.trim().removePrefix("@").ifBlank { null })
            },
        )
    }

    /** What members get by default on every repository, and whether they may create repositories. */
    suspend fun updateOrgPolicy(org: String, defaultPermission: String?, membersCanCreate: Boolean?): GhOrgDetail = write {
        api.updateOrg(
            org,
            buildJsonObject {
                if (defaultPermission != null) put("default_repository_permission", defaultPermission)
                if (membersCanCreate != null) put("members_can_create_repositories", membersCanCreate)
            },
        )
    }

    /** Invites a username (or an email address) to [org]. Returns what was invited. */
    suspend fun inviteToOrg(org: String, who: String, owner: Boolean): String = write {
        val target = who.trim().removePrefix("@")
        if (target.contains('@')) {
            api.inviteByEmail(org, buildJsonObject {
                put("email", target)
                put("role", if (owner) "admin" else "direct_member")
            })
        } else {
            api.setOrgRole(org, target, buildJsonObject { put("role", if (owner) "admin" else "member") })
        }
        target
    }

    suspend fun setOrgRole(org: String, login: String, owner: Boolean) {
        write { api.setOrgRole(org, login, buildJsonObject { put("role", if (owner) "admin" else "member") }) }
    }

    suspend fun removeOrgMember(org: String, login: String) {
        write { ensureOk(api.removeOrgMember(org, login)) }
    }

    suspend fun cancelOrgInvite(org: String, id: Long) {
        write { ensureOk(api.cancelOrgInvite(org, id)) }
    }

    suspend fun removeOutsideCollaborator(org: String, login: String) {
        write { ensureOk(api.removeOutsideCollaborator(org, login)) }
    }

    suspend fun createTeam(org: String, name: String, description: String, secret: Boolean): GhTeam = write {
        api.createTeam(
            org,
            buildJsonObject {
                put("name", name.trim())
                if (description.isNotBlank()) put("description", description.trim())
                put("privacy", if (secret) "secret" else "closed")
            },
        )
    }

    suspend fun deleteTeam(org: String, slug: String) {
        write { ensureOk(api.deleteTeam(org, slug)) }
    }

    suspend fun addTeamMember(org: String, slug: String, login: String) {
        write { ensureOk(api.addTeamMember(org, slug, login.trim().removePrefix("@"))) }
    }

    suspend fun removeTeamMember(org: String, slug: String, login: String) {
        write { ensureOk(api.removeTeamMember(org, slug, login)) }
    }

    suspend fun blockInOrg(org: String, login: String) {
        write { ensureOk(api.blockInOrg(org, login.trim().removePrefix("@"))) }
    }

    suspend fun unblockInOrg(org: String, login: String) {
        write { ensureOk(api.unblockInOrg(org, login)) }
    }

    suspend fun setPublicMembership(org: String, me: String, visible: Boolean) {
        write { ensureOk(if (visible) api.publicizeMembership(org, me) else api.concealMembership(org, me)) }
    }

    // ----- Repositories -----

    /** Creates a repository for the signed-in user, or for [org] when given. */
    suspend fun createRepo(
        org: String?,
        name: String,
        description: String,
        isPrivate: Boolean,
        addReadme: Boolean,
        gitignore: String?,
        license: String?,
    ): GhRepo = write {
        val body = buildJsonObject {
            put("name", name.trim())
            if (description.isNotBlank()) put("description", description.trim())
            put("private", isPrivate)
            put("auto_init", addReadme)
            if (!gitignore.isNullOrBlank()) put("gitignore_template", gitignore)
            if (!license.isNullOrBlank()) put("license_template", license)
        }
        if (org.isNullOrBlank()) api.createUserRepo(body) else api.createOrgRepo(org, body)
    }

    suspend fun updateRepo(
        owner: String,
        name: String,
        newName: String,
        description: String,
        homepage: String,
        isPrivate: Boolean,
        hasIssues: Boolean,
        hasWiki: Boolean,
        hasProjects: Boolean,
        defaultBranch: String,
        archived: Boolean,
    ): GhRepo = write {
        api.updateRepo(
            owner, name,
            buildJsonObject {
                put("name", newName.trim())
                put("description", description.trim())
                put("homepage", homepage.trim())
                put("private", isPrivate)
                put("has_issues", hasIssues)
                put("has_wiki", hasWiki)
                put("has_projects", hasProjects)
                put("default_branch", defaultBranch)
                put("archived", archived)
            },
        )
    }

    suspend fun setTopics(owner: String, name: String, topics: List<String>) = write {
        ensureOk(
            api.setTopics(
                owner, name,
                buildJsonObject { putJsonArray("names") { topics.forEach { add(JsonPrimitive(it)) } } },
            )
        )
    }

    suspend fun deleteRepo(owner: String, name: String) = write { ensureOk(api.deleteRepo(owner, name)) }

    suspend fun fork(owner: String, name: String): GhRepo = write { api.forkRepo(owner, name, buildJsonObject { }) }

    suspend fun isWatching(owner: String, name: String): Boolean {
        val r = api.getSubscription(owner, name)
        return when (r.code()) {
            200 -> true
            404 -> false
            else -> throw HttpException(r)
        }
    }

    suspend fun setWatching(owner: String, name: String, watching: Boolean) = write {
        if (watching) {
            ensureOk(api.subscribe(owner, name, buildJsonObject { put("subscribed", true); put("ignored", false) }))
        } else {
            ensureOk(api.unsubscribe(owner, name))
        }
    }

    // ----- Files -----

    /** Fresh metadata (never cached) including the blob sha required to update or delete a file. */
    suspend fun fileInfo(owner: String, name: String, path: String, ref: String?) =
        api.getFileInfo(owner, name, encodePath(path), ref, "no-cache")

    /** Creates a file, or updates it when [sha] (its current blob sha) is given. */
    suspend fun saveFile(
        owner: String, name: String, path: String, message: String,
        content: ByteArray, sha: String?, branch: String?,
    ): GhFileWrite = write {
        api.putFile(
            owner, name, encodePath(path),
            buildJsonObject {
                put("message", message)
                put("content", Base64.encodeToString(content, Base64.NO_WRAP))
                if (!sha.isNullOrBlank()) put("sha", sha)
                if (!branch.isNullOrBlank()) put("branch", branch)
            },
        )
    }

    suspend fun removeFile(
        owner: String, name: String, path: String, message: String, sha: String, branch: String?,
    ): GhFileWrite = write {
        api.deleteFile(
            owner, name, encodePath(path),
            buildJsonObject {
                put("message", message)
                put("sha", sha)
                if (!branch.isNullOrBlank()) put("branch", branch)
            },
        )
    }


    // ----- Many files in one commit (Git Data API) -----

    /**
     * What a branch holds right now: its head commit, tree and every file's content id. [empty] is true for a
     * repository without any commit yet. [truncated] means GitHub could not send the whole tree (huge repository).
     */
    class TreeSnapshot(
        val branch: String,
        val headSha: String,
        val treeSha: String,
        val index: RemoteIndex,
        val truncated: Boolean,
        val empty: Boolean,
    )

    class BlobUpload(
        val path: String,
        val sha: String,
        val mode: String,
        val size: Long,
        val read: suspend () -> ByteArray,
    )

    suspend fun treeSnapshot(owner: String, name: String, branch: String): TreeSnapshot {
        val head = try {
            api.getBranchRef(owner, name, encodePath(branch)).obj?.sha
        } catch (e: HttpException) {
            if (e.code() == 404 || e.code() == 409) null else throw e
        }
        if (head == null) {
            val emptyRepo = try {
                api.getRootContents(owner, name, null).isEmpty()
            } catch (e: HttpException) {
                if (e.code() == 404 || e.code() == 409) true else throw e
            }
            if (!emptyRepo) throw AuthException("Couldn’t find the branch “$branch”.")
            return TreeSnapshot(branch, "", "", RemoteIndex.Empty, truncated = false, empty = true)
        }
        val tree = api.getTree(owner, name, head)
        val blobs = HashMap<String, RemoteBlob>(tree.tree.size)
        val dirs = HashSet<String>()
        for (entry in tree.tree) {
            when (entry.type) {
                "blob" -> blobs[entry.path] = RemoteBlob(entry.sha, entry.mode)
                "tree" -> dirs += entry.path
            }
        }
        return TreeSnapshot(branch, head, tree.sha, RemoteIndex(blobs, dirs, complete = !tree.truncated), tree.truncated, empty = false)
    }

    private suspend fun <T> withRetry(attempts: Int = 3, block: suspend () -> T): T {
        var last: Throwable? = null
        for (attempt in 0 until attempts) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code() < 500 && e.code() != 429) throw e
                last = e
            } catch (e: IOException) {
                last = e
            }
            delay(700L * (attempt + 1))
        }
        throw last ?: IllegalStateException("Upload failed.")
    }

    /**
     * Commits [uploads] (new or changed files) and [deletes] as ONE commit on top of [base]. Nothing becomes visible
     * until the very last step moves the branch, so a failure half way leaves the repository untouched.
     * Returns the new commit's sha.
     */
    suspend fun commitSnapshot(
        owner: String,
        name: String,
        base: TreeSnapshot,
        createBranch: Boolean,
        newBranchName: String,
        message: String,
        uploads: List<BlobUpload>,
        deletes: List<String>,
        onUploaded: (done: Int) -> Unit,
        onCommitting: () -> Unit,
    ): String = write {
        var snapshot = base
        var pending = uploads
        var doneBefore = 0
        var targetBranch = base.branch
        if (snapshot.empty) {
            // A repository without commits can't use the Git Data API yet: the first file creates the initial commit.
            val first = pending.firstOrNull() ?: throw AuthException("There is nothing to commit.")
            saveFile(owner, name, first.path, message, first.read(), null, null)
            val branch = api.getRepo(owner, name).defaultBranch
            snapshot = treeSnapshot(owner, name, branch)
            targetBranch = branch
            pending = pending.drop(1)
            doneBefore = 1
            onUploaded(doneBefore)
            if (pending.isEmpty() && deletes.isEmpty()) return@write snapshot.headSha
        }

        val known = snapshot.index.blobShas
        val shaFor = java.util.concurrent.ConcurrentHashMap<String, String>()
        val toSend = ArrayList<BlobUpload>()
        for (u in pending) {
            if (u.sha in known) shaFor[u.path] = u.sha else toSend += u
        }
        val counter = AtomicInteger(doneBefore + (pending.size - toSend.size))
        if (counter.get() > 0) onUploaded(counter.get())

        // Small groups upload side by side; a group's total size is capped so a few big files never fill the phone's memory.
        var group = ArrayList<BlobUpload>()
        var groupBytes = 0L
        val groups = ArrayList<List<BlobUpload>>()
        for (u in toSend) {
            if (group.isNotEmpty() && (group.size >= 4 || groupBytes + u.size > 12L * 1024 * 1024)) {
                groups += group; group = ArrayList(); groupBytes = 0
            }
            group += u; groupBytes += u.size
        }
        if (group.isNotEmpty()) groups += group

        for (batch in groups) {
            coroutineScope {
                batch.map { u ->
                    async {
                        val bytes = u.read()
                        val created = withRetry {
                            api.createBlob(
                                owner, name,
                                buildJsonObject {
                                    put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                                    put("encoding", "base64")
                                },
                            )
                        }
                        shaFor[u.path] = created.sha.ifBlank { u.sha }
                        onUploaded(counter.incrementAndGet())
                    }
                }.awaitAll()
            }
        }

        onCommitting()
        val modes = pending.associate { it.path to it.mode }
        val tree = withRetry {
            api.createTree(
                owner, name,
                buildJsonObject {
                    put("base_tree", snapshot.treeSha)
                    putJsonArray("tree") {
                        for (u in pending) {
                            add(buildJsonObject {
                                put("path", u.path)
                                put("mode", modes[u.path] ?: "100644")
                                put("type", "blob")
                                put("sha", shaFor.getValue(u.path))
                            })
                        }
                        for (path in deletes) {
                            add(buildJsonObject {
                                put("path", path)
                                put("mode", "100644")
                                put("type", "blob")
                                put("sha", JsonNull)
                            })
                        }
                    }
                },
            )
        }
        val commit = withRetry {
            api.createCommit(
                owner, name,
                buildJsonObject {
                    put("message", message)
                    put("tree", tree.sha)
                    putJsonArray("parents") { add(JsonPrimitive(snapshot.headSha)) }
                },
            )
        }
        if (createBranch) {
            api.createRef(
                owner, name,
                buildJsonObject {
                    put("ref", "refs/heads/${newBranchName.trim()}")
                    put("sha", commit.sha)
                },
            )
        } else {
            try {
                api.updateRef(
                    owner, name, encodePath(targetBranch),
                    buildJsonObject {
                        put("sha", commit.sha)
                        put("force", false)
                    },
                )
            } catch (e: HttpException) {
                if (e.code() == 422 && errorDetail(e)?.contains("fast forward", ignoreCase = true) == true) {
                    throw AuthException("“$targetBranch” changed on GitHub while you were uploading, so nothing was committed. Check the changes again and retry.")
                }
                throw e
            }
        }
        commit.sha
    }

    /**
     * Renames or moves the folder [from] to [to] on [branch] as ONE commit: every file under it gets its new path
     * and keeps its content (no file is downloaded or uploaded). Nothing changes until the last step moves the
     * branch, so a failure half way leaves the repository untouched. Returns how many files moved.
     * With [newBranchName] the commit goes to a new branch created from [branch] instead.
     */
    suspend fun renameFolder(
        owner: String, name: String, branch: String, from: String, to: String,
        message: String, newBranchName: String?,
    ): Int = write {
        val oldPath = from.trim().trim('/')
        val newPath = to.trim().trim('/')
        val head = api.getBranchRef(owner, name, encodePath(branch)).obj?.sha
            ?: throw AuthException("Couldn’t find the branch “$branch”.")
        val tree = api.getTree(owner, name, head)
        if (tree.truncated) {
            throw AuthException("This repository is too large for GitPlay to rename a folder safely. Use GitHub on the web.")
        }
        val moves = when (val check = planFolderRename(tree.tree, oldPath, newPath)) {
            is FolderRenameCheck.Blocked -> throw AuthException(check.reason)
            is FolderRenameCheck.Ready -> check.moves
        }
        fun item(path: String, entry: GhTreeEntry, sha: String?) = buildJsonObject {
            put("path", path)
            put("mode", entry.mode)
            put("type", entry.type)
            if (sha == null) put("sha", JsonNull) else put("sha", sha)
        }
        val newTree = withRetry {
            api.createTree(
                owner, name,
                buildJsonObject {
                    put("base_tree", tree.sha)
                    putJsonArray("tree") {
                        for (entry in moves) {
                            add(item(entry.path, entry, null))
                            add(item(newPath + entry.path.removePrefix(oldPath), entry, entry.sha))
                        }
                    }
                },
            )
        }
        val commit = withRetry {
            api.createCommit(
                owner, name,
                buildJsonObject {
                    put("message", message)
                    put("tree", newTree.sha)
                    putJsonArray("parents") { add(JsonPrimitive(head)) }
                },
            )
        }
        if (newBranchName != null) {
            api.createRef(
                owner, name,
                buildJsonObject {
                    put("ref", "refs/heads/${newBranchName.trim()}")
                    put("sha", commit.sha)
                },
            )
        } else {
            try {
                api.updateRef(
                    owner, name, encodePath(branch),
                    buildJsonObject {
                        put("sha", commit.sha)
                        put("force", false)
                    },
                )
            } catch (e: HttpException) {
                if (e.code() == 422 && errorDetail(e)?.contains("fast forward", ignoreCase = true) == true) {
                    throw AuthException("“$branch” changed on GitHub while you were renaming, so nothing was committed. Try again.")
                }
                throw e
            }
        }
        moves.size
    }

    /** Contents of one folder at [ref], used to compare against huge repositories whose full tree GitHub won't send. */
    suspend fun folderListing(owner: String, name: String, path: String, ref: String): List<GhContent> =
        try {
            contents(owner, name, path, ref)
        } catch (e: HttpException) {
            if (e.code() == 404) emptyList() else throw e
        } catch (e: SerializationException) {
            emptyList() // the path is a file, not a folder
        }

    // ----- Raw Git objects (history editing, publishing local repositories) -----

    fun gitObjects(owner: String, repoName: String): GitObjects = object : GitObjects {
        private val name = repoName
        override suspend fun head(branch: String): String? = try {
            api.getBranchRef(owner, name, encodePath(branch)).obj?.sha
        } catch (e: HttpException) {
            if (e.code() == 404 || e.code() == 409) null else throw e
        }

        override suspend fun commit(sha: String): RawCommit {
            val o = api.getGitCommit(owner, name, sha)
            fun JsonElement?.text() = (this as? JsonPrimitive)?.content.orEmpty()
            val author = o["author"] as? JsonObject
            return RawCommit(
                sha = o["sha"].text(),
                message = o["message"].text(),
                tree = (o["tree"] as? JsonObject)?.get("sha").text(),
                parents = (o["parents"] as? JsonArray).orEmpty().map { (it as JsonObject)["sha"].text() },
                author = author?.let { Person(it["name"].text(), it["email"].text(), it["date"].text()) },
            )
        }

        override suspend fun tree(treeSha: String): Map<String, Entry> {
            val t = api.getTree(owner, name, treeSha)
            if (t.truncated) throw HistoryException("This repository is too large to rewrite from the phone.")
            return t.tree.filter { it.type != "tree" }.associate { it.path to Entry(it.sha, it.mode, it.type) }
        }

        override suspend fun createTree(baseTree: String?, changes: Map<String, Entry?>): String = write {
            api.createTree(owner, name, buildJsonObject {
                if (baseTree != null) put("base_tree", baseTree)
                putJsonArray("tree") {
                    for ((path, entry) in changes) add(buildJsonObject {
                        put("path", path)
                        put("mode", entry?.mode ?: "100644")
                        put("type", entry?.type ?: "blob")
                        if (entry == null) put("sha", JsonNull) else put("sha", entry.sha)
                    })
                }
            }).sha
        }

        override suspend fun createCommit(message: String, tree: String, parents: List<String>, author: Person?): String =
            api.createCommit(owner, name, buildJsonObject {
                put("message", message)
                put("tree", tree)
                putJsonArray("parents") { parents.forEach { add(JsonPrimitive(it)) } }
                if (author != null && author.name.isNotBlank() && author.email.isNotBlank()) {
                    put("author", buildJsonObject { put("name", author.name); put("email", author.email); put("date", author.date) })
                }
            }).sha

        override suspend fun createBlob(bytes: ByteArray): String = withRetry {
            api.createBlob(owner, name, buildJsonObject {
                put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                put("encoding", "base64")
            }).sha
        }

        override suspend fun createBranch(name: String, sha: String) {
            write { api.createRef(owner, repoName, buildJsonObject { put("ref", "refs/heads/$name"); put("sha", sha) }) }
        }

        override suspend fun moveBranch(name: String, sha: String, force: Boolean) {
            write { api.updateRef(owner, repoName, encodePath(name), buildJsonObject { put("sha", sha); put("force", force) }) }
        }

        override suspend fun merge(base: String, head: String, message: String) {
            write {
                ensureOk(api.mergeRefs(owner, repoName, buildJsonObject { put("base", base); put("head", head); put("commit_message", message) }))
            }
        }
    }

    // ----- Artifacts -----

    suspend fun runArtifacts(owner: String, name: String, runId: Long) = api.getRunArtifacts(owner, name, runId).artifacts
    suspend fun artifacts(owner: String, name: String) = api.getArtifacts(owner, name).artifacts

    // ----- Trash -----

    /** The exact bytes of a file, so a deleted one can be put back unchanged. */
    suspend fun rawBytes(owner: String, name: String, path: String, ref: String?): ByteArray =
        withContext(Dispatchers.IO) { api.getRawFile(owner, name, encodePath(path), ref).use { it.bytes() } }

    /** True when a different repository already answers to this name (GitHub redirects old names, so ids are compared). */
    suspend fun repoNameTaken(owner: String, name: String, ignoreId: Long = 0): Boolean = try {
        val found = api.getRepo(owner, name)
        found.id != ignoreId && found.name.equals(name, ignoreCase = true)
    } catch (e: HttpException) {
        if (e.code() == 404) false else throw e
    }

    private suspend fun patchRepo(owner: String, name: String, newName: String? = null, archived: Boolean? = null): GhRepo = write {
        api.updateRepo(owner, name, buildJsonObject {
            if (newName != null) put("name", newName)
            if (archived != null) put("archived", archived)
        })
    }

    /** "Deletes" a repository without losing anything: it is renamed out of the way and archived (read-only). */
    suspend fun trashRepo(owner: String, name: String) {
        val store = trash ?: throw AuthException("The trash isn’t available.")
        val current = api.getRepo(owner, name)
        val hidden = "trash-${System.currentTimeMillis() / 1000}-$name".take(100)
        val item = withContext(Dispatchers.IO) {
            store.add(TrashItem(kind = TrashKind.REPO, title = current.fullName, account = account(), owner = owner, repo = current.name, repoId = current.id, trashName = hidden, wasArchived = current.archived))
        }
        try {
            if (current.archived) patchRepo(owner, name, archived = false) // archived repositories can't be renamed
            patchRepo(owner, name, newName = hidden)
        } catch (e: Exception) {
            store.remove(item.id)
            if (current.archived) runCatching { patchRepo(owner, name, archived = true) }
            throw e
        }
        patchRepo(owner, hidden, archived = true)
    }

    suspend fun restoreRepo(item: TrashItem, newName: String) {
        if (repoNameTaken(item.owner, newName, item.repoId)) throw AuthException("“$newName” is taken. Choose another name.")
        check(api.getRepo(item.owner, item.trashName).id == item.repoId) { "The trashed repository is no longer there." }
        patchRepo(item.owner, item.trashName, archived = false)
        patchRepo(item.owner, item.trashName, newName = newName)
        if (item.wasArchived) patchRepo(item.owner, newName, archived = true)
    }

    /** Permanent. Only ever deletes the very repository that was trashed, still under its trash name. */
    suspend fun purgeRepo(item: TrashItem) {
        val found = try {
            api.getRepo(item.owner, item.trashName)
        } catch (e: HttpException) {
            if (e.code() == 404) return else throw e
        }
        if (found.id != item.repoId || found.name != item.trashName) return
        deleteRepo(item.owner, item.trashName)
    }

    /** Puts a deleted file back. [overwrite] allows replacing a file that now sits at [path]. */
    suspend fun restoreFile(item: TrashItem, bytes: ByteArray, path: String, overwrite: Boolean) {
        val existing = try {
            api.getFileInfo(item.owner, item.repo, encodePath(path), item.branch.ifBlank { null }, "no-cache")
        } catch (e: HttpException) {
            if (e.code() == 404) null else throw e
        }
        if (existing != null && !overwrite) throw TrashConflict("A file already exists at $path.")
        saveFile(item.owner, item.repo, path, "Restore $path", bytes, existing?.sha, item.branch.ifBlank { null })
    }

    suspend fun restoreBranch(item: TrashItem, branchName: String) {
        if (gitObjects(item.owner, item.repo).head(branchName) != null) throw TrashConflict("A branch called $branchName already exists.")
        gitObjects(item.owner, item.repo).createBranch(branchName, item.sha)
    }

    // ----- Replace, rename and duplicate a file -----

    /** Puts [bytes] in place of the file at [path], keeping its name. The old version goes to the trash. */
    suspend fun replaceFile(owner: String, name: String, path: String, ref: String?, bytes: ByteArray, message: String) {
        val info = fileInfo(owner, name, path, ref)
        val old = rawBytes(owner, name, path, ref)
        val kept = withContext(Dispatchers.IO) {
            trash?.add(
                TrashItem(kind = TrashKind.FILE, title = "$path in $owner/$name (before replacing)", account = account(), owner = owner, repo = name, branch = ref.orEmpty(), path = path),
                listOf(old),
            )
        }
        try {
            saveFile(owner, name, path, message.trim().ifBlank { "Replace $path" }, bytes, info.sha, ref)
        } catch (e: Exception) {
            kept?.let { trash?.remove(it.id) }
            throw e
        }
    }

    /** Renames, moves ([keep] false) or duplicates ([keep] true) a file in one commit, without downloading it. */
    suspend fun relocateFile(owner: String, name: String, path: String, ref: String?, newPath: String, keep: Boolean) {
        val target = newPath.trim().trim('/')
        if (target.isEmpty() || target.split('/').any { it.isEmpty() || it == "." || it == ".." || it.equals(".git", ignoreCase = true) }) {
            throw HistoryException("That isn’t a usable path.")
        }
        val git = gitObjects(owner, name)
        val branch = ref ?: repo(owner, name).defaultBranch
        val head = git.head(branch) ?: throw HistoryException("This works on a branch. Switch to one first.")
        val treeSha = git.commit(head).tree
        val tree = git.tree(treeSha)
        val entry = tree[path] ?: throw HistoryException("The file is no longer on $branch.")
        // A file can't sit where a file or a folder already is, or inside a file.
        val blocked = tree.keys.any { it == target || it.startsWith("$target/") || target.startsWith("$it/") }
        if (blocked) throw HistoryException("Something already exists at $target.")
        val changes = LinkedHashMap<String, Entry?>()
        changes[target] = entry
        if (!keep) changes[path] = null
        val message = if (keep) "Copy $path to $target" else "Rename $path to $target"
        val commit = git.createCommit(message, git.createTree(treeSha, changes), listOf(head), null)
        git.moveBranch(branch, commit, force = false)
    }

    // ----- Older versions and blame -----

    /** Commits the file as it was at [sha] on top of the branch. The current version goes to the trash first. */
    suspend fun restoreVersion(owner: String, name: String, path: String, ref: String?, sha: String) {
        val old = try {
            rawBytes(owner, name, path, sha)
        } catch (e: HttpException) {
            if (e.code() == 404) throw HistoryException("The file wasn’t at this path in that commit (it may have been renamed or deleted).") else throw e
        }
        if (old.contentEquals(rawBytes(owner, name, path, ref))) throw HistoryException("The file is already the same as that version.")
        replaceFile(owner, name, path, ref, old, "Restore $path to ${sha.take(7)}")
    }

    /** Who last changed each line. GitHub only offers this through GraphQL. */
    suspend fun blame(owner: String, name: String, ref: String?, path: String): List<BlameRange> {
        val query = "query(\$owner: String!, \$name: String!, \$ref: String!, \$path: String!) { " +
            "repository(owner: \$owner, name: \$name) { object(expression: \$ref) { ... on Commit { blame(path: \$path) { " +
            "ranges { startingLine endingLine commit { oid messageHeadline committedDate author { name user { login } } } } } } } } }"
        val res = api.graphql(buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject {
                put("owner", owner)
                put("name", name)
                put("ref", ref ?: "HEAD")
                put("path", path)
            })
        })
        return Blame.parse(res)
    }

    // ----- Tags -----

    /** Puts [tag] on [sha]. Returns null when done (or no tag was asked for), otherwise what to tell the person. */
    suspend fun tagAfterCommit(owner: String, name: String, tag: String, sha: String?): String? {
        val clean = tag.trim()
        if (clean.isEmpty() || sha.isNullOrBlank()) return null
        return try {
            write { api.createRef(owner, name, buildJsonObject { put("ref", "refs/tags/$clean"); put("sha", sha) }) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            "Committed, but the tag “$clean” couldn’t be created" + if (e.code() == 422) ": it already exists." else "."
        } catch (e: IOException) {
            "Committed, but the tag “$clean” couldn’t be created: the connection dropped."
        }
    }

    // ----- License -----

    /** Commits your own license text, replacing the current license file. */
    suspend fun setCustomLicense(owner: String, name: String, text: String, branch: String?) {
        require(text.isNotBlank()) { "The license text is empty." }
        val names = setOf("LICENSE", "LICENCE", "COPYING", "UNLICENSE")
        val root = try {
            api.getRootContents(owner, name, branch)
        } catch (e: HttpException) {
            if (e.code() == 404) emptyList() else throw e // a brand-new repository has no files yet
        }
        val existing = root
            .firstOrNull { it.type == "file" && it.name.uppercase().substringBefore('.') in names }
        saveFile(owner, name, existing?.path ?: "LICENSE", "Add custom license", text.toByteArray(), existing?.sha, branch)
    }

    /**
     * GitHub has no "set licence" call: a repository's licence is the LICENSE file in it. So this commits that file
     * from GitHub's template (replacing the existing one), or deletes it when [key] is null.
     */
    suspend fun changeLicense(owner: String, name: String, key: String?, branch: String, holder: String) {
        val names = setOf("LICENSE", "LICENCE", "COPYING", "UNLICENSE")
        val existing = api.getRootContents(owner, name, branch)
            .firstOrNull { it.type == "file" && it.name.uppercase().substringBefore('.') in names }
        if (key == null) {
            val file = existing ?: throw AuthException("This repository has no license file to remove.")
            removeFile(owner, name, file.path, "Remove license", file.sha, branch)
            return
        }
        val template = api.getLicenseTemplate(key)
        val year = java.time.Year.now().toString()
        val text = template.body
            .replace("[year]", year).replace("[yyyy]", year).replace("<year>", year)
            .replace("[fullname]", holder).replace("[name of copyright owner]", holder).replace("<name of author>", holder)
        saveFile(owner, name, existing?.path ?: "LICENSE", "Change license to ${template.name}", text.toByteArray(), existing?.sha, branch)
    }

    // ----- Branches -----

    suspend fun createBranch(owner: String, name: String, newBranch: String, from: String) = write {
        val sha = api.getBranchRef(owner, name, encodePath(from)).obj?.sha
            ?: throw AuthException("Couldn’t find the branch “$from”.")
        api.createRef(
            owner, name,
            buildJsonObject {
                put("ref", "refs/heads/${newBranch.trim()}")
                put("sha", sha)
            },
        )
    }

    suspend fun branchExists(owner: String, name: String, branch: String): Boolean = try {
        api.getBranchRef(owner, name, encodePath(branch))
        true
    } catch (e: HttpException) {
        if (e.code() == 404) false else throw e
    }

    /** Brings back a deleted branch at the commit [sha]. */
    suspend fun restoreBranch(owner: String, name: String, branch: String, sha: String) = write {
        api.createRef(
            owner, name,
            buildJsonObject {
                put("ref", "refs/heads/$branch")
                put("sha", sha)
            },
        )
    }

    // ----- Contributing to someone else's repository -----

    private val startBranches = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The branch a repository screen should open on, once. */
    fun takeStartBranch(owner: String, name: String): String? = startBranches.remove("$owner/$name".lowercase())

    /**
     * Forks the repository (or reuses your fork) and makes [branch] in the fork from the latest upstream commit.
     * Returns the fork, which opens on that branch.
     */
    suspend fun prepareFork(owner: String, name: String, branch: String): GhRepo {
        val upstream = api.getRepo(owner, name)
        val sha = api.getBranchRef(owner, name, encodePath(upstream.defaultBranch)).obj?.sha
            ?: throw AuthException("Couldn’t find the branch “${upstream.defaultBranch}”.")
        val fork = fork(owner, name)
        var attempt = 0
        while (true) {
            try {
                restoreBranch(fork.owner.login, fork.name, branch.trim(), sha)
                break
            } catch (e: HttpException) {
                if (errorDetail(e)?.contains("already exists", ignoreCase = true) == true) {
                    throw AuthException("Your fork already has a branch named “${branch.trim()}”. Choose another name.")
                }
                // A new fork takes a few seconds before it accepts branches.
                if (e.code() !in listOf(404, 409, 422) || ++attempt >= 15) throw e
                kotlinx.coroutines.delay(2000)
            }
        }
        startBranches["${fork.owner.login}/${fork.name}".lowercase()] = branch.trim()
        return fork
    }

    /** Where deleted things are remembered; set by the app container. */
    var trash: TrashStore? = null
    var account: () -> String? = { null }

    suspend fun deleteBranch(owner: String, name: String, branch: String) {
        val sha = api.getBranchRef(owner, name, encodePath(branch)).obj?.sha
        val kept = if (sha == null) null else withContext(Dispatchers.IO) {
            trash?.add(TrashItem(kind = TrashKind.BRANCH, title = "$branch in $owner/$name", account = account(), owner = owner, repo = name, branch = branch, sha = sha))
        }
        try {
            write { ensureOk(api.deleteBranch(owner, name, encodePath(branch))) }
        } catch (e: Exception) {
            kept?.let { trash?.remove(it.id) }
            throw e
        }
    }

    suspend fun compare(owner: String, name: String, base: String, head: String): GhCompare =
        api.compare(owner, name, "${encodePath(base)}...${encodePath(head)}")

    // ----- Issues & comments -----

    suspend fun updateIssue(
        owner: String, name: String, number: Int,
        title: String, body: String, labels: List<String>, assignees: List<String>,
    ): GhIssue = write {
        api.updateIssue(
            owner, name, number,
            buildJsonObject {
                put("title", title.trim())
                put("body", body)
                putJsonArray("labels") { labels.forEach { add(JsonPrimitive(it)) } }
                putJsonArray("assignees") { assignees.forEach { add(JsonPrimitive(it)) } }
            },
        )
    }

    suspend fun closeIssue(owner: String, name: String, number: Int, notPlanned: Boolean): GhIssue = write {
        api.updateIssue(
            owner, name, number,
            buildJsonObject {
                put("state", "closed")
                put("state_reason", if (notPlanned) "not_planned" else "completed")
            },
        )
    }

    suspend fun editComment(owner: String, name: String, id: Long, body: String): GhComment =
        write { api.editComment(owner, name, id, buildJsonObject { put("body", body) }) }

    suspend fun deleteComment(owner: String, name: String, id: Long) =
        write { ensureOk(api.deleteComment(owner, name, id)) }

    suspend fun labels(owner: String, name: String): List<GhLabel> = api.getLabels(owner, name)

    suspend fun assignableUsers(owner: String, name: String): List<GhActor> = api.getAssignees(owner, name)

    /**
     * Adds [content] (+1, heart, …) to an issue ([target] = "12") or a comment ([target] = "comments/99").
     * If you already reacted this way, the reaction is removed. Returns true when it is now added.
     */
    suspend fun toggleReaction(owner: String, name: String, target: String, content: String, me: String): Boolean {
        val r = api.addReaction(owner, name, target, buildJsonObject { put("content", content) })
        if (r.code() == 201) return true
        if (r.code() != 200) throw HttpException(r)
        // 200: it already existed, which means it was ours. Take it back.
        val mine = api.getReactions(owner, name, target, content).firstOrNull { it.user?.login.equals(me, ignoreCase = true) }
        if (mine != null) ensureOk(api.deleteReaction(owner, name, target, mine.id))
        return false
    }

    // ----- Pull requests -----

    suspend fun createPull(
        owner: String, name: String, title: String, body: String, head: String, base: String, draft: Boolean,
    ): GhPull = write {
        api.createPull(
            owner, name,
            buildJsonObject {
                put("title", title.trim())
                if (body.isNotBlank()) put("body", body)
                put("head", head)
                put("base", base)
                put("draft", draft)
            },
        )
    }

    /** [method] is "merge", "squash" or "rebase". */
    suspend fun mergePull(
        owner: String, name: String, number: Int, method: String, title: String?, message: String?,
    ): GhMergeResult = write {
        api.mergePull(
            owner, name, number,
            buildJsonObject {
                put("merge_method", method)
                if (!title.isNullOrBlank()) put("commit_title", title)
                if (!message.isNullOrBlank()) put("commit_message", message)
            },
        )
    }

    suspend fun updatePullBranch(owner: String, name: String, number: Int) =
        write { ensureOk(api.updatePullBranch(owner, name, number)) }

    /**
     * Marks a pull request ready for review ([draft] false) or turns it back into a draft ([draft] true).
     * GitHub only offers this through GraphQL, so it takes the pull request's node id.
     * Returns the draft state GitHub ended up with.
     */
    suspend fun setPullDraft(nodeId: String, draft: Boolean): Boolean = write {
        val field = if (draft) "convertPullRequestToDraft" else "markPullRequestReadyForReview"
        val query = "mutation(\$id: ID!) { $field(input: {pullRequestId: \$id}) { pullRequest { isDraft } } }"
        val res = api.graphql(buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("id", nodeId) })
        })
        val message = (res["errors"] as? JsonArray)?.firstNotNullOfOrNull {
            (it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
        }
        val state = ((res["data"] as? JsonObject)?.get(field) as? JsonObject)
            ?.get("pullRequest")?.let { it as? JsonObject }
            ?.get("isDraft")?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
        when {
            state != null -> state
            // Someone else already did it from another device: the state is what the person wanted.
            message?.contains("not a draft", ignoreCase = true) == true -> false
            message?.contains("already a draft", ignoreCase = true) == true || message?.contains("is a draft", ignoreCase = true) == true -> true
            message?.contains("not accessible", ignoreCase = true) == true ||
                message?.contains("permission", ignoreCase = true) == true ||
                message?.contains("forbidden", ignoreCase = true) == true ->
                throw AuthException("Only the author or someone with write access can change this. Your sign-in may also be missing the permission.")
            else -> throw AuthException(message ?: "GitHub didn’t change the pull request.")
        }
    }

    /**
     * Opens a new pull request that undoes a merged one (GitHub has no "unmerge"). GraphQL only.
     * Returns the new pull request's number.
     */
    suspend fun revertPull(nodeId: String): Int = write {
        val query = "mutation(\$id: ID!) { revertPullRequest(input: {pullRequestId: \$id}) { revertPullRequest { number } } }"
        val res = api.graphql(buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { put("id", nodeId) })
        })
        val number = ((res["data"] as? JsonObject)?.get("revertPullRequest") as? JsonObject)
            ?.get("revertPullRequest")?.let { it as? JsonObject }
            ?.get("number")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        number ?: throw AuthException(
            (res["errors"] as? JsonArray)?.firstNotNullOfOrNull {
                (it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            } ?: "GitHub couldn’t revert this pull request. It may conflict with later changes.",
        )
    }

    suspend fun reviews(owner: String, name: String, number: Int): List<GhReview> = api.getReviews(owner, name, number)

    /** [event] is APPROVE, REQUEST_CHANGES or COMMENT. */
    suspend fun submitReview(owner: String, name: String, number: Int, event: String, body: String): GhReview = write {
        api.submitReview(
            owner, name, number,
            buildJsonObject {
                put("event", event)
                if (body.isNotBlank()) put("body", body)
            },
        )
    }

    // ----- Actions -----

    suspend fun rerunRun(owner: String, name: String, runId: Long, failedOnly: Boolean) = write {
        ensureOk(if (failedOnly) api.rerunFailedJobs(owner, name, runId) else api.rerunRun(owner, name, runId))
    }

    suspend fun cancelRun(owner: String, name: String, runId: Long) = write { ensureOk(api.cancelRun(owner, name, runId)) }

    private val _deletedRuns = MutableSharedFlow<Long>(extraBufferCapacity = RUN_DELETE_LIMIT)

    /** Ids of runs deleted from this app, so open lists can drop them. */
    val deletedRuns: SharedFlow<Long> = _deletedRuns.asSharedFlow()

    /** Ids of the runs that ended as [status], newest first, at most [RUN_DELETE_LIMIT]. */
    suspend fun runIdsWithStatus(owner: String, name: String, status: String): List<Long> {
        val ids = LinkedHashSet<Long>()
        var page = 1
        while (ids.size < RUN_DELETE_LIMIT) {
            val runs = api.getRunsWithStatus(owner, name, status, page++).runs
            runs.forEach { ids.add(it.id) }
            if (runs.size < 100) break
        }
        return ids.take(RUN_DELETE_LIMIT)
    }

    /** Deletes one run with its logs and artifacts. A run that is already gone counts as deleted. */
    suspend fun deleteRun(owner: String, name: String, runId: Long) {
        val response = api.deleteRun(owner, name, runId)
        if (response.code() != 404) ensureOk(response)
        _deletedRuns.tryEmit(runId)
    }

    /** Call once after a delete or a batch of deletes, so cached lists aren't served again. */
    suspend fun runsDeleted() = write { }

    suspend fun workflows(owner: String, name: String): List<GhWorkflow> =
        api.getWorkflows(owner, name).workflows.filter { it.state == "active" }

    suspend fun dispatchWorkflow(owner: String, name: String, workflowId: Long, ref: String) = write {
        ensureOk(api.dispatchWorkflow(owner, name, workflowId, buildJsonObject { put("ref", ref) }))
    }

    // ----- Releases -----

    suspend fun createRelease(
        owner: String, name: String, tag: String, target: String?, title: String, notes: String,
        draft: Boolean, prerelease: Boolean, generateNotes: Boolean,
    ): GhRelease = write {
        api.createRelease(
            owner, name,
            buildJsonObject {
                put("tag_name", tag.trim())
                if (!target.isNullOrBlank()) put("target_commitish", target)
                if (title.isNotBlank()) put("name", title.trim())
                if (notes.isNotBlank()) put("body", notes)
                put("draft", draft)
                put("prerelease", prerelease)
                put("generate_release_notes", generateNotes)
            },
        )
    }

    suspend fun deleteRelease(owner: String, name: String, id: Long) = write { ensureOk(api.deleteRelease(owner, name, id)) }

    suspend fun releaseAssets(owner: String, name: String, releaseId: Long): List<com.gitplay.app.data.model.GhAsset> {
        val all = mutableListOf<com.gitplay.app.data.model.GhAsset>()
        var page = 1
        do {
            val batch = api.getReleaseAssets(owner, name, releaseId, page = page++)
            all += batch
        } while (batch.size == 100)
        return all
    }

    suspend fun deleteReleaseAsset(owner: String, name: String, assetId: Long) =
        write { ensureOk(api.deleteReleaseAsset(owner, name, assetId)) }

    /** Uploads bypass Retrofit, so this tells open screens (and the cache) that something changed. */
    suspend fun assetsChanged() = write { }

    suspend fun latestReleaseId(owner: String, name: String): Long = api.getLatestRelease(owner, name).id

    suspend fun updateRelease(owner: String, name: String, id: Long, changes: kotlinx.serialization.json.JsonObject): GhRelease =
        write { api.updateRelease(owner, name, id, changes) }

    suspend fun deleteTag(owner: String, name: String, tag: String) = write { ensureOk(api.deleteTag(owner, name, encodePath(tag))) }

    // ----- Gists -----

    suspend fun gists(page: Int): List<GhGist> = api.getGists(page = page)

    suspend fun gist(id: String): GhGist = api.getGist(id)

    suspend fun createGist(description: String, isPublic: Boolean, files: Map<String, String>): GhGist = write {
        api.createGist(
            buildJsonObject {
                put("description", description.trim())
                put("public", isPublic)
                putJsonObject("files") {
                    files.forEach { (fileName, content) -> putJsonObject(fileName) { put("content", content) } }
                }
            }
        )
    }

    /** [edits]: file name → new content, or null to delete that file. */
    suspend fun updateGist(id: String, description: String, edits: Map<String, String?>): GhGist = write {
        api.updateGist(
            id,
            buildJsonObject {
                put("description", description.trim())
                putJsonObject("files") {
                    edits.forEach { (fileName, content) ->
                        if (content == null) put(fileName, JsonNull) else putJsonObject(fileName) { put("content", content) }
                    }
                }
            },
        )
    }

    suspend fun deleteGist(id: String) {
        val g = api.getGist(id)
        val files = g.files.values.filter { it.content != null }
        val kept = withContext(Dispatchers.IO) {
            trash?.add(
                TrashItem(kind = TrashKind.GIST, title = g.title, account = account(), description = g.description.orEmpty(), isPublic = g.isPublic, names = files.map { it.filename }),
                files.map { it.content.orEmpty().toByteArray() },
            )
        }
        try {
            write { ensureOk(api.deleteGist(id)) }
        } catch (e: Exception) {
            kept?.let { trash?.remove(it.id) }
            throw e
        }
    }

    private fun encodePath(path: String) = path.split('/').joinToString("/") { Uri.encode(it) }

    private companion object {
        const val MAX_CHARS = 100_000
        const val COMMITS_PAGE = 30
    }
}

class AuthRepository(
    private val api: GitHubOAuthApi,
    private val tokenStore: TokenStore,
    context: Context,
) {
    private val pending = context.applicationContext.getSharedPreferences("gitplay_login", Context.MODE_PRIVATE)
    private val _webLoginError = MutableStateFlow<String?>(null)
    val webLoginError: StateFlow<String?> = _webLoginError.asStateFlow()

    fun clearWebLoginError() {
        _webLoginError.value = null
    }

    /**
     * Browser sign-in. Creates a one-time key, remembers it, and returns the URL to open.
     * The server encrypts the token with this key, so the gitplay:// link never carries it in the clear.
     */
    fun beginWebLogin(login: String? = null): String {
        if (BuildConfig.GITHUB_CLIENT_ID.isBlank()) {
            throw AuthException("GitHub client ID is missing. Add GITHUB_CLIENT_ID to local.properties.")
        }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encoded = b64url(key)
        pending.edit().putString(KEY_PENDING, encoded).putLong(KEY_PENDING_AT, System.currentTimeMillis()).apply()
        val hint = login?.takeIf { it.matches(Regex("[A-Za-z0-9-]{1,39}")) }?.let { "&l=$it" }.orEmpty()
        return "$WEB_BASE_URL/api/auth/start?k=$encoded$hint"
    }

    /** [url] is the page to open. [cleared] is false when GitHub's earlier consent could not be cleared, so [url] is GitHub's own revoke page instead. */
    class ScopeUpgrade(val url: String, val cleared: Boolean)

    /**
     * Approving new permissions. GitHub never shows its permission page to someone who already authorized the app
     * (it just redirects straight back), so new scopes were silently never granted. The server therefore clears
     * the remembered consent first; the sign-in that follows shows the full permission page again.
     * If that can't be confirmed (204 from the server), sign-in would be skipped by GitHub again, so the person is sent
     * to GitHub's own page for GitPlay to press Revoke, which always works.
     */
    suspend fun beginScopeUpgrade(): ScopeUpgrade {
        val current = tokenStore.get()
        var clientId = BuildConfig.GITHUB_CLIENT_ID
        var cleared = current.isNullOrBlank() // nothing to clear when nobody is signed in
        if (!current.isNullOrBlank()) {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    val req = okhttp3.Request.Builder()
                        .url("$WEB_BASE_URL/api/auth/reset")
                        .header("Authorization", "Bearer $current")
                        .post(ByteArray(0).toRequestBody(null))
                        .build()
                    resetClient.newCall(req).execute().use { res ->
                        cleared = res.code == 204
                        if (!cleared) {
                            // The server's own client ID, so the revoke page is the one for the app that issued the grant.
                            Regex("\"clientId\"\\s*:\\s*\"([A-Za-z0-9._-]+)\"").find(res.body?.string().orEmpty())?.groupValues?.get(1)?.let { clientId = it }
                        }
                    }
                }
            }
        }
        return if (cleared) ScopeUpgrade(beginWebLogin(tokenStore.activeLogin.value), true)
        else ScopeUpgrade("https://github.com/settings/connections/applications/$clientId", false)
    }

    private val resetClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** Called with the `d` value from gitplay://auth?d=... ; saves the token or reports an error. */
    fun finishWebLogin(payload: String?) {
        val encodedKey = pending.getString(KEY_PENDING, null)
        val startedAt = pending.getLong(KEY_PENDING_AT, 0L)
        pending.edit().clear().apply() // single use
        try {
            if (payload.isNullOrBlank() || encodedKey == null) throw AuthException("No sign-in in progress. Try again.")
            if (System.currentTimeMillis() - startedAt > LOGIN_TTL_MS) throw AuthException("Sign-in expired. Try again.")
            val raw = Base64.decode(payload, B64_FLAGS)
            if (raw.size < 12 + 16 + 1) throw AuthException("Sign-in failed. Try again.")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(Base64.decode(encodedKey, B64_FLAGS), "AES"), GCMParameterSpec(128, raw, 0, 12))
            }
            val token = String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
            if (token.isBlank()) throw AuthException("Sign-in failed. Try again.")
            tokenStore.save(token)
        } catch (e: AuthException) {
            _webLoginError.value = e.message
        } catch (_: Exception) {
            _webLoginError.value = "Sign-in failed. Try again."
        }
    }

    private fun b64url(bytes: ByteArray) = Base64.encodeToString(bytes, B64_FLAGS)


    suspend fun start(): DeviceCodeResponse {
        if (BuildConfig.GITHUB_CLIENT_ID.isBlank()) {
            throw AuthException("GitHub client ID is missing. Add GITHUB_CLIENT_ID to local.properties.")
        }
        return try {
            api.requestDeviceCode(BuildConfig.GITHUB_CLIENT_ID, requestedScopes())
        } catch (e: HttpException) {
            val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty().take(300)
            throw AuthException("GitHub returned ${e.code()}: $body")
        }
    }

    suspend fun awaitToken(code: DeviceCodeResponse) {
        var interval = code.interval.coerceAtLeast(5)
        val deadline = SystemClock.elapsedRealtime() + code.expiresIn * 1000L
        while (SystemClock.elapsedRealtime() < deadline) {
            delay(interval * 1000L)
            val response = try {
                api.pollToken(BuildConfig.GITHUB_CLIENT_ID, code.deviceCode)
            } catch (_: IOException) {
                continue // transient network failure; keep polling
            }
            val token = response.accessToken
            when {
                token != null -> {
                    tokenStore.save(token)
                    return
                }
                response.error == "authorization_pending" -> Unit
                response.error == "slow_down" -> interval = response.interval ?: (interval + 5)
                response.error == "access_denied" -> throw AuthException("Authorization was denied.")
                response.error == "expired_token" -> throw AuthException("The code expired. Try again.")
                else -> throw AuthException(response.errorDescription ?: "Sign-in failed.")
            }
        }
        throw AuthException("The code expired. Try again.")
    }
}

/**
 * Scopes asked for in the code (device-flow) sign-in. GitPlay's Projects screen cannot work without "project",
 * so it is always included, even when GITHUB_SCOPES in local.properties is a shorter list. Managing
 * organizations (members, invitations, settings) needs "admin:org", so that is always included too. Following,
 * editing your profile and blocking people on GitHub need "user", so that is always included as well.
 */
internal fun requestedScopes(): String =
    (BuildConfig.GITHUB_SCOPES.split(Regex("[\\s,]+")).filter { it.isNotBlank() } + "project" + "user" + "write:org" + "admin:org").distinct().joinToString(" ")

internal const val WEB_BASE_URL = "https://gitplay-mobile.vercel.app"
private const val KEY_PENDING = "k"
private const val KEY_PENDING_AT = "t"
private const val LOGIN_TTL_MS = 10 * 60 * 1000L
private const val B64_FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
