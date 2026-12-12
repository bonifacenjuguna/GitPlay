package com.gitplay.app.data.upload

import java.security.MessageDigest
import java.text.Normalizer

/** Pure rules for what may be uploaded and how paths are cleaned. No Android types, so they are easy to test. */
object UploadRules {
    const val MAX_FILE_BYTES = 20L * 1024 * 1024
    const val MAX_FILES = 5_000
    /** An archive that unpacks to more than this is refused (protects the phone from zip bombs). */
    const val MAX_ZIP_EXPANDED_BYTES = 400L * 1024 * 1024
    /** Total size of the files that actually get uploaded in one commit. */
    const val MAX_COMMIT_BYTES = 200L * 1024 * 1024

    private val JUNK_NAMES = setOf(".ds_store", "thumbs.db", "desktop.ini", ".appledouble", ".localized")

    /**
     * Splits [raw] into clean path segments: backslashes become slashes, names are normalised to NFC (macOS zips use NFD),
     * empty and "." segments vanish. Returns null when the path is unsafe (".." escapes, control characters, absurd length).
     */
    fun splitPath(raw: String): List<String>? {
        val text = Normalizer.normalize(raw.replace('\\', '/'), Normalizer.Form.NFC)
        val out = ArrayList<String>()
        for (segment in text.split('/')) {
            if (segment.isEmpty() || segment == ".") continue
            if (segment == "..") return null
            if (segment.length > 255) return null
            if (segment.any { it.code < 0x20 || it.code == 0x7f }) return null
            out += segment
        }
        return out
    }

    /** Folder the person typed, cleaned ("/a//b/" -> "a/b"). Null when it is not allowed (".." or ".git"). */
    fun cleanDir(raw: String): String? {
        val segments = splitPath(raw.trim()) ?: return null
        if (segments.any { it.equals(".git", ignoreCase = true) }) return null
        return segments.joinToString("/")
    }

    /** Paths inside these are never read at all: git's own data and dependency folders would drown the preview. */
    fun ignoredOnScan(segments: List<String>): Boolean =
        segments.any { it.equals(".git", ignoreCase = true) || it == "node_modules" }

    /** macOS / Windows leftovers that nobody means to commit. */
    fun isJunk(segments: List<String>): Boolean {
        if (segments.isEmpty()) return false
        if (segments.any { it.lowercase() in JUNK_NAMES || it.equals("__MACOSX", ignoreCase = true) }) return true
        return segments.last().startsWith("._")
    }

    /**
     * The single top-level folder that wraps everything in [paths] (like `repo-main/` in a GitHub download), or null
     * when files sit at the top or there is more than one top-level entry.
     */
    fun detectWrapper(paths: List<List<String>>): String? {
        val first = paths.firstOrNull() ?: return null
        if (first.size < 2) return null
        val top = first[0]
        return if (paths.all { it.size >= 2 && it[0] == top }) top else null
    }

    fun join(dir: String, relative: String): String = if (dir.isEmpty()) relative else "$dir/$relative"

    /** The id git gives a file's content: sha1("blob <size>\0" + bytes). Equal ids mean identical content. */
    fun gitBlobSha(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${bytes.size}\u0000".toByteArray(Charsets.US_ASCII))
        digest.update(bytes)
        val out = StringBuilder(40)
        for (b in digest.digest()) {
            val v = b.toInt() and 0xff
            out.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0x0f])
        }
        return out.toString()
    }
}
