package com.gitplay.app.data.upload

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.gitplay.app.MainActivity
import com.gitplay.app.notify.NotificationActionReceiver
import com.gitplay.app.ui.components.transferLine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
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

/** A release saved as a draft while its files upload; it goes public in one step once every file is there. */
private class Hold(val owner: String, val repo: String, val label: String)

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
    private val app = context.applicationContext
    private val resolver = context.contentResolver
    private val http = client.newBuilder()
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val oneAtATime = Mutex()
    private val running = ConcurrentHashMap<Long, Job>()
    private val ids = AtomicLong()

    private val holding = ConcurrentHashMap<Long, Hold>()
    private val _held = MutableStateFlow<Set<Long>>(emptySet())

    /** Releases that will be published as soon as their files finish uploading. */
    val held: StateFlow<Set<Long>> = _held.asStateFlow()

    private val _jobs = MutableStateFlow<List<AssetJob>>(emptyList())
    val jobs: StateFlow<List<AssetJob>> = _jobs.asStateFlow()

    init {
        // Never carry uploads over to another account.
        scope.launch { tokenStore.activeLogin.drop(1).collect { cancelAll() } }
    }

    /**
     * Queues files for a release. With [publishWhenDone] (the tag, for the messages) the release must already be a
     * draft: it is published only after every file is uploaded, so the release and its files appear together.
     * Files added to a release that is already public just upload, with nothing waiting.
     */
    fun add(owner: String, repo: String, releaseId: Long, uris: List<Uri>, replace: Set<Uri> = emptySet(), publishWhenDone: String? = null) {
        if (publishWhenDone != null) {
            holding[releaseId] = Hold(owner, repo, publishWhenDone)
            _held.update { it + releaseId }
        }
        scope.launch {
            val picked = withContext(Dispatchers.IO) { uris.map { it to UploadScanner.describe(resolver, it) } }
            val made = picked.map { (uri, info) ->
                AssetJob(ids.incrementAndGet(), owner, repo, releaseId, uri, info?.first ?: "file", info?.second ?: -1, uri in replace)
            }
            // All of them are on the list before the first starts, so "is anything still waiting?" is always right.
            _jobs.update { it + made }
            made.forEach { start(it.id) }
        }
    }

    fun retry(id: Long) {
        change(id) { it.copy(stage = AssetStage.QUEUED, sent = 0, error = null) }
        start(id)
    }

    /** Cancels a running or waiting upload, or clears a finished one from the list. */
    fun remove(id: Long) {
        val job = _jobs.value.firstOrNull { it.id == id }
        running.remove(id)?.cancel()
        _jobs.update { list -> list.filterNot { it.id == id } }
        cancelNotification(id)
        if (job != null) scope.launch { settle(job.releaseId, refresh = job.stage != AssetStage.DONE) }
    }

    private fun cancelAll() {
        running.values.forEach { it.cancel() }
        running.clear()
        _jobs.value = emptyList()
        holding.clear()
        _held.value = emptySet()
    }

    private fun change(id: Long, edit: (AssetJob) -> AssetJob) =
        _jobs.update { list -> list.map { if (it.id == id) edit(it) else it } }

    private fun start(id: Long) {
        running[id] = scope.launch {
            oneAtATime.withLock {
                val job = _jobs.value.firstOrNull { it.id == id } ?: return@withLock
                try {
                    change(id) { it.copy(stage = AssetStage.UPLOADING) }
                    post(jobNote(job.id), progressNotification(job, 0, 0))
                    val sha = upload(job)
                    change(id) { it.copy(stage = AssetStage.DONE, sent = job.size, sha256 = sha) }
                    post(jobNote(job.id), doneNotification(job))
                } catch (e: CancellationException) {
                    cancelNotification(id)
                    throw e
                } catch (e: Exception) {
                    val message = if (e is ScanFailure) e.message.orEmpty() else e.toUserMessage()
                    change(id) { it.copy(stage = AssetStage.FAILED, error = message) }
                    post(jobNote(job.id), failedNotification(job, message))
                }
                settle(job.releaseId, refresh = true)
            }
        }
    }

    /**
     * Runs after every file of a release finishes, fails or is cancelled. Refreshes the release list once, and for a
     * release held back as a draft either publishes it (every file is up) or leaves it as a draft and says why.
     */
    private suspend fun settle(releaseId: Long, refresh: Boolean) {
        val mine = _jobs.value.filter { it.releaseId == releaseId }
        if (mine.any { it.stage == AssetStage.QUEUED || it.stage == AssetStage.UPLOADING }) return
        if (refresh) runCatching { gitHub.assetsChanged() }
        val hold = holding[releaseId] ?: return
        val note = releaseNotice(releaseId)
        when {
            mine.isEmpty() -> {
                holding.remove(releaseId); _held.update { it - releaseId }
                post(note, textNotification("Kept as a draft", "${hold.label} wasn’t published because its upload was cancelled."))
            }
            mine.any { it.stage == AssetStage.FAILED } -> {
                val n = mine.count { it.stage == AssetStage.FAILED }
                // The hold stays: retrying the failed file(s) publishes the release when they finish.
                post(note, textNotification("${hold.label} is waiting", "${if (n == 1) "A file" else "$n files"} didn’t upload. The release stays a draft until ${if (n == 1) "it does" else "they do"}. Open GitPlay to try again."))
            }
            else -> {
                holding.remove(releaseId); _held.update { it - releaseId }
                try {
                    gitHub.updateRelease(hold.owner, hold.repo, releaseId, buildJsonObject { put("draft", false) })
                    post(note, textNotification("${hold.label} published", "${hold.owner}/${hold.repo} · ${mine.size} ${if (mine.size == 1) "file" else "files"} uploaded."))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    post(note, textNotification("Files uploaded, ${hold.label} not published", "${e.toUserMessage()} It is saved as a draft: publish it from the release."))
                }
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
                var lastPost = 0L
                while (true) {
                    val n = src.read(buffer)
                    if (n < 0) break
                    sink.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    sent += n
                    val now = SystemClock.elapsedRealtime()
                    if (now - markTime >= 250) {
                        val speed = (sent - markSent) * 1000 / (now - markTime)
                        val smooth = _jobs.value.firstOrNull { it.id == job.id }?.bytesPerSecond?.takeIf { it > 0 }
                            ?.let { (it * 6 + speed * 4) / 10 } ?: speed
                        change(job.id) { it.copy(sent = sent, bytesPerSecond = smooth) }
                        if (now - lastPost >= 600) {
                            lastPost = now
                            post(jobNote(job.id), progressNotification(job, sent, smooth))
                        }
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

    // ---------- Notifications: the same treatment downloads get ----------

    private fun channel() {
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Uploads", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress of files GitPlay is uploading to your releases."
                setShowBadge(false)
            },
        )
    }

    @android.annotation.SuppressLint("MissingPermission") // areNotificationsEnabled() is checked first
    private fun post(notificationId: Int, n: Notification) {
        val nm = NotificationManagerCompat.from(app)
        if (nm.areNotificationsEnabled()) {
            channel()
            nm.notify(notificationId, n)
        }
    }

    private fun jobNote(id: Long): Int = NOTIFICATION_BASE + id.toInt()

    private fun cancelNotification(id: Long) = NotificationManagerCompat.from(app).cancel(jobNote(id))

    private fun releaseNotice(releaseId: Long): Int = RELEASE_BASE + (releaseId and 0xFFFF).toInt()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        app, 12, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progressNotification(job: AssetJob, sent: Long, bytesPerSecond: Long): Notification {
        val known = job.size > 0
        val percent = if (known) ((sent * 100) / job.size).toInt().coerceIn(0, 100) else 0
        val waiting = job.releaseId in _held.value
        return NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(job.name)
            .setContentText(if (sent >= job.size && known && sent > 0) "Finishing…" else transferLine(sent, job.size, bytesPerSecond))
            .setSubText(if (waiting) "${job.owner}/${job.repo} · publishes when done" else "${job.owner}/${job.repo}")
            .setProgress(100, percent, !known)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp())
            .addAction(0, "Cancel", NotificationActionReceiver.cancelUpload(app, job.id))
            .build()
    }

    private fun doneNotification(job: AssetJob): Notification =
        NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(job.name)
            .setContentText("Upload complete · ${com.gitplay.app.ui.components.formatSize(job.size.coerceAtLeast(0))} · ${job.owner}/${job.repo}")
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    private fun failedNotification(job: AssetJob, why: String): Notification =
        NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("Couldn’t upload ${job.name}")
            .setContentText(why.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(why))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .addAction(0, "Try again", NotificationActionReceiver.retryUpload(app, job.id))
            .build()

    private fun textNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    private companion object {
        const val CHANNEL = "uploads"
        const val NOTIFICATION_BASE = 0x67720000
        const val RELEASE_BASE = 0x67730000
        const val MAX_ASSET_BYTES = 2L * 1024 * 1024 * 1024
    }
}
