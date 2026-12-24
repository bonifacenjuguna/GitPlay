package com.gitplay.app.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

private fun mimeOf(name: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

/** Opens Android's share sheet with one or more files, so any app on the phone can receive them. */
fun shareUris(context: Context, uris: List<Uri>, names: List<String>, title: String) {
    if (uris.isEmpty()) return
    val types = names.map { mimeOf(it) }.distinct()
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    send.type = types.singleOrNull() ?: "*/*"
    // The read grant follows the clip data, which is what covers every file of a multiple share.
    send.clipData = ClipData.newRawUri(title, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(context, "No app can receive this", Toast.LENGTH_SHORT).show() }
}

/** Hands a copy of the file to whichever app on the phone can open it. */
fun openWithApp(context: Context, name: String, bytes: ByteArray) {
    runCatching {
        val file = sharedCopy(context, name, bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(file.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(view, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(context, "Couldn’t open the file", Toast.LENGTH_SHORT).show() }
}

private fun sharedCopy(context: Context, name: String, bytes: ByteArray): File {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    // Old copies are cleared after a day; the receiving app has read them by then.
    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
    return File(dir, name.substringAfterLast('/').ifBlank { "file" }).also { it.writeBytes(bytes) }
}

/** Shares bytes that aren't a file on the phone yet (a file in a repository, say) through a temporary copy. */
fun shareBytes(context: Context, name: String, bytes: ByteArray) {
    runCatching {
        val file = sharedCopy(context, name, bytes)
        shareUris(context, listOf(FileProvider.getUriForFile(context, context.packageName + ".share", file)), listOf(file.name), file.name)
    }.onFailure { Toast.makeText(context, "Couldn’t share the file", Toast.LENGTH_SHORT).show() }
}
