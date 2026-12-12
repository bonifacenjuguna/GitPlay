package com.gitplay.app.ui.downloads

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.Alignment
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
import com.gitplay.app.GitPlayApp
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.Mono
import com.gitplay.app.ui.components.formatSize
import com.gitplay.app.ui.components.ScreenPadding
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.*
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class Download(val name: String, val uri: String, val bytes: Long, val at: Long)

/** Saves repository ZIPs to the public Downloads/GitPlay folder, which survives uninstalling the app. */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun prefs(c: Context) = c.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    fun list(c: Context): List<Download> {
        val a = JSONArray(prefs(c).getString("items", "[]"))
        return List(a.length()) { a.getJSONObject(it).run { Download(getString("n"), getString("u"), getLong("b"), getLong("t")) } }
    }

    @Synchronized
    private fun save(c: Context, items: List<Download>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("n", it.name).put("u", it.uri).put("b", it.bytes).put("t", it.at)) }
        prefs(c).edit().putString("items", a.toString()).apply()
    }

    fun delete(c: Context, d: Download) {
        runCatching { c.contentResolver.delete(Uri.parse(d.uri), null, null) }
        save(c, list(c) - d)
    }

    fun start(context: Context, owner: String, repo: String, ref: String) {
        val app = context.applicationContext as GitPlayApp
        val name = "$repo-${ref.replace('/', '-')}-${System.currentTimeMillis() / 1000}.zip"
        fun toast(text: String) = scope.launch(Dispatchers.Main) { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
        toast("Downloading $repo…")
        scope.launch {
            try {
                val url = "https://api.github.com".toHttpUrl().newBuilder()
                    .addPathSegments("repos/$owner/$repo/zipball").addPathSegments(ref).build()
                val request = Request.Builder().url(url).cacheControl(CacheControl.Builder().noStore().noCache().build()).build()
                app.container.apiClient.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "GitHub returned ${response.code}" }
                    val body = checkNotNull(response.body)
                    val (uri, size) = write(app, name) { body.byteStream().copyTo(it) }
                    save(app, listOf(Download(name, uri.toString(), size, System.currentTimeMillis())) + list(app))
                }
                toast("Saved to Downloads/GitPlay")
            } catch (e: Exception) {
                toast("Download failed: ${e.message}")
            }
        }
    }

    private fun write(c: Context, name: String, copy: (OutputStream) -> Long): Pair<Uri, Long> {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GitPlay")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = checkNotNull(c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
            try {
                val size = checkNotNull(c.contentResolver.openOutputStream(uri)).use(copy)
                c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                return uri to size
            } catch (e: Exception) {
                c.contentResolver.delete(uri, null, null)
                throw e
            }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "GitPlay").apply { mkdirs() }
        val file = File(dir, name)
        val size = file.outputStream().use(copy)
        var scanned: Uri? = null
        val done = java.util.concurrent.CountDownLatch(1)
        MediaScannerConnection.scanFile(c, arrayOf(file.path), arrayOf("application/zip")) { _, u -> scanned = u; done.countDown() }
        done.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return (scanned ?: Uri.fromFile(file)) to size
    }
}

/** Returns a download action that asks for storage permission first on Android 9 and older. */
@Composable
fun rememberDownloader(): (String, String, String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pending?.let { Downloads.start(context, it.first, it.second, it.third) }
    }
    return { owner, repo, ref ->
        if (Build.VERSION.SDK_INT >= 29 ||
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            Downloads.start(context, owner, repo, ref)
        } else {
            pending = Triple(owner, repo, ref)
            ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

/** "repo-main-1765480000.zip" -> "repo-main": the file name without the timestamp the app adds. */
private fun titleOf(name: String) = name.removeSuffix(".zip").replace(Regex("-\\d{9,}$"), "")

@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(Downloads.list(context)) }
    var confirm by remember { mutableStateOf<Download?>(null) }
    LaunchedEffect(Unit) { while (true) { delay(1500); items = Downloads.list(context) } }

    fun open(d: Download) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), "application/zip")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        }
    }

    fun share(d: Download) {
        val send = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, Uri.parse(d.uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(send, d.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    confirm?.let { d ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete this ZIP?") },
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
        if (items.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                MessageState(
                    painterResource(Ic.Download),
                    "No downloads yet",
                    "Open a repository and choose Download ZIP from its menu.",
                )
            }
        } else {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "summary") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                        Text(
                            "${items.size} ${if (items.size == 1) "ZIP" else "ZIPs"} · ${formatSize(items.sumOf { it.bytes })}",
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
                            FileTypeIcon("archive.zip", isDir = false, size = 32.dp)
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
