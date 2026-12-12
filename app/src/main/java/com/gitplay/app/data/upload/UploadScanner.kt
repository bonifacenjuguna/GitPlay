package com.gitplay.app.data.upload

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Reads files, folders and archives from the phone. Everything here blocks, so call it from Dispatchers.IO. */
object UploadScanner {

    private class Capped(val bytes: ByteArray?, val size: Long)

    /**
     * Reads the whole stream, but keeps the bytes only while they stay under the per-file limit (it still counts the rest).
     * Gives up as soon as more than [budget] bytes have gone by, so one huge file cannot keep the phone busy for minutes.
     */
    private fun readCapped(input: InputStream, budget: Long = Long.MAX_VALUE, tooBig: String = "That’s too much for a phone."): Capped {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        var keep = true
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > budget) throw ScanFailure(tooBig)
            if (keep) {
                if (total > UploadRules.MAX_FILE_BYTES) {
                    keep = false
                    out.reset()
                } else {
                    out.write(buffer, 0, n)
                }
            }
        }
        return Capped(if (keep) out.toByteArray() else null, total)
    }

    private fun entryOf(path: String, capped: Capped, key: String) = ScannedEntry(
        path = path,
        size = capped.size,
        sha = capped.bytes?.let { UploadRules.gitBlobSha(it) },
        tooLarge = capped.bytes == null,
        key = key,
    )

    /** Name and size of a picked document, or null when the provider gives no usable name. */
    fun describe(cr: ContentResolver, uri: Uri): Pair<String, Long>? {
        var name: String? = null
        var size = -1L
        runCatching {
            cr.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0) name = c.getString(n)
                    if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                }
            }
        }
        val resolved = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: return null
        return resolved to size
    }

    fun folderName(cr: ContentResolver, treeUri: Uri): String {
        val root = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        return describe(cr, root)?.first?.takeIf { it.isNotBlank() }
            ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast(':').substringAfterLast('/').ifBlank { "folder" }
    }

    /** One plain file (this also covers an archive that is uploaded as a file). */
    suspend fun scanSingle(cr: ContentResolver, uri: Uri, name: String): ScanResult {
        currentCoroutineContext().ensureActive()
        val capped = try {
            cr.openInputStream(uri)?.use { readCapped(it) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } ?: throw ScanFailure("Couldn’t read “$name”.")
        val clean = UploadRules.splitPath(name)?.lastOrNull() ?: "file"
        return ScanResult(listOf(entryOf(clean, capped, uri.toString())))
    }

    // ---------------------------------------------------------------- archives

    /**
     * Copies a picked archive into [dest] on the phone. 7z and RAR need to jump around inside the file, which a content
     * URI cannot always do, and it also means committing later does not depend on the original still being readable.
     */
    suspend fun stageArchive(cr: ContentResolver, uri: Uri, dest: File, expectedSize: Long) {
        currentCoroutineContext().ensureActive()
        dest.parentFile?.mkdirs()
        if (expectedSize > 0 && dest.parentFile != null && dest.parentFile!!.usableSpace < expectedSize + 16L * 1024 * 1024) {
            throw ScanFailure("Not enough free space on the phone to open this archive (it needs about ${expectedSize / (1024 * 1024) + 1} MB).")
        }
        try {
            val input = cr.openInputStream(uri) ?: throw ScanFailure("Couldn’t open this archive.")
            input.use { src ->
                dest.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var calls = 0
                    while (true) {
                        val n = src.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        if ((++calls and 63) == 0) currentCoroutineContext().ensureActive()
                    }
                }
            }
        } catch (e: IOException) {
            dest.delete()
            throw ScanFailure(
                if (e.message.orEmpty().contains("space", ignoreCase = true)) "The phone ran out of free space while opening this archive."
                else "Couldn’t read this archive.",
            )
        } catch (e: SecurityException) {
            dest.delete()
            throw ScanFailure("Couldn’t read this archive.")
        }
    }

    /** Works out what the staged file really is: the format, decided from its content. */
    fun detectArchive(file: File, name: String): ArchiveFormat =
        ArchiveEngine.detect(file, name) ?: throw ScanFailure("This doesn’t look like an archive GitPlay can open.")

    /** Lists and fingerprints every file in a staged archive without unpacking anything to disk. */
    suspend fun scanArchive(file: File, name: String, password: String?, onProgress: (Int) -> Unit): ScanResult {
        val ctx = currentCoroutineContext()
        val spec = ArchiveSpec(file, detectArchive(file, name), name, password?.toCharArray())
        return ArchiveEngine.scan(spec, { ctx.ensureActive() }, onProgress)
    }

    /**
     * Unpacks only the entries named in [keys] into [dir] (one pass over the archive) and returns key -> file.
     * Called when the person commits, for the files that actually changed.
     */
    suspend fun extractArchiveEntries(
        file: File,
        name: String,
        password: String?,
        keys: Set<String>,
        dir: File,
        onFile: () -> Unit,
    ): Map<String, File> {
        val ctx = currentCoroutineContext()
        val spec = ArchiveSpec(file, detectArchive(file, name), name, password?.toCharArray())
        return ArchiveEngine.extract(spec, keys, dir, { ctx.ensureActive() }, onFile)
    }

    // ---------------------------------------------------------------- folder

    /** Walks a folder picked with the system folder picker. `.git` and `node_modules` are not entered. */
    suspend fun scanFolder(cr: ContentResolver, treeUri: Uri, onProgress: (Int) -> Unit): ScanResult {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val entries = ArrayList<ScannedEntry>()
        var ignored = 0
        var expanded = 0L
        val stack = ArrayDeque<Pair<String, List<String>>>()
        stack.addLast(rootId to emptyList())
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (docId, parent) = stack.removeLast()
            val children = ArrayList<Triple<String, String, Boolean>>()
            try {
                cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId), columns, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        children += Triple(
                            c.getString(0).orEmpty(),
                            c.getString(1).orEmpty(),
                            c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                        )
                    }
                }
            } catch (e: Exception) {
                throw ScanFailure("Couldn’t open the folder “${parent.lastOrNull() ?: "folder"}”.")
            }
            for ((childId, rawName, isDir) in children) {
                val clean = UploadRules.splitPath(rawName)
                if (clean == null || clean.size != 1 || UploadRules.ignoredOnScan(clean)) { ignored++; continue }
                val segments = parent + clean[0]
                if (isDir) {
                    stack.addLast(childId to segments)
                    continue
                }
                if (entries.size >= UploadRules.MAX_FILES) {
                    throw ScanFailure("This folder has more than ${UploadRules.MAX_FILES} files. Pick a smaller folder or zip it.")
                }
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                val capped = try {
                    cr.openInputStream(uri)?.use {
                        readCapped(it, UploadRules.MAX_ZIP_EXPANDED_BYTES - expanded, "This folder is larger than 400 MB, which is too much for a phone.")
                    }
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                } ?: throw ScanFailure("Couldn’t read “${segments.joinToString("/")}”. If it is only stored in the cloud, download it first.")
                expanded += capped.size
                if (expanded > UploadRules.MAX_ZIP_EXPANDED_BYTES) throw ScanFailure("This folder is larger than 400 MB, which is too much for a phone.")
                entries += entryOf(segments.joinToString("/"), capped, uri.toString())
                onProgress(entries.size)
            }
        }
        entries.sortBy { it.path.lowercase() }
        return ScanResult(entries, ignored)
    }

    fun readUri(cr: ContentResolver, uri: Uri): ByteArray {
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Couldn’t read the file.")
        return bytes
    }
}
