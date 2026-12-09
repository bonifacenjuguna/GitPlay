package com.gitplay.app.data

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhPullFile
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class AuthException(message: String) : Exception(message)

/** One page of a paged list. [hasMore] is false once the server has nothing further. */
data class Page<T>(val items: List<T>, val hasMore: Boolean)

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
    is UnknownHostException -> "No internet connection."
    is SocketTimeoutException -> "The request timed out. Try again."
    is HttpException -> when (code()) {
        401 -> "Your session expired. Sign in again."
        403 -> "Access denied or rate limit reached."
        404 -> "Not found."
        else -> "GitHub returned an error (${code()})."
    }
    is SerializationException -> "Unexpected response from GitHub."
    is IOException -> "Network error. Check your connection."
    else -> message ?: "Something went wrong."
}

class GitHubRepository(private val api: GitHubApi) {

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

    suspend fun repo(owner: String, name: String): GhRepo = api.getRepo(owner, name)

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
        val bytes = api.getRawFile(owner, name, encodePath(path), ref).use { it.bytes() }
        if (bytes.take(8000).any { it == 0.toByte() }) {
            FileResult(null, false)
        } else {
            val text = String(bytes, Charsets.UTF_8)
            if (text.length > MAX_CHARS) FileResult(text.take(MAX_CHARS), true) else FileResult(text, false)
        }
    }

    suspend fun branches(owner: String, name: String): List<GhBranch> = api.getBranches(owner, name)

    suspend fun commits(owner: String, name: String, ref: String?, page: Int): List<GhCommit> = try {
        api.getCommits(owner, name, ref, COMMITS_PAGE, page)
    } catch (e: HttpException) {
        if (e.code() == 409) emptyList() else throw e // empty repository
    }

    suspend fun languages(owner: String, name: String): Map<String, Long> = api.getLanguages(owner, name)

    /** Issues only (GitHub returns pull requests from this endpoint too, so they are filtered out). */
    suspend fun issues(owner: String, name: String, state: String, page: Int): Page<GhIssue> = try {
        val raw = api.getIssues(owner, name, state, PAGE_SIZE, page)
        Page(raw.filter { it.pullRequest == null }, raw.size >= PAGE_SIZE)
    } catch (e: HttpException) {
        throw e.asPermissionError("issues", "Issues")
    }

    suspend fun issue(owner: String, name: String, number: Int): GhIssue = try {
        api.getIssue(owner, name, number)
    } catch (e: HttpException) {
        throw e.asPermissionError("issues", "Issues")
    }

    suspend fun comments(owner: String, name: String, number: Int): List<GhComment> = try {
        api.getIssueComments(owner, name, number)
    } catch (e: HttpException) {
        throw e.asPermissionError("comments", "Issues")
    }

    suspend fun pulls(owner: String, name: String, state: String, page: Int): Page<GhPull> = try {
        val raw = api.getPulls(owner, name, state, PAGE_SIZE, page)
        Page(raw, raw.size >= PAGE_SIZE)
    } catch (e: HttpException) {
        throw e.asPermissionError("pull requests", "Pull requests")
    }

    suspend fun pull(owner: String, name: String, number: Int): GhPull = try {
        api.getPull(owner, name, number)
    } catch (e: HttpException) {
        throw e.asPermissionError("pull requests", "Pull requests")
    }

    suspend fun pullFiles(owner: String, name: String, number: Int): List<GhPullFile> = try {
        api.getPullFiles(owner, name, number)
    } catch (e: HttpException) {
        throw e.asPermissionError("pull requests", "Pull requests")
    }

    /** 410 = the repository has this feature turned off; 403/404 usually = the GitHub App lacks the permission. */
    private fun HttpException.asPermissionError(what: String, permission: String): Throwable = when (code()) {
        403, 404 -> AuthException(
            "GitPlay can’t read $what here. In your GitHub App settings, grant “$permission: Read-only”, " +
                "then accept the updated permissions on GitHub."
        )
        410 -> AuthException("This repository has $what turned off.")
        else -> this
    }

    suspend fun search(query: String, sort: String?): List<GhRepo> = api.searchRepos(query, sort).items

    private fun encodePath(path: String) = path.split('/').joinToString("/") { Uri.encode(it) }

    private companion object {
        const val MAX_CHARS = 100_000
        const val COMMITS_PAGE = 30
        const val PAGE_SIZE = 30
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
    fun beginWebLogin(): String {
        if (BuildConfig.GITHUB_CLIENT_ID.isBlank()) {
            throw AuthException("GitHub client ID is missing. Add GITHUB_CLIENT_ID to local.properties.")
        }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encoded = b64url(key)
        pending.edit().putString(KEY_PENDING, encoded).putLong(KEY_PENDING_AT, System.currentTimeMillis()).apply()
        return "$WEB_BASE_URL/api/auth/start?k=$encoded"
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
            api.requestDeviceCode(BuildConfig.GITHUB_CLIENT_ID)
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

private const val WEB_BASE_URL = "https://gitplay-mobile.vercel.app"
private const val KEY_PENDING = "k"
private const val KEY_PENDING_AT = "t"
private const val LOGIN_TTL_MS = 10 * 60 * 1000L
private const val B64_FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
