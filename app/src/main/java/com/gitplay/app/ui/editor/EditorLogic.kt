package com.gitplay.app.ui.editor

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * The editor's rules, with no Android in them so they can be unit-tested: what counts as text, how a file is decoded and
 * written back byte for byte, undo history, and file-name checks.
 */

enum class LineEnding(val label: String, val chars: String) {
    LF("LF", "\n"), CRLF("CRLF", "\r\n"), CR("CR", "\r"),
}

/** How big a file is for the editor: normal, opens with colouring off and a warning, or too big to edit here. */
enum class SizeTier { NORMAL, LARGE, TOO_BIG }

const val NORMAL_LIMIT = 2L * 1024 * 1024
const val LARGE_LIMIT = 10L * 1024 * 1024

fun sizeTier(bytes: Long): SizeTier = when {
    bytes <= NORMAL_LIMIT -> SizeTier.NORMAL
    bytes <= LARGE_LIMIT -> SizeTier.LARGE
    else -> SizeTier.TOO_BIG
}

private val TextExtensions = setOf(
    "txt", "text", "md", "markdown", "mdx", "rst", "adoc", "json", "jsonc", "json5", "geojson", "xml", "html", "htm", "xhtml",
    "svg", "css", "scss", "sass", "less", "js", "jsx", "mjs", "cjs", "ts", "tsx", "kt", "kts", "java", "py", "pyi", "rb", "php",
    "go", "rs", "swift", "dart", "c", "h", "cpp", "hpp", "cc", "cxx", "cs", "scala", "groovy", "gradle", "sh", "bash", "zsh",
    "fish", "bat", "cmd", "ps1", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "env", "csv", "tsv", "log", "sql",
    "r", "lua", "pl", "vue", "svelte", "proto", "tf", "gitignore", "gitattributes", "editorconfig", "lock", "diff", "patch",
    "tex", "srt", "vtt", "plist", "manifest", "pro", "mk", "cmake",
)

private val TextNames = setOf("dockerfile", "makefile", "license", "readme", "changelog", "procfile", "gemfile", "rakefile", "notice", "authors")

private val BinaryExtensions = setOf(
    "apk", "aab", "apks", "xapk", "zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar", "jar", "png", "jpg", "jpeg", "gif", "webp",
    "bmp", "ico", "heic", "avif", "pdf", "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "mp4", "mkv", "mov", "webm", "avi",
    "3gp", "so", "dex", "class", "exe", "dll", "bin", "dat", "db", "sqlite", "ttf", "otf", "woff", "woff2", "doc", "docx", "xls",
    "xlsx", "ppt", "pptx", "odt", "iso", "img",
)

fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

/** True for names that are text by their extension or well-known file name. */
fun isKnownText(name: String): Boolean {
    val lower = name.lowercase()
    return extensionOf(name) in TextExtensions || lower in TextNames || (!lower.contains('.') && lower.substringBefore('-') in TextNames)
}

fun isKnownBinary(name: String): Boolean = extensionOf(name) in BinaryExtensions

/**
 * Should a file open in the editor? Known text types: yes. Known binary types: no. Anything else: only if its first bytes
 * (pass up to 8 KB) hold no zero byte and are valid UTF-8. An empty file counts as text.
 */
fun isTextCandidate(name: String, firstBytes: ByteArray?): Boolean {
    if (isKnownText(name)) return true
    if (isKnownBinary(name)) return false
    if (firstBytes == null) return false
    if (firstBytes.any { it == 0.toByte() }) return false
    return isValidUtf8(firstBytes, partial = true)
}

/** Strict UTF-8 check. With [partial] a character cut off at the very end (a prefix of a bigger file) is not an error. */
fun isValidUtf8(bytes: ByteArray, partial: Boolean = false): Boolean {
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    val out = CharBuffer.allocate(bytes.size + 2)
    val result = decoder.decode(ByteBuffer.wrap(bytes), out, !partial)
    if (result.isError) return false
    if (!partial && decoder.flush(out).isError) return false
    return true
}

/** The outcome of reading a file's bytes. */
sealed interface Decoded {
    class Text(val text: String, val ending: LineEnding, val mixed: Boolean, val bom: Boolean) : Decoded
    class Unreadable(val reason: String) : Decoded
}

/**
 * Turns file bytes into editor text. The text always uses "\n"; the file's own line ending and byte order mark are
 * returned so [encodeText] can write them back exactly. Refuses (rather than guesses) anything that is not UTF-8.
 */
fun decodeText(bytes: ByteArray): Decoded {
    if (bytes.size >= 2 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) || (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))) {
        return Decoded.Unreadable("This file is saved as UTF-16, which GitPlay doesn’t edit yet.")
    }
    val bom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
    val body = if (bom) bytes.copyOfRange(3, bytes.size) else bytes
    if (body.any { it == 0.toByte() }) return Decoded.Unreadable("This looks like a binary file, not text.")
    val raw = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(body)).toString()
    } catch (e: CharacterCodingException) {
        return Decoded.Unreadable("This file isn’t UTF-8 text (it may be Latin-1 or another encoding). Editing it here could damage it.")
    }
    var crlf = 0
    var lf = 0
    var cr = 0
    var i = 0
    while (i < raw.length) {
        when (raw[i]) {
            '\r' -> if (i + 1 < raw.length && raw[i + 1] == '\n') { crlf++; i++ } else cr++
            '\n' -> lf++
        }
        i++
    }
    val kinds = listOf(crlf, lf, cr).count { it > 0 }
    val ending = when {
        crlf >= lf && crlf >= cr && crlf > 0 -> LineEnding.CRLF
        cr > lf && cr > crlf -> LineEnding.CR
        else -> LineEnding.LF
    }
    return Decoded.Text(normalizeNewlines(raw), ending, mixed = kinds > 1, bom = bom)
}

/** "\r\n" and a lone "\r" both become "\n". */
fun normalizeNewlines(text: String): String =
    if (text.indexOf('\r') < 0) text else text.replace("\r\n", "\n").replace('\r', '\n')

/** The bytes to write: the editor text with the file's own line ending, UTF-8, and the byte order mark if it had one. */
fun encodeText(text: String, ending: LineEnding, bom: Boolean): ByteArray {
    val body = (if (ending == LineEnding.LF) text else text.replace("\n", ending.chars)).toByteArray(Charsets.UTF_8)
    return if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body else body
}

/** 1-based line and column of [offset]. */
fun lineAndColumn(text: String, offset: Int): Pair<Int, Int> {
    val at = offset.coerceIn(0, text.length)
    var line = 1
    var last = -1
    var i = text.indexOf('\n')
    while (i in 0 until at) {
        line++
        last = i
        i = text.indexOf('\n', i + 1)
    }
    return line to (at - last)
}

fun lineCountOf(text: String): Int {
    var n = 1
    var i = text.indexOf('\n')
    while (i >= 0) { n++; i = text.indexOf('\n', i + 1) }
    return n
}

// ---------------------------------------------------------------------------------------------------- names

private const val MAX_NAME = 120

/** Why [name] can't be used for a file in Downloads/GitPlay, or null when it is fine. [existing] are the names already there. */
fun nameProblem(name: String, existing: Collection<String>, ignore: String? = null): String? {
    val n = name.trim()
    return when {
        n.isEmpty() -> "Give the file a name."
        n.length > MAX_NAME -> "That name is too long."
        n.any { it == '/' || it == '\\' || it == '\u0000' || it.isISOControl() } -> "A name can’t contain slashes or control characters."
        n.all { it == '.' } -> "A name can’t be only dots."
        existing.any { it.equals(n, ignoreCase = true) && !it.equals(ignore, ignoreCase = true) } ->
            "A file with that name already exists. Android would add (1) to the new one."
        else -> null
    }
}

/** "notes.txt" -> "notes (copy).txt", then "notes (copy 2).txt" … the first one not in [existing]. */
fun copyName(name: String, existing: Collection<String>): String {
    val dot = name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var candidate = "$stem (copy)$ext"
    var n = 2
    while (existing.any { it.equals(candidate, ignoreCase = true) }) candidate = "$stem (copy $n)$ext".also { n++ }
    return candidate
}

/** What a brand-new file starts with, chosen by its extension. Most start empty. */
fun starterFor(name: String): String = when (extensionOf(name)) {
    "html", "htm" -> "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"utf-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n  <title>${name.substringBeforeLast('.')}</title>\n</head>\n<body>\n\n</body>\n</html>\n"
    "md", "markdown" -> "# ${name.substringBeforeLast('.')}\n\n"
    "json" -> "{\n  \n}\n"
    "xml" -> "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
    "sh", "bash" -> "#!/usr/bin/env bash\nset -euo pipefail\n\n"
    "py" -> "def main():\n    pass\n\n\nif __name__ == \"__main__\":\n    main()\n"
    "yml", "yaml" -> "# ${name}\n"
    else -> ""
}

// ---------------------------------------------------------------------------------------------------- undo

/** One change to the text: [removed] at [at] was replaced by [inserted]. Selections are where the cursor was before and after. */
class Edit(
    val at: Int,
    val removed: String,
    val inserted: String,
    val selBefore: Int,
    val selAfter: Int,
    val time: Long,
)

/** Where the cursor goes after an undo or redo, and the text it produced. */
class Applied(val text: String, val cursor: Int)

/**
 * The editor's own undo and redo, so it doesn't depend on the keyboard. Stores only what changed (not whole copies), joins
 * quick typing or deleting in one place into one step (within [groupMs]), and drops the oldest steps past [maxSteps] or
 * [maxChars] so a huge paste can't eat memory.
 */
class UndoHistory(private val groupMs: Long = 600, private val maxSteps: Int = 300, private val maxChars: Int = 2_000_000) {
    private val undo = ArrayList<Edit>()
    private val redo = ArrayList<Edit>()
    private var chars = 0
    private var closed = false

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun clear() { undo.clear(); redo.clear(); chars = 0; closed = false }

    /** Records that the text went from [old] to [new]. No-op when they are equal. */
    fun record(old: String, new: String, selBefore: Int, selAfter: Int, now: Long) {
        if (old == new) return
        var start = 0
        val limit = minOf(old.length, new.length)
        while (start < limit && old[start] == new[start]) start++
        var endOld = old.length
        var endNew = new.length
        while (endOld > start && endNew > start && old[endOld - 1] == new[endNew - 1]) { endOld--; endNew-- }
        val edit = Edit(start, old.substring(start, endOld), new.substring(start, endNew), selBefore, selAfter, now)
        redo.clear()
        val last = undo.lastOrNull()
        if (last != null && !closed && joins(last, edit)) {
            undo[undo.size - 1] = merge(last, edit)
            chars += edit.removed.length + edit.inserted.length
        } else {
            undo.add(edit)
            chars += edit.removed.length + edit.inserted.length
        }
        closed = false
        while (undo.size > 1 && (undo.size > maxSteps || chars > maxChars)) {
            val gone = undo.removeAt(0)
            chars -= gone.removed.length + gone.inserted.length
        }
    }

    private fun joins(a: Edit, b: Edit): Boolean {
        if (b.time - a.time > groupMs) return false
        // A line break always ends a step, and the next thing typed starts a new one.
        if (b.inserted.contains('\n') || b.removed.contains('\n') || a.inserted.contains('\n') || a.removed.contains('\n')) return false
        val typing = a.removed.isEmpty() && b.removed.isEmpty() && b.at == a.at + a.inserted.length
        val backspacing = a.inserted.isEmpty() && b.inserted.isEmpty() && b.at + b.removed.length == a.at
        val deletingForward = a.inserted.isEmpty() && b.inserted.isEmpty() && b.at == a.at
        return typing || backspacing || deletingForward
    }

    private fun merge(a: Edit, b: Edit): Edit = when {
        a.removed.isEmpty() && b.removed.isEmpty() -> Edit(a.at, "", a.inserted + b.inserted, a.selBefore, b.selAfter, b.time)
        b.at + b.removed.length == a.at && b.at < a.at -> Edit(b.at, b.removed + a.removed, "", a.selBefore, b.selAfter, b.time)
        else -> Edit(a.at, a.removed + b.removed, "", a.selBefore, b.selAfter, b.time)
    }

    /** Undoes the last step on [text], or null if there is nothing to undo. */
    fun undo(text: String): Applied? {
        val e = undo.removeLastOrNull() ?: return null
        redo.add(e)
        closed = true // typing after an undo is a new step, never glued onto an older one
        val back = text.substring(0, e.at) + e.removed + text.substring(minOf(text.length, e.at + e.inserted.length))
        return Applied(back, e.selBefore.coerceIn(0, back.length))
    }

    fun redo(text: String): Applied? {
        val e = redo.removeLastOrNull() ?: return null
        undo.add(e)
        closed = true
        val again = text.substring(0, e.at) + e.inserted + text.substring(minOf(text.length, e.at + e.removed.length))
        return Applied(again, e.selAfter.coerceIn(0, again.length))
    }
}
