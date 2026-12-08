package com.gitplay.app.data

import android.net.Uri
import android.os.SystemClock
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.model.FileResult
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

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

    suspend fun contents(owner: String, name: String, path: String): List<GhContent> {
        val list = try {
            if (path.isEmpty()) api.getRootContents(owner, name)
            else api.getContents(owner, name, encodePath(path))
        } catch (e: HttpException) {
            if (e.code() == 404 && path.isEmpty()) emptyList() else throw e // empty repository
        }
        return list.sortedWith(compareBy<GhContent> { it.type != "dir" }.thenBy { it.name.lowercase() })
    }

    suspend fun readme(owner: String, name: String): String? = try {
        withContext(Dispatchers.IO) { api.getReadme(owner, name).use { it.string() } }
    } catch (e: HttpException) {
        if (e.code() == 404) null else throw e
    }

    suspend fun file(owner: String, name: String, path: String): FileResult = withContext(Dispatchers.IO) {
        val bytes = api.getRawFile(owner, name, encodePath(path)).use { it.bytes() }
        if (bytes.take(8000).any { it == 0.toByte() }) {
            FileResult(null, false)
        } else {
            val text = String(bytes, Charsets.UTF_8)
            if (text.length > MAX_CHARS) FileResult(text.take(MAX_CHARS), true) else FileResult(text, false)
        }
    }

    private fun encodePath(path: String) = path.split('/').joinToString("/") { Uri.encode(it) }

    private companion object {
        const val MAX_CHARS = 100_000
    }
}

class AuthRepository(private val api: GitHubOAuthApi, private val tokenStore: TokenStore) {

    suspend fun start(): DeviceCodeResponse {
        if (BuildConfig.GITHUB_CLIENT_ID.isBlank()) {
            throw AuthException("GitHub client ID is missing. Add GITHUB_CLIENT_ID to local.properties.")
        }
        return api.requestDeviceCode(BuildConfig.GITHUB_CLIENT_ID)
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
