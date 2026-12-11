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

@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(Downloads.list(context)) }
    LaunchedEffect(Unit) { while (true) { delay(1500); items = Downloads.list(context) } }

    fun open(d: Download) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(d.uri), "application/zip")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        }
    }

    Scaffold(topBar = { BackTopBar(title = "Downloads", subtitle = "Downloads/GitPlay", onBack = onBack) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (items.isEmpty()) item { Text("Nothing downloaded yet. Use ⋮ → Download ZIP on a repository.", Modifier.padding(ScreenPadding)) }
            items(items, key = { it.uri }) { d ->
                ListItem(
                    headlineContent = { Text(d.name) },
                    supportingContent = {
                        Text("${android.text.format.Formatter.formatShortFileSize(context, d.bytes)} · ${android.text.format.DateUtils.getRelativeTimeSpanString(d.at)}")
                    },
                    trailingContent = { TextButton(onClick = { Downloads.delete(context, d); items = Downloads.list(context) }) { Text("Delete") } },
                    modifier = Modifier.clickable { open(d) },
                )
            }
        }
    }
}
