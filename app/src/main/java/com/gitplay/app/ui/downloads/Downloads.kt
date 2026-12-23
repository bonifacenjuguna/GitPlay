package com.gitplay.app.ui.downloads

import com.gitplay.app.data.toUserMessage
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.*
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.GitPlayApp
import com.gitplay.app.MainActivity
import com.gitplay.app.data.AccessDiagnosis
import com.gitplay.app.data.model.GhAsset
import com.gitplay.app.notify.NotificationActionReceiver
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.editor.Decoded
import com.gitplay.app.ui.editor.LARGE_LIMIT
import com.gitplay.app.ui.editor.LineEnding
import com.gitplay.app.ui.editor.decodeText
import com.gitplay.app.ui.editor.encodeText
import com.gitplay.app.ui.editor.isKnownBinary
import com.gitplay.app.ui.editor.isKnownText
import com.gitplay.app.ui.editor.isTextCandidate
import java.io.File
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

data class Download(val name: String, val uri: String, val bytes: Long, val at: Long, val mime: String = "application/zip")

/** A download in progress. [total] is -1 when GitHub doesn't say how big it will be (repository ZIPs are streamed). */
data class ActiveDownload(val id: Int, val key: String, val name: String, val read: Long, val total: Long, val bps: Long = 0) {
    /** 0f..1f, or null when the size isn't known. */
    val fraction: Float? get() = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null
}

/**
 * Saves repository ZIPs and release files to the public Downloads/GitPlay folder, which survives uninstalling the app
 * and shows up in the system Downloads app. Every download has a progress notification (percentage and size, with Cancel).
 */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ids = AtomicInteger(0)
    private val jobs = ConcurrentHashMap<Int, Job>()
    private val calls = ConcurrentHashMap<Int, Call>()

    private val _active = MutableStateFlow<List<ActiveDownload>>(emptyList())

    /** Downloads running right now. Drives the arrow on Home and the progress rows on the Downloads screen. */
    val active: StateFlow<List<ActiveDownload>> = _active.asStateFlow()

    private val _unseen = MutableStateFlow(0)

    /** Finished downloads you haven't looked at yet. Drives the number beside Downloads in the menu. */
    val unseen: StateFlow<Int> = _unseen.asStateFlow()

    const val CHANNEL = "downloads"
    private const val NOTIFICATION_BASE = 0x67710000

    private fun prefs(c: Context) = c.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    fun list(c: Context): List<Download> {
        val a = JSONArray(prefs(c).getString("items", "[]"))
        return List(a.length()) {
            a.getJSONObject(it).run { Download(getString("n"), getString("u"), getLong("b"), getLong("t"), optString("m", "application/zip")) }
        }
    }

    /** When Downloads was last opened. Set once on first run so files from before this feature don't count as new. */
    private fun seenAt(c: Context): Long {
        val p = prefs(c)
        if (!p.contains("seen_at")) p.edit().putLong("seen_at", System.currentTimeMillis()).apply()
        return p.getLong("seen_at", 0L)
    }

    /** Recounts what is new. Called at start-up and whenever the list changes. */
    fun refreshUnseen(c: Context) {
        val since = seenAt(c)
        _unseen.value = list(c).count { it.at > since }
    }

    /** The Downloads screen is open: everything saved so far counts as seen and the number clears. */
    fun markSeen(c: Context) {
        val latest = list(c).maxOfOrNull { it.at } ?: 0L
        prefs(c).edit().putLong("seen_at", maxOf(System.currentTimeMillis(), latest)).apply()
        _unseen.value = 0
    }

    @Synchronized
    private fun save(c: Context, items: List<Download>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("n", it.name).put("u", it.uri).put("b", it.bytes).put("t", it.at).put("m", it.mime)) }
        prefs(c).edit().putString("items", a.toString()).apply()
        refreshUnseen(c)
    }

    fun delete(c: Context, d: Download): Int = delete(c, listOf(d))

    /** Deletes the files from the phone and forgets them. Returns how many files were really removed. */
    fun delete(c: Context, gone: Collection<Download>): Int {
        var removed = 0
        gone.forEach { d ->
            val uri = Uri.parse(d.uri)
            val ok = runCatching {
                if (uri.scheme == "file") File(uri.path.orEmpty()).delete() else c.contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false)
            if (ok) removed++
        }
        forget(c, gone)
        return removed
    }

    /** Takes entries off the list and leaves the files where they are (Downloads/GitPlay). */
    fun forget(c: Context, gone: Collection<Download>) {
        val uris = gone.map { it.uri }.toSet()
        save(c, list(c).filterNot { it.uri in uris })
    }

    /** Puts forgotten entries back (Undo). Anything that finished downloading meanwhile is kept. */
    fun restore(c: Context, back: Collection<Download>) {
        val have = list(c)
        val known = have.map { it.uri }.toSet()
        save(c, (have + back.filter { it.uri !in known }).sortedByDescending { it.at })
    }

    /** False only when the system says the file is gone (deleted in a file manager). Any other doubt counts as present. */
    fun exists(c: Context, d: Download): Boolean {
        val uri = Uri.parse(d.uri)
        return try {
            if (uri.scheme == "file") File(uri.path.orEmpty()).exists()
            else c.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (e: java.io.FileNotFoundException) {
            false
        } catch (e: Exception) {
            true
        }
    }

    fun cancel(id: Int) {
        calls[id]?.cancel()
        jobs[id]?.cancel()
    }

    fun cancelAll() {
        _active.value.forEach { cancel(it.id) }
    }

    // ---------- Screen settings ----------

    fun sort(c: Context): DownloadSort =
        runCatching { DownloadSort.valueOf(prefs(c).getString("sort", null) ?: "NEWEST") }.getOrDefault(DownloadSort.NEWEST)

    fun setSort(c: Context, sort: DownloadSort) = prefs(c).edit().putString("sort", sort.name).apply()

    /** Whether deleting a single file asks first. Deleting several always asks. */
    fun confirmDelete(c: Context): Boolean = prefs(c).getBoolean("confirm_delete", true)

    fun setConfirmDelete(c: Context, on: Boolean) = prefs(c).edit().putBoolean("confirm_delete", on).apply()

    // ---------- Editing files in place ----------

    /** A file read for the editor. [text] always uses "\n"; [ending] and [bom] are how to write it back exactly as it was. */
    class TextRead(
        val text: String,
        val ending: LineEnding,
        val mixed: Boolean,
        val bom: Boolean,
        val bytes: Long,
        val modified: Long,
    )

    sealed interface ReadOutcome {
        class Ok(val file: TextRead) : ReadOutcome

        /** [tooBig]: the file is over the editor's limit, so the only way to open it is another app. */
        class Failed(val reason: String, val tooBig: Boolean = false) : ReadOutcome
    }

    sealed interface WriteOutcome {
        class Saved(val download: Download, val bytes: Long, val modified: Long) : WriteOutcome

        /** [canCopy]: saving the text to a new file may still work (the original can't be changed). */
        class Failed(val reason: String, val canCopy: Boolean = true) : WriteOutcome
    }

    sealed interface RenameOutcome {
        class Renamed(val download: Download) : RenameOutcome
        class Failed(val reason: String) : RenameOutcome
    }

    /** Whether tapping a text file opens GitPlay's editor. On by default; off sends every file to other apps as before. */
    fun openTextInEditor(c: Context): Boolean = prefs(c).getBoolean("open_in_editor", true)

    fun setOpenTextInEditor(c: Context, on: Boolean) = prefs(c).edit().putBoolean("open_in_editor", on).apply()

    private fun isFile(uri: Uri) = uri.scheme == "file"

    private fun openIn(c: Context, uri: Uri): java.io.InputStream =
        if (isFile(uri)) File(uri.path.orEmpty()).inputStream()
        else checkNotNull(c.contentResolver.openInputStream(uri)) { "Android couldn’t open the file." }

    /** Write mode "wt" cuts the file to zero first, so a shorter text never leaves old bytes at the end. */
    private fun openOut(c: Context, uri: Uri): OutputStream =
        if (isFile(uri)) File(uri.path.orEmpty()).outputStream()
        else checkNotNull(c.contentResolver.openOutputStream(uri, "wt")) { "Android couldn’t open the file for writing." }

    /** The file's size and last-modified time (milliseconds) as the system reports them, or -1 where it can't say. */
    fun stamp(c: Context, d: Download): Pair<Long, Long> {
        val uri = Uri.parse(d.uri)
        if (isFile(uri)) return File(uri.path.orEmpty()).let { it.length() to it.lastModified() }
        var size = -1L
        var modified = -1L
        runCatching {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) {
                    if (!cur.isNull(0)) size = cur.getLong(0)
                    if (!cur.isNull(1)) modified = cur.getLong(1) * 1000
                }
            }
        }
        return size to modified
    }

    fun displayName(c: Context, uri: Uri): String? = runCatching {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    /** Should tapping [d] open the editor? Settings on, not a known binary, not over the size limit, and text by name or by its first 8 KB. */
    suspend fun opensInEditor(c: Context, d: Download): Boolean = withContext(Dispatchers.IO) {
        if (!openTextInEditor(c) || d.bytes > LARGE_LIMIT) return@withContext false
        if (isKnownText(d.name)) return@withContext true
        if (isKnownBinary(d.name)) return@withContext false
        val head = runCatching {
            openIn(c, Uri.parse(d.uri)).use { input ->
                val buffer = ByteArray(8 * 1024)
                var filled = 0
                while (filled < buffer.size) {
                    val n = input.read(buffer, filled, buffer.size - filled)
                    if (n < 0) break
                    filled += n
                }
                buffer.copyOf(filled)
            }
        }.getOrNull()
        isTextCandidate(d.name, head)
    }

    /** Reads a file for the editor, off the main thread. Never guesses an encoding: anything that isn't UTF-8 text is refused with a reason. */
    suspend fun readText(c: Context, d: Download): ReadOutcome = withContext(Dispatchers.IO) {
        try {
            val out = java.io.ByteArrayOutputStream()
            var total = 0L
            openIn(c, Uri.parse(d.uri)).use { input ->
                val chunk = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > LARGE_LIMIT) return@withContext ReadOutcome.Failed("This file is over 10 MB, which is too big to edit here.", tooBig = true)
                    out.write(chunk, 0, n)
                }
            }
            when (val decoded = decodeText(out.toByteArray())) {
                is Decoded.Unreadable -> ReadOutcome.Failed(decoded.reason)
                is Decoded.Text -> {
                    val (_, modified) = stamp(c, d)
                    ReadOutcome.Ok(TextRead(decoded.text, decoded.ending, decoded.mixed, decoded.bom, total, modified))
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            ReadOutcome.Failed("This file is gone from your phone.")
        } catch (e: SecurityException) {
            ReadOutcome.Failed("Android won’t let GitPlay read this file.")
        } catch (e: OutOfMemoryError) {
            ReadOutcome.Failed("This file is too big for the memory available.", tooBig = true)
        } catch (e: Exception) {
            ReadOutcome.Failed(e.message ?: "Couldn’t read the file.")
        }
    }

    /**
     * Saves the editor text back into the same file, with its own line endings and byte order mark. On failure nothing is
     * thrown: the caller keeps the text on screen and says why. Updates the size shown in the Downloads list.
     */
    suspend fun writeText(c: Context, d: Download, text: String, ending: LineEnding, bom: Boolean): WriteOutcome = withContext(Dispatchers.IO) {
        try {
            val data = encodeText(text, ending, bom)
            openOut(c, Uri.parse(d.uri)).use { it.write(data) }
            val (size, modified) = stamp(c, d)
            val now = d.copy(bytes = if (size >= 0) size else data.size.toLong())
            save(c, list(c).map { if (it.uri == d.uri) now else it })
            WriteOutcome.Saved(now, now.bytes, modified)
        } catch (e: SecurityException) {
            WriteOutcome.Failed("Android won’t let GitPlay change this file. It was probably saved by an earlier install of the app.")
        } catch (e: java.io.FileNotFoundException) {
            WriteOutcome.Failed(if (exists(c, d)) "Android couldn’t open the file for writing." else "This file is gone from your phone.")
        } catch (e: java.io.IOException) {
            val full = e.message?.contains("ENOSPC") == true || e.message?.contains("No space", ignoreCase = true) == true
            WriteOutcome.Failed(if (full) "Your phone is out of storage space." else e.message ?: "Couldn’t write the file.")
        } catch (e: Exception) {
            WriteOutcome.Failed(e.message ?: "Couldn’t write the file.")
        }
    }

    /** Creates a text file in Downloads/GitPlay and adds it to the list. Returns the entry, with the name Android really gave it. */
    suspend fun createText(c: Context, name: String, text: String = "", ending: LineEnding = LineEnding.LF, bom: Boolean = false): Download? = withContext(Dispatchers.IO) {
        runCatching {
            val data = encodeText(text, ending, bom)
            val mime = mimeFor(name)
            val (uri, size) = write(c, name, mime) { out -> out.write(data); data.size.toLong() }
            val entry = Download(displayName(c, uri) ?: name, uri.toString(), size, System.currentTimeMillis(), mime)
            markStudio(c, entry.uri)
            val hadNew = _unseen.value > 0
            save(c, listOf(entry) + list(c))
            // The editor made this file, so it isn't a "new download" for the menu number (unless real ones are already waiting).
            if (!hadNew) markSeen(c)
            entry
        }.getOrNull()
    }

    /** Copies any file picked on the phone (images too) into Downloads/GitPlay, byte for byte. */
    suspend fun importFile(c: Context, name: String, source: Uri): Download? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = mimeFor(name)
            val (uri, size) = write(c, name, mime) { out -> openIn(c, source).use { it.copyTo(out) } }
            val entry = Download(displayName(c, uri) ?: name, uri.toString(), size, System.currentTimeMillis(), mime)
            markStudio(c, entry.uri)
            save(c, listOf(entry) + list(c))
            entry
        }.getOrNull()
    }

    /** Files made in Studio (new, pasted, duplicated or copied from a repository to edit). Everything else here was downloaded. */
    fun studioUris(c: Context): Set<String> = prefs(c).getStringSet("studio_uris", emptySet()).orEmpty().toSet()

    private fun markStudio(c: Context, uri: String) {
        prefs(c).edit().putStringSet("studio_uris", studioUris(c) + uri).apply()
    }

    /** Renames a file in place and rewrites its entry in the list. */
    suspend fun rename(c: Context, d: Download, newName: String): RenameOutcome = withContext(Dispatchers.IO) {
        val name = newName.trim()
        if (list(c).any { it.uri != d.uri && it.name.equals(name, ignoreCase = true) }) {
            return@withContext RenameOutcome.Failed("A file with that name already exists.")
        }
        try {
            val uri = Uri.parse(d.uri)
            val renamed: Download
            if (isFile(uri)) {
                val from = File(uri.path.orEmpty())
                val to = File(from.parentFile, name)
                if (to.exists()) return@withContext RenameOutcome.Failed("A file with that name already exists.")
                if (!from.renameTo(to)) return@withContext RenameOutcome.Failed("Couldn’t rename the file.")
                var scanned: Uri? = null
                val done = java.util.concurrent.CountDownLatch(1)
                MediaScannerConnection.scanFile(c, arrayOf(to.path), arrayOf(d.mime)) { _, u -> scanned = u; done.countDown() }
                done.await(5, java.util.concurrent.TimeUnit.SECONDS)
                renamed = d.copy(name = name, uri = (scanned ?: Uri.fromFile(to)).toString())
            } else {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }
                if (c.contentResolver.update(uri, values, null, null) <= 0) return@withContext RenameOutcome.Failed("Couldn’t rename the file.")
                renamed = d.copy(name = displayName(c, uri) ?: name)
            }
            save(c, list(c).map { if (it.uri == d.uri) renamed else it })
            RenameOutcome.Renamed(renamed)
        } catch (e: SecurityException) {
            RenameOutcome.Failed("Android won’t let GitPlay rename this file. It was probably saved by an earlier install of the app.")
        } catch (e: Exception) {
            RenameOutcome.Failed(e.message ?: "Couldn’t rename the file.")
        }
    }

    /** Hands the file to another app (the system picks, or asks). Falls back to the system Downloads app when nothing can open it. */
    fun openElsewhere(c: Context, d: Download) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), d.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { c.startActivity(intent) }.onFailure {
            runCatching { c.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** Finds the list entry for a file by its Uri; null when it isn't (or is no longer) in the list. */
    fun find(c: Context, uri: String): Download? = list(c).firstOrNull { it.uri == uri }

    // ---------- Starting a download ----------

    /** A repository as a ZIP. */
    /** A file a workflow built (an APK, say). GitHub always wraps it in a zip. */
    fun startArtifact(context: Context, owner: String, repo: String, id: Long, artifact: String) {
        val app = context.applicationContext as GitPlayApp
        val safe = artifact.replace(Regex("[^A-Za-z0-9._-]+"), "-").ifBlank { "artifact" }
        val url = "https://api.github.com".toHttpUrl().newBuilder()
            .addPathSegments("repos/$owner/$repo/actions/artifacts/$id/zip").build()
        enqueue(app, repo, "$safe-$id.zip", "application/zip", Request.Builder().url(url).cacheControl(NO_STORE).build(), expected = -1)
    }

    fun start(context: Context, owner: String, repo: String, ref: String) {
        val app = context.applicationContext as GitPlayApp
        val name = "$repo-${ref.replace('/', '-')}-${System.currentTimeMillis() / 1000}.zip"
        val url = "https://api.github.com".toHttpUrl().newBuilder()
            .addPathSegments("repos/$owner/$repo/zipball").addPathSegments(ref).build()
        enqueue(app, repo, name, "application/zip", Request.Builder().url(url).cacheControl(NO_STORE).build(), expected = -1)
    }

    /**
     * A file attached to a release. Goes through the API (not the browser_download_url) so private repositories work
     * with the signed-in token. OkHttp drops the token on the redirect to GitHub's file host, as it should.
     */
    fun startAsset(context: Context, owner: String, repo: String, asset: GhAsset) {
        val app = context.applicationContext as GitPlayApp
        val builder = Request.Builder()
        if (asset.id != 0L) {
            builder.url("https://api.github.com/repos/$owner/$repo/releases/assets/${asset.id}".toHttpUrl())
                .header("Accept", "application/octet-stream")
        } else {
            builder.url(asset.url.toHttpUrl())
        }
        val request = builder.cacheControl(NO_STORE).build()
        enqueue(app, asset.name, asset.name, mimeFor(asset.name), request, expected = asset.size)
    }

    /**
     * One file from a repository, saved under its own name. Goes through the contents API with the raw media type, so it
     * works for private repositories with the signed-in token and for binary files too (up to GitHub's 100 MB limit).
     * [ref] is the branch, tag or commit being viewed; null means the default branch.
     */
    fun startFile(context: Context, owner: String, repo: String, path: String, ref: String?) {
        val app = context.applicationContext as GitPlayApp
        val name = path.substringAfterLast('/')
        val url = "https://api.github.com".toHttpUrl().newBuilder()
            .addPathSegments("repos/$owner/$repo/contents").addPathSegments(path)
            .apply { if (!ref.isNullOrBlank()) addQueryParameter("ref", ref) }
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/vnd.github.raw+json").cacheControl(NO_STORE).build()
        enqueue(app, name, name, mimeFor(name), request, expected = -1)
    }

    private val NO_STORE = CacheControl.Builder().noStore().noCache().build()

    /** What is needed to start a failed download again from its notification. Kept for a few recent failures only. */
    private class Retryable(val label: String, val fileName: String, val mime: String, val request: Request, val expected: Long)
    private val failed = java.util.concurrent.ConcurrentHashMap<Int, Retryable>()

    /** The "Try again" button on a failed download's notification. */
    fun retry(context: Context, id: Int) {
        val app = context.applicationContext as GitPlayApp
        val again = failed.remove(id) ?: return
        cancelNotification(app, id)
        enqueue(app, again.label, again.fileName, again.mime, again.request, again.expected)
    }

    private fun mimeFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    private fun toast(app: Context, text: String) {
        scope.launch(Dispatchers.Main) { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
    }

    /** The progress, done and failed notifications already say this; a toast too would tell you everything twice. */
    private fun toastIfNoNotification(app: Context, text: String) {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) toast(app, text)
    }

    private fun enqueue(app: GitPlayApp, label: String, fileName: String, mime: String, request: Request, expected: Long) {
        val key = request.url.toString()
        if (_active.value.any { it.key == key }) {
            toast(app, "Already downloading $label")
            return
        }
        val id = ids.incrementAndGet()
        _active.update { it + ActiveDownload(id, key, fileName, 0, expected) }
        ensureChannel(app)
        post(app, id, progressNotification(app, id, fileName, 0, expected))
        toastIfNoNotification(app, "Downloading $label…")

        jobs[id] = scope.launch {
            try {
                val call = app.container.apiClient.newCall(request)
                calls[id] = call
                call.execute().use { response ->
                    if (!response.isSuccessful) throw Refused(refusal(response))
                    val body = checkNotNull(response.body)
                    val total = body.contentLength().takeIf { it > 0 } ?: expected
                    var lastPost = 0L
                    val (uri, size) = write(app, fileName, mime) { out ->
                        val buffer = ByteArray(64 * 1024)
                        var read = 0L
                        var markTime = SystemClock.elapsedRealtime()
                        var markRead = 0L
                        var speed = 0L
                        body.byteStream().use { input ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                read += n
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastPost >= 350) { // a few updates a second is plenty for a notification
                                    lastPost = now
                                    val instant = if (now > markTime) (read - markRead) * 1000 / (now - markTime) else 0L
                                    speed = if (speed == 0L) instant else (speed * 6 + instant * 4) / 10 // smoothed so the number doesn't jump
                                    markTime = now
                                    markRead = read
                                    _active.update { list -> list.map { if (it.id == id) it.copy(read = read, total = total, bps = speed) else it } }
                                    post(app, id, progressNotification(app, id, fileName, read, total, speed))
                                }
                            }
                        }
                        read
                    }
                    save(app, listOf(Download(fileName, uri.toString(), size, System.currentTimeMillis(), mime)) + list(app))
                    val shown = NotificationManagerCompat.from(app).areNotificationsEnabled()
                    post(app, id, doneNotification(app, fileName, size))
                    if (!shown) toast(app, "Saved $fileName to Downloads/GitPlay")
                }
            } catch (e: CancellationException) {
                cancelNotification(app, id)
                throw e
            } catch (e: Exception) {
                if (!isActive) { // cancelled while blocked in the network call
                    cancelNotification(app, id)
                } else {
                    val why = (e as? Refused)?.message ?: when {
                        e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException ->
                            "Can’t reach GitHub. Check your internet connection and try again."
                        e.message?.contains("ENOSPC") == true || e.message?.contains("No space", ignoreCase = true) == true ->
                            "Your phone is out of storage space. Free some up and try again."
                        else -> e.toUserMessage()
                    }
                    failed[id] = Retryable(label, fileName, mime, request, expected)
                    if (failed.size > 8) failed.keys.minOrNull()?.let { failed.remove(it) }
                    post(app, id, failedNotification(app, id, fileName, why))
                    toastIfNoNotification(app, "Download failed: $why")
                }
            } finally {
                calls.remove(id)
                jobs.remove(id)
                _active.update { list -> list.filterNot { it.id == id } }
            }
        }
    }

    private class Refused(message: String) : Exception(message)

    /** Why GitHub said no, in words: repository access, a missing permission, or both. */
    private fun refusal(response: Response): String {
        val text = runCatching { response.peekBody(4096).string() }.getOrNull().orEmpty()
        val detail = runCatching { Json.parseToJsonElement(text).jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        val denial = AccessDiagnosis.explain(response.code, response.request.url.encodedPath, detail) { name -> response.header(name) }
        return denial?.message ?: "GitHub returned ${response.code}"
    }

    // ---------- Notifications ----------

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress of ZIPs and release files GitPlay is saving to your Downloads folder."
                setShowBadge(false)
            },
        )
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() is checked first
    private fun post(c: Context, id: Int, n: Notification) {
        val nm = NotificationManagerCompat.from(c)
        if (nm.areNotificationsEnabled()) nm.notify(NOTIFICATION_BASE + id, n)
    }

    private fun cancelNotification(c: Context, id: Int) = NotificationManagerCompat.from(c).cancel(NOTIFICATION_BASE + id)

    private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 10, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** The system Downloads app: the file is there too, so this always has something to open. */
    private fun openSystemDownloads(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 11, Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progressNotification(c: Context, id: Int, name: String, read: Long, total: Long, bps: Long = 0): Notification {
        val known = total > 0
        val percent = if (known) ((read * 100) / total).toInt().coerceIn(0, 100) else 0
        val text = com.gitplay.app.ui.components.transferLine(read, total, bps)
        return NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(name)
            .setContentText(text)
            .setProgress(100, percent, !known)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp(c))
            .addAction(0, "Cancel", NotificationActionReceiver.cancelDownload(c, id))
            .build()
    }

    private fun doneNotification(c: Context, name: String, size: Long): Notification =
        NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(name)
            .setContentText("Download complete · ${formatSize(size)} · Downloads/GitPlay")
            .setAutoCancel(true)
            .setContentIntent(openSystemDownloads(c))
            .build()

    private fun failedNotification(c: Context, id: Int, name: String, why: String): Notification =
        NotificationCompat.Builder(c, CHANNEL)
            .addAction(0, "Try again", com.gitplay.app.notify.NotificationActionReceiver.retryDownload(c, id))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("Couldn’t download $name")
            .setContentText(why.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(why))
            .setAutoCancel(true)
            .setContentIntent(openApp(c))
            .build()

    // ---------- Writing the file ----------

    private fun write(c: Context, name: String, mime: String, copy: (OutputStream) -> Long): Pair<Uri, Long> {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GitPlay")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = checkNotNull(c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
            try {
                val size = checkNotNull(c.contentResolver.openOutputStream(uri)).use(copy)
                c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                return uri to size
            } catch (e: Exception) {
                c.contentResolver.delete(uri, null, null) // never leave a half-written file behind
                throw e
            }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "GitPlay").apply { mkdirs() }
        var file = File(dir, name)
        var n = 1
        while (file.exists()) { // older Android would overwrite; keep both, like newer versions do
            file = File(dir, name.substringBeforeLast('.', name) + " ($n)" + name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" })
            n++
        }
        val size = try {
            file.outputStream().use(copy)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        var scanned: Uri? = null
        val done = java.util.concurrent.CountDownLatch(1)
        MediaScannerConnection.scanFile(c, arrayOf(file.path), arrayOf(mime)) { _, u -> scanned = u; done.countDown() }
        done.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return (scanned ?: Uri.fromFile(file)) to size
    }

    fun askedForNotifications(c: Context) = prefs(c).getBoolean("asked_notifications", false)
    fun markAskedForNotifications(c: Context) = prefs(c).edit().putBoolean("asked_notifications", true).apply()
}

private class ZipRequest(val owner: String, val repo: String, val ref: String)
private class AssetRequest(val owner: String, val repo: String, val asset: GhAsset)
private class FileRequest(val owner: String, val repo: String, val path: String, val ref: String?)

/**
 * Wraps a download action with what Android needs first: storage permission on Android 9 and older, and (once) the
 * notification permission on Android 13+ so progress can show. Downloading still works if notifications are refused.
 */
@Composable
private fun <T> rememberGuarded(start: (Context, T) -> Unit): (T) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<T?>(null) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val item = pending
        pending = null
        if (item != null) start(context, item)
    }
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val item = pending
        pending = null
        if (ok && item != null) start(context, item)
        else if (!ok) Toast.makeText(
            context,
            "GitPlay needs storage permission to save files to Downloads. Allow it in Settings › Apps › GitPlay › Permissions.",
            Toast.LENGTH_LONG,
        ).show()
    }
    return { item ->
        if (Build.VERSION.SDK_INT < 29 &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = item
            askStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !Downloads.askedForNotifications(context)
        ) {
            Downloads.markAskedForNotifications(context)
            pending = item
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            start(context, item)
        }
    }
}

/** Returns a "Download ZIP" action: (owner, repo, ref). */
@Composable
fun rememberDownloader(): (String, String, String) -> Unit {
    val run = rememberGuarded<ZipRequest> { c, r -> Downloads.start(c, r.owner, r.repo, r.ref) }
    return { owner, repo, ref -> run(ZipRequest(owner, repo, ref)) }
}

/** Returns a "download this release file" action: (owner, repo, asset). Saves to Downloads/GitPlay instead of opening a browser. */
@Composable
fun rememberAssetDownloader(): (String, String, GhAsset) -> Unit {
    val run = rememberGuarded<AssetRequest> { c, r -> Downloads.startAsset(c, r.owner, r.repo, r.asset) }
    return { owner, repo, asset -> run(AssetRequest(owner, repo, asset)) }
}

/** Returns a "download this file" action: (owner, repo, path, ref). Saves to Downloads/GitPlay like every other download. */
@Composable
fun rememberFileDownloader(): (String, String, String, String?) -> Unit {
    val run = rememberGuarded<FileRequest> { c, r -> Downloads.startFile(c, r.owner, r.repo, r.path, r.ref) }
    return { owner, repo, path, ref -> run(FileRequest(owner, repo, path, ref)) }
}

/**
 * Asks once for the notification permission (Android 13+) so progress can show, then runs [action].
 * Uploads use this; they don't need storage permission. Refusing still lets the upload run.
 */
@Composable
fun rememberNotificationAsk(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val action = pending
        pending = null
        action?.invoke()
    }
    return { action ->
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !Downloads.askedForNotifications(context)
        ) {
            Downloads.markAskedForNotifications(context)
            pending = action
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }
}

/**
 * The little arrow next to the bell on Home while something moves. Down for a download, up for an upload (both, side by
 * side, when both run). Only arrows: no numbers, no words, no ring. Each slides through its own box and fades at both
 * ends. Shows nothing when nothing is moving. Tap opens Files.
 */
@Composable
fun ActiveDownloadsButton(onClick: () -> Unit) {
    val context = LocalContext.current
    val uploader = remember { (context.applicationContext as GitPlayApp).container.releaseUploader }
    val downloading by Downloads.active.collectAsStateWithLifecycle()
    val sending by uploader.jobs.collectAsStateWithLifecycle()
    val down = downloading.isNotEmpty()
    val up = sending.any { it.stage == com.gitplay.app.data.upload.AssetStage.UPLOADING || it.stage == com.gitplay.app.data.upload.AssetStage.QUEUED }
    if (!down && !up) return
    val transition = rememberInfiniteTransition(label = "transfer arrow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1100, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val size = if (down && up) 20.dp else 24.dp
    IconButton(onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (down) MovingArrow(phase, up = false, size = size, description = "Downloading. Open Files")
            if (up) MovingArrow(phase, up = true, size = size, description = "Uploading. Open Files")
        }
    }
}

@Composable
private fun MovingArrow(phase: Float, up: Boolean, size: androidx.compose.ui.unit.Dp, description: String) {
    Box(Modifier.size(size).clipToBounds()) {
        Icon(
            painterResource(Ic.ArrowDown),
            contentDescription = description,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val way = if (up) -1f else 1f
                rotationZ = if (up) 180f else 0f
                translationY = way * (phase - 0.5f) * 2f * this.size.height * 0.6f
                alpha = kotlin.math.sin(Math.PI.toFloat() * phase).coerceIn(0f, 1f)
            },
        )
    }
}
