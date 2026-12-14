package com.gitplay.app.ui.editor

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Unsaved text, copied to the app's private storage a moment after you stop typing, so a crash, a killed app or a restart
 * never costs you your work. One draft per file. A draft is deleted when the text is saved or you choose to discard it,
 * and it never leaves the phone or the app.
 */
object EditorDrafts {
    private fun dir(c: Context): File = File(c.filesDir, "editor-drafts").apply { mkdirs() }

    private fun file(c: Context, uri: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir(c), "$hash.draft")
    }

    /** Writes through a temporary file, so a kill in the middle never leaves a half-written draft. */
    suspend fun write(c: Context, uri: String, text: String) = withContext(Dispatchers.IO) {
        runCatching {
            val target = file(c, uri)
            val tmp = File(target.path + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
        Unit
    }

    /** True when an unsaved draft is waiting for this file. Cheap: only checks that the draft exists. */
    fun has(c: Context, uri: String): Boolean = runCatching { file(c, uri).exists() }.getOrDefault(false)

    suspend fun read(c: Context, uri: String): String? = withContext(Dispatchers.IO) {
        runCatching { file(c, uri).takeIf { it.exists() }?.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun delete(c: Context, uri: String) = withContext(Dispatchers.IO) {
        runCatching { file(c, uri).delete() }
        Unit
    }

    /** A rename that changes the file's Uri (older Android) takes its draft along. */
    suspend fun move(c: Context, from: String, to: String) = withContext(Dispatchers.IO) {
        runCatching {
            val source = file(c, from)
            if (source.exists()) {
                val target = file(c, to)
                target.delete()
                source.renameTo(target)
            }
        }
        Unit
    }
}
