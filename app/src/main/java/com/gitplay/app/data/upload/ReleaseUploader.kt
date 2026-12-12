package com.gitplay.app.data.upload

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.TokenStore
import com.gitplay.app.data.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSink
import retrofit2.HttpException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class AssetStage { QUEUED, UPLOADING, DONE, FAILED }

data class AssetJob(
    val id: Long,
    val owner: String,
    val repo: String,
    val releaseId: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
    /** The person agreed to replace a file of the same name. */
    val replace: Boolean,
    val stage: AssetStage = AssetStage.QUEUED,
    val sent: Long = 0,
    val bytesPerSecond: Long = 0,
    val sha256: String? = null,
    val error: String? = null,
)

/** GitHub turns spaces and most symbols in asset names into dots. */
fun sameAssetName(a: String, b: String): Boolean {
    fun clean(s: String) = s.replace(Regex("[^A-Za-z0-9._+@-]+"), ".").trim('.').lowercase()
    return a.equals(b, ignoreCase = true) || clean(a) == clean(b)
}

/**
 * Sends files to releases, one at a time. It lives as long as the app process, so leaving the screen does not
 * stop an upload. Files are streamed from the phone, never held in memory.
 */
class ReleaseUploader(
    context: Context,
    client: OkHttpClient,
    private val gitHub: GitHubRepository,
    tokenStore: TokenStore,
) {
    private val resolver = context.contentResolver
    private val http = client.newBuilder()
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val oneAtATime = Mutex()
    private val running = ConcurrentHashMap<Long, Job>()
    private val ids = AtomicLong()

    private val _jobs = MutableStateFlow<List<AssetJob>>(emptyList())
    val jobs: StateFlow<List<AssetJob>> = _jobs.asStateFlow()

    init {
        // Never carry uploads over to another account.
        scope.launch { tokenStore.activeLogin.drop(1).collect { cancelAll() } }
    }

    fun add(owner: String, repo: String, releaseId: Long, uris: List<Uri>, replace: Set<Uri> = emptySet()) {
        scope.launch {
            val picked = withContext(Dispatchers.IO) { uris.map { it to UploadScanner.describe(resolver, it) } }
            picked.forEach { (uri, info) ->
                val job = AssetJob(
                    ids.incrementAndGet(), owner, repo, releaseId, uri,
                    info?.first ?: "file", info?.second ?: -1, uri in replace,
                )
                _jobs.update { it + job }
                start(job.id)
            }
        }
    }

    fun retry(id: Long) {
        change(id) { it.copy(stage = AssetStage.QUEUED, sent = 0, error = null) }
        start(id)
    }

    /** Cancels a running or waiting upload, or clears a finished one from the list. */
    fun remove(id: Long) {
        running.remove(id)?.cancel()
        _jobs.update { list -> list.filterNot { it.id == id } }
    }

    private fun cancelAll() {
        running.values.forEach { it.cancel() }
        running.clear()
        _jobs.value = emptyList()
    }

    private fun change(id: Long, edit: (AssetJob) -> AssetJob) =
        _jobs.update { list -> list.map { if (it.id == id) edit(it) else it } }

    private fun start(id: Long) {
        running[id] = scope.launch {
            oneAtATime.withLock {
                val job = _jobs.value.firstOrNull { it.id == id } ?: return@withLock
                try {
                    change(id) { it.copy(stage = AssetStage.UPLOADING) }
                    val sha = upload(job)
                    change(id) { it.copy(stage = AssetStage.DONE, sent = job.size, sha256 = sha) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = if (e is ScanFailure) e.message.orEmpty() else e.toUserMessage()
                    change(id) { it.copy(stage = AssetStage.FAILED, error = message) }
                }
                // Refresh the release list once, after the last file of this release.
                val more = _jobs.value.any {
                    it.releaseId == job.releaseId && (it.stage == AssetStage.QUEUED || it.stage == AssetStage.UPLOADING)
                }
                if (!more) runCatching { gitHub.assetsChanged() }
            }
        }
    }

    /** Returns the SHA-256 of what was sent. */
    private suspend fun upload(job: AssetJob): String {
        if (job.size < 0) throw ScanFailure("Couldn’t tell how big this file is. Save it to the phone first.")
        if (job.size == 0L) throw ScanFailure("GitHub doesn’t accept empty files.")
        if (job.size >= MAX_ASSET_BYTES) throw ScanFailure("Release files must be smaller than 2 GB.")

        gitHub.releaseAssets(job.owner, job.repo, job.releaseId)
            .filter { sameAssetName(it.name, job.name) }
            .forEach {
                if (!job.replace && it.state != "starter") throw ScanFailure("A file with this name is already attached.")
                gitHub.deleteReleaseAsset(job.owner, job.repo, it.id)
            }

        val url = "https://uploads.github.com/repos".toHttpUrl().newBuilder()
            .addPathSegment(job.owner)
            .addPathSegment(job.repo)
            .addPathSegment("releases")
            .addPathSegment(job.releaseId.toString())
            .addPathSegment("assets")
            .addQueryParameter("name", job.name)
            .build()
        val body = StreamBody(job)
        val response = http.newCall(Request.Builder().url(url).post(body).build()).await()
        withContext(Dispatchers.IO) {
            response.use {
                if (!it.isSuccessful) {
                    val text = it.body?.string().orEmpty()
                    throw HttpException(retrofit2.Response.error<Unit>(it.code, text.toResponseBody(null)))
                }
            }
        }
        return body.sha256
    }

    private inner class StreamBody(private val job: AssetJob) : RequestBody() {
        var sha256 = ""

        override fun contentType(): MediaType? =
            (resolver.getType(job.uri) ?: "").toMediaTypeOrNull() ?: "application/octet-stream".toMediaTypeOrNull()

        override fun contentLength() = job.size

        /** Stops OkHttp from silently sending the whole file a second time. */
        override fun isOneShot() = true

        override fun writeTo(sink: BufferedSink) {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = try {
                resolver.openInputStream(job.uri)
            } catch (e: SecurityException) {
                null
            } ?: throw IOException("Couldn’t read the file.")
            input.use { src ->
                val buffer = ByteArray(64 * 1024)
                var sent = 0L
                var markTime = SystemClock.elapsedRealtime()
                var markSent = 0L
                while (true) {
                    val n = src.read(buffer)
                    if (n < 0) break
                    sink.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    sent += n
                    val now = SystemClock.elapsedRealtime()
                    if (now - markTime >= 250) {
                        val speed = (sent - markSent) * 1000 / (now - markTime)
                        change(job.id) { it.copy(sent = sent, bytesPerSecond = speed) }
                        markTime = now
                        markSent = sent
                    }
                }
            }
            sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    private companion object {
        const val MAX_ASSET_BYTES = 2L * 1024 * 1024 * 1024
    }
}
