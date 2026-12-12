package com.gitplay.app.ui.downloads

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
data class ActiveDownload(val id: Int, val key: String, val name: String, val read: Long, val total: Long) {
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

    const val CHANNEL = "downloads"
    private const val NOTIFICATION_BASE = 0x67710000

    private fun prefs(c: Context) = c.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    fun list(c: Context): List<Download> {
        val a = JSONArray(prefs(c).getString("items", "[]"))
        return List(a.length()) {
            a.getJSONObject(it).run { Download(getString("n"), getString("u"), getLong("b"), getLong("t"), optString("m", "application/zip")) }
        }
    }

    @Synchronized
    private fun save(c: Context, items: List<Download>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("n", it.name).put("u", it.uri).put("b", it.bytes).put("t", it.at).put("m", it.mime)) }
        prefs(c).edit().putString("items", a.toString()).apply()
    }

    fun delete(c: Context, d: Download) {
        runCatching { c.contentResolver.delete(Uri.parse(d.uri), null, null) }
        save(c, list(c) - d)
    }

    fun cancel(id: Int) {
        calls[id]?.cancel()
        jobs[id]?.cancel()
    }

    // ---------- Starting a download ----------

    /** A repository as a ZIP. */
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

    private val NO_STORE = CacheControl.Builder().noStore().noCache().build()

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
        toast(app, "Downloading $label…")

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
                                    _active.update { list -> list.map { if (it.id == id) it.copy(read = read, total = total) else it } }
                                    post(app, id, progressNotification(app, id, fileName, read, total))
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
                    val why = (e as? Refused)?.message ?: e.message ?: "Something went wrong."
                    post(app, id, failedNotification(app, fileName, why))
                    toast(app, "Download failed: $why")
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

    private fun progressNotification(c: Context, id: Int, name: String, read: Long, total: Long): Notification {
        val known = total > 0
        val percent = if (known) ((read * 100) / total).toInt().coerceIn(0, 100) else 0
        val text = if (known) "$percent% · ${formatSize(read)} of ${formatSize(total)}" else "${formatSize(read)} downloaded"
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

    private fun failedNotification(c: Context, name: String, why: String): Notification =
        NotificationCompat.Builder(c, CHANNEL)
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

/**
 * The little arrow next to the bell on Home while something downloads. Only an arrow: no numbers, no words, no ring.
 * It slides down through its own box and fades at both ends. Shows nothing when there are no downloads.
 */
@Composable
fun ActiveDownloadsButton(onClick: () -> Unit) {
    val active by Downloads.active.collectAsStateWithLifecycle()
    if (active.isEmpty()) return
    val transition = rememberInfiniteTransition(label = "download arrow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1100, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    IconButton(onClick = onClick) {
        Box(Modifier.size(24.dp).clipToBounds()) {
            Icon(
                painterResource(Ic.ArrowDown),
                contentDescription = "Downloading. Open Downloads",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    translationY = (phase - 0.5f) * 2f * size.height * 0.6f
                    alpha = kotlin.math.sin(Math.PI.toFloat() * phase).coerceIn(0f, 1f)
                },
            )
        }
    }
}

/** "repo-main-1765480000.zip" -> "repo-main": the file name without the timestamp the app adds. */
private fun titleOf(name: String): String =
    if (name.endsWith(".zip") && Regex("-\\d{9,}\\.zip$").containsMatchIn(name)) name.removeSuffix(".zip").replace(Regex("-\\d{9,}$"), "") else name

@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(Downloads.list(context)) }
    var confirm by remember { mutableStateOf<Download?>(null) }
    val running by Downloads.active.collectAsStateWithLifecycle()
    LaunchedEffect(running.size) { items = Downloads.list(context) } // a download just finished: show it at once
    LaunchedEffect(Unit) { while (true) { delay(1500); items = Downloads.list(context) } }

    fun open(d: Download) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), d.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        }
    }

    fun share(d: Download) {
        val send = Intent(Intent.ACTION_SEND).setType(d.mime)
            .putExtra(Intent.EXTRA_STREAM, Uri.parse(d.uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(send, d.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    confirm?.let { d ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete this file?") },
            text = { Text("“${titleOf(d.name)}” will be removed from your phone.") },
            confirmButton = {
                TextButton(onClick = { Downloads.delete(context, d); items = Downloads.list(context); confirm = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar(title = "Downloads", onBack = onBack) },
    ) { pad ->
        if (items.isEmpty() && running.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                MessageState(
                    painterResource(Ic.Download),
                    "No downloads yet",
                    "Open a repository and choose Download ZIP from its menu, or tap a file under a release.",
                )
            }
        } else {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(running, key = { "running-${it.id}" }) { r ->
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FileTypeIcon(r.name, isDir = false, size = 32.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(titleOf(r.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val f = r.fraction
                                if (f != null) LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
                                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    if (f != null) "${(f * 100).toInt()}% · ${formatSize(r.read)} of ${formatSize(r.total)}" else "${formatSize(r.read)} downloaded",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { Downloads.cancel(r.id) }) { Text("Cancel") }
                        }
                    }
                }
                item(key = "summary") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                        Text(
                            "${items.size} ${if (items.size == 1) "file" else "files"} · ${formatSize(items.sumOf { it.bytes })}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Mono("Downloads/GitPlay")
                    }
                }
                items(items, key = { it.uri }) { d ->
                    Surface(
                        onClick = { open(d) },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FileTypeIcon(d.name, isDir = false, size = 32.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(titleOf(d.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatSize(d.bytes)} · ${android.text.format.DateUtils.getRelativeTimeSpanString(d.at)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { share(d) }) {
                                Icon(painterResource(Ic.Share), "Share", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { confirm = d }) {
                                Icon(Icons.Default.Delete, "Delete", Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
