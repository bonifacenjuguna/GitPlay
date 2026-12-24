package com.gitplay.app.ui.files

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gitplay.app.data.inspect.FileInspect
import com.gitplay.app.data.inspect.FileKind
import com.gitplay.app.data.upload.ArchiveEngine
import com.gitplay.app.data.upload.ArchiveEntry
import com.gitplay.app.data.upload.ArchiveSpec
import com.gitplay.app.data.upload.PasswordNeeded
import com.gitplay.app.ui.components.*
import com.gitplay.app.ui.theme.MonoFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_ENTRY_BYTES = 24 * 1024 * 1024
private const val MAX_HEX_ROWS = 65_536

/** One thing being looked at: the file itself, or a file opened from inside an archive (which may be an archive too). */
private class Level(val name: String, val bytes: ByteArray) {
    // What the person was doing in an archive list, kept while they look at one of its files.
    var entries by mutableStateOf<List<ArchiveEntry>?>(null)
    var password by mutableStateOf<CharArray?>(null)
    var query by mutableStateOf("")
    val list = LazyListState()
}

/** Shows any file that isn't plain source code: archives, documents, media, databases, programs, and raw bytes. */
@Composable
fun AnyFileViewer(name: String, bytes: ByteArray, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val root = remember(name, bytes) { Level(name, bytes) }
    val inside = remember(root) { mutableStateListOf<Level>() }
    val level = inside.lastOrNull() ?: root
    BackHandler(enabled = inside.isNotEmpty()) { inside.removeAt(inside.lastIndex) }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inside.isNotEmpty()) {
                IconButton(onClick = { inside.removeAt(inside.lastIndex) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the archive") }
            }
            Text(
                if (inside.isEmpty()) formatSize(level.bytes.size.toLong()) else level.name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { openWithApp(context, level.name, level.bytes) }) { Text("Open with…") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(level) { Content(level) { inside.add(it) } }
        }
    }
}

@Composable
private fun Content(level: Level, open: (Level) -> Unit) {
    val bytes = level.bytes
    val name = level.name
    val kind = remember(level) { FileInspect.kindOf(name, bytes) }
    val image by produceState<Pair<Boolean, Bitmap?>>(false to null, level) {
        value = true to withContext(Dispatchers.Default) {
            if (kind == FileKind.OTHER) runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() else null
        }
    }
    if (!image.first) return LoadingState(label = "Reading $name…")
    val bitmap = image.second
    if (bitmap != null) {
        return Image(bitmap.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
    when (kind) {
        FileKind.ARCHIVE -> ArchiveView(level, open)
        FileKind.PDF -> PdfView(level)
        FileKind.AUDIO, FileKind.VIDEO -> MediaView(level, video = kind == FileKind.VIDEO)
        FileKind.FONT -> FontView(level)
        FileKind.SQLITE -> Report(level, "Database") { context -> sqliteReport(context.cacheDir, bytes) }
        FileKind.DOCUMENT -> Report(level, "Text") { FileInspect.documentText(name, bytes) }
        FileKind.CLASS -> Report(level, "Class") { FileInspect.classReport(bytes) }
        FileKind.DEX -> Report(level, "Classes") { FileInspect.dexReport(bytes) }
        FileKind.ANDROID_XML -> Report(level, "XML") { FileInspect.androidXml(bytes) }
        FileKind.ELF -> Report(level, "Info") { FileInspect.elfReport(bytes) + "\n" + FileInspect.strings(bytes).joinToString("\n") }
        FileKind.PE -> Report(level, "Info") { FileInspect.peReport(bytes) + "\n" + FileInspect.strings(bytes).joinToString("\n") }
        FileKind.OTHER -> {
            val wide = remember(level) { FileInspect.utf16Text(bytes) }
            if (wide != null || !FileInspect.isBinary(bytes)) {
                Report(level, "Text") { wide ?: String(bytes, Charsets.UTF_8) }
            } else {
                Report(level, null) { "" }
            }
        }
    }
}

// ----- Text, strings and hex -----

/** A readable report (when [title] isn't null) with the file's strings and raw bytes one tap away. */
@Composable
private fun Report(level: Level, title: String?, build: (android.content.Context) -> String) {
    val context = LocalContext.current
    val tabs = remember(level) { listOfNotNull(title, "Strings", "Hex") }
    var tab by remember(level) { mutableStateOf(tabs.first()) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEach { FilterChip(selected = tab == it, onClick = { tab = it }, label = { Text(it) }) }
        }
        when (tab) {
            "Hex" -> HexView(level.bytes)
            "Strings" -> Lines(level, "strings") { FileInspect.strings(level.bytes).joinToString("\n").ifEmpty { "No readable text found." } }
            else -> Lines(level, "report") {
                try {
                    build(context).ifBlank { "There is no text in this file." }
                } catch (e: Throwable) {
                    "Couldn’t read this file (it may be damaged or protected). Try the Strings or Hex tab."
                }
            }
        }
    }
}

@Composable
private fun Lines(level: Level, key: String, build: () -> String) {
    val lines by produceState<List<String>?>(null, level, key) {
        value = withContext(Dispatchers.Default) {
            build().lineSequence().flatMap { if (it.length <= 2000) sequenceOf(it) else it.chunked(2000).asSequence() }
                .take(20_000).toList()
        }
    }
    val shown = lines ?: return LoadingState()
    SelectionContainer {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(ScreenPadding)) {
            items(shown) { Text(it, fontFamily = MonoFont, fontSize = 12.sp, lineHeight = 18.sp) }
        }
    }
}

@Composable
private fun HexView(bytes: ByteArray) {
    val rows = minOf((bytes.size + 15) / 16, MAX_HEX_ROWS)
    SelectionContainer {
        LazyColumn(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).width(640.dp), contentPadding = PaddingValues(ScreenPadding)) {
            items(rows) { Text(FileInspect.hexRow(bytes, it), fontFamily = MonoFont, fontSize = 11.sp, softWrap = false) }
            if (bytes.size > MAX_HEX_ROWS * 16) {
                item { Text("Only the first ${formatSize(MAX_HEX_ROWS * 16L)} is shown.", style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

// ----- Archives -----

@Composable
private fun ArchiveView(level: Level, open: (Level) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember(level) { mutableStateOf<String?>(null) }
    var locked by remember(level) { mutableStateOf<PasswordNeeded?>(null) }
    var opening by remember(level) { mutableStateOf<String?>(null) }
    var typed by remember(level) { mutableStateOf("") }
    var attempt by remember(level) { mutableIntStateOf(0) }

    suspend fun <T> withArchive(block: (ArchiveSpec, () -> Unit) -> T): T = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        val file = tempFile(context.cacheDir, level.name, level.bytes)
        try {
            val format = ArchiveEngine.detect(file, level.name) ?: error("Not an archive GitPlay can open")
            block(ArchiveSpec(file, format, level.name, level.password)) { job.ensureActive() }
        } finally {
            file.delete()
        }
    }

    LaunchedEffect(level, attempt) {
        if (level.entries != null) return@LaunchedEffect
        try {
            level.entries = withArchive { spec, check -> ArchiveEngine.list(spec, check) }.sortedBy { it.name.lowercase() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PasswordNeeded) {
            locked = e
        } catch (e: Throwable) {
            problem = e.message ?: "Couldn’t read this archive."
        }
    }

    fun openEntry(entry: ArchiveEntry) {
        if (opening != null) return
        opening = entry.name
        scope.launch {
            try {
                val data = withArchive { spec, check -> ArchiveEngine.read(spec, entry.ordinal, MAX_ENTRY_BYTES, check) }
                open(Level(entry.name.substringAfterLast('/'), data).also { it.password = level.password })
            } catch (e: CancellationException) {
                throw e
            } catch (e: PasswordNeeded) {
                locked = e
            } catch (e: Throwable) {
                android.widget.Toast.makeText(context, e.message ?: "Couldn’t open that file", android.widget.Toast.LENGTH_LONG).show()
            } finally {
                opening = null
            }
        }
    }

    val lock = locked
    val entries = level.entries
    when {
        lock != null -> Column(Modifier.fillMaxSize().padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (lock.wrong) "That password didn’t work." else "This archive needs a password.")
            OutlinedTextField(
                typed, { typed = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            )
            Button(enabled = typed.isNotEmpty(), onClick = { level.password = typed.toCharArray(); locked = null; attempt++ }) { Text("Unlock") }
        }
        // Not an archive after all (or one we can't open): the bytes are still worth a look.
        problem != null -> Column(Modifier.fillMaxSize()) {
            Text(problem.orEmpty(), Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
            Report(level, null) { "" }
        }
        entries == null -> LoadingState(label = "Listing ${level.name}…")
        else -> {
            val found = remember(entries, level.query) {
                if (level.query.isBlank()) entries else entries.filter { it.name.contains(level.query.trim(), ignoreCase = true) }
            }
            Column(Modifier.fillMaxSize()) {
                OutlinedTextField(
                    level.query, { level.query = it }, singleLine = true,
                    placeholder = { Text("Search ${entries.size} files") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
                    shape = MaterialTheme.shapes.large,
                )
                if (opening != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                LazyColumn(Modifier.fillMaxSize(), state = level.list) {
                    items(found) { entry ->
                        ListItem(
                            headlineContent = { Text(entry.name.substringAfterLast('/')) },
                            supportingContent = {
                                val folder = entry.name.substringBeforeLast('/', "")
                                val size = if (entry.size >= 0) formatSize(entry.size) else ""
                                Text(listOf(folder, size).filter { it.isNotEmpty() }.joinToString(" · "))
                            },
                            leadingContent = { Icon(painterResource(Ic.File), null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { openEntry(entry) },
                        )
                    }
                }
            }
        }
    }
}

// ----- PDF -----

/** [PdfRenderer] allows one open page at a time and must not be used after closing, so every call is locked. */
private class Pdf(private val file: File) {
    private val renderer = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).let { PdfRenderer(it) }
    private var closed = false
    val pages = renderer.pageCount

    @Synchronized
    fun render(index: Int, width: Int): Bitmap? {
        if (closed) return null
        return renderer.openPage(index).use { page ->
            val height = (width.toLong() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(1, 4096)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(android.graphics.Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        renderer.close()
        file.delete()
    }
}

@Composable
private fun PdfView(level: Level) {
    val context = LocalContext.current
    val pdf = remember(level) { runCatching { Pdf(tempFile(context.cacheDir, level.name, level.bytes)) }.getOrNull() }
    DisposableEffect(pdf) { onDispose { pdf?.close() } }
    if (pdf == null) {
        return MessageState(
            icon = painterResource(Ic.File),
            title = "Can’t render this PDF",
            message = "It may be password-protected or damaged. Try Open with… above.",
        )
    }
    val width = context.resources.displayMetrics.widthPixels.coerceAtMost(1600)
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pdf.pages) { index ->
            val page by produceState<Bitmap?>(null, pdf, index) {
                value = withContext(Dispatchers.Default) { runCatching { pdf.render(index, width) }.getOrNull() }
            }
            val bitmap = page
            if (bitmap == null) {
                Box(Modifier.fillMaxWidth().height(420.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                Image(bitmap.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            }
        }
    }
}

// ----- Audio and video -----

@Composable
private fun MediaView(level: Level, video: Boolean) {
    val context = LocalContext.current
    val file = remember(level) { tempFile(context.cacheDir, level.name, level.bytes) }
    var player by remember(level) { mutableStateOf<VideoView?>(null) }
    var duration by remember(level) { mutableIntStateOf(0) }
    var position by remember(level) { mutableIntStateOf(0) }
    var playing by remember(level) { mutableStateOf(false) }
    var failed by remember(level) { mutableStateOf(false) }
    DisposableEffect(level) {
        onDispose {
            player?.stopPlayback()
            file.delete()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            player?.let { position = it.currentPosition; playing = it.isPlaying }
            delay(300)
        }
    }
    Column(Modifier.fillMaxSize().padding(ScreenPadding), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setOnPreparedListener { duration = it.duration; seekTo(1) }
                    setOnErrorListener { _, _, _ -> failed = true; true }
                    setVideoPath(file.absolutePath)
                    player = this
                }
            },
            modifier = if (video) Modifier.weight(1f).fillMaxWidth() else Modifier.size(1.dp),
        )
        if (failed) {
            Text("This phone can’t play this format. Try Open with… above.", color = MaterialTheme.colorScheme.error)
        } else {
            if (!video) Text(level.name, style = MaterialTheme.typography.titleMedium)
            Slider(
                value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
                onValueChange = { position = it.toInt(); player?.seekTo(it.toInt()) },
                valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            )
            Text("${clock(position)} / ${clock(duration)}", style = MaterialTheme.typography.labelMedium)
            Button(onClick = { player?.let { if (it.isPlaying) it.pause() else it.start(); playing = it.isPlaying } }) {
                Text(if (playing) "Pause" else "Play")
            }
        }
    }
}

private fun clock(ms: Int): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

// ----- Fonts -----

@Composable
private fun FontView(level: Level) {
    val context = LocalContext.current
    val family = remember(level) {
        runCatching {
            val file = tempFile(context.cacheDir, level.name, level.bytes)
            try {
                FontFamily(Typeface.createFromFile(file))
            } finally {
                file.delete()
            }
        }.getOrNull()
    }
    if (family == null) return Report(level, null) { "" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("ABCDEFGHIJKLMNOPQRSTUVWXYZ\nabcdefghijklmnopqrstuvwxyz\n0123456789 !?&@#%$", fontFamily = family, fontSize = 24.sp, lineHeight = 34.sp)
        listOf(12, 18, 28, 40).forEach {
            Text("The quick brown fox jumps over the lazy dog", fontFamily = family, fontSize = it.sp, lineHeight = (it * 1.35f).sp)
        }
    }
}

// ----- Databases -----

/** The tables of a SQLite database with their columns, row counts and first rows. Reads a temporary copy. */
private fun sqliteReport(cacheDir: File, bytes: ByteArray): String {
    val file = tempFile(cacheDir, "data.db", bytes)
    try {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            fun quoted(name: String) = "\"" + name.replace("\"", "\"\"") + "\""
            val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type IN ('table','view') ORDER BY name", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            return buildString {
                appendLine("${tables.size} tables and views")
                for (table in tables.take(100)) {
                    appendLine()
                    appendLine("── $table ──")
                    runCatching {
                        val columns = db.rawQuery("PRAGMA table_info(${quoted(table)})", null).use { c ->
                            buildList { while (c.moveToNext()) add("${c.getString(1)} ${c.getString(2).orEmpty()}".trim()) }
                        }
                        appendLine(columns.joinToString(", "))
                        db.rawQuery("SELECT COUNT(*) FROM ${quoted(table)}", null).use { if (it.moveToFirst()) appendLine("${it.getLong(0)} rows") }
                        db.rawQuery("SELECT * FROM ${quoted(table)} LIMIT 20", null).use { c ->
                            while (c.moveToNext()) {
                                appendLine(
                                    (0 until c.columnCount).joinToString(" | ") { i ->
                                        if (c.getType(i) == Cursor.FIELD_TYPE_BLOB) "<${c.getBlob(i).size} bytes>"
                                        else c.getString(i)?.take(120) ?: "NULL"
                                    },
                                )
                            }
                        }
                    }.onFailure { appendLine("(couldn’t read this one)") }
                }
            }
        }
    } finally {
        file.delete()
    }
}

/** A throwaway copy on disk, for the Android readers that only accept files. The caller deletes it. */
private fun tempFile(cacheDir: File, name: String, bytes: ByteArray): File {
    val ext = FileInspect.extension(name).filter { it.isLetterOrDigit() }.take(8)
    val dir = File(cacheDir, "viewer").apply { mkdirs() }
    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
    return File.createTempFile("view", if (ext.isEmpty()) "" else ".$ext", dir).also { it.writeBytes(bytes) }
}
