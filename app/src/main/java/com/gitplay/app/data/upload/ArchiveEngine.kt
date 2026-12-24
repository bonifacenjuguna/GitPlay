package com.gitplay.app.data.upload

import com.github.junrar.Archive
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.io.inputstream.ZipInputStream as Zip4jInputStream
import net.lingala.zip4j.exception.ZipException as Zip4jException
import net.lingala.zip4j.exception.ZipException.Type as Zip4jType
import org.apache.commons.compress.MemoryLimitException
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** The archive is locked. [wrong] is true when a password was given but did not work (or the archive is damaged). */
class PasswordNeeded(val wrong: Boolean) : Exception(if (wrong) "Wrong password" else "Password required")

/** One archive on local disk, ready to be read. [password] is null until the person has typed one. */
class ArchiveSpec(
    val file: File,
    val format: ArchiveFormat,
    /** The name the person sees; also names the single file inside a plain `.gz` / `.bz2` / `.xz`. */
    val displayName: String,
    val password: CharArray? = null,
)

/** One file inside an archive, for browsing. [size] is -1 when the archive doesn't say. */
class ArchiveEntry(val ordinal: Int, val name: String, val size: Long)

/**
 * Reads every archive format GitPlay understands, one entry at a time and without ever unpacking the whole thing to disk:
 * ZIP (also password-protected, ZipCrypto and AES), TAR with or without gzip / bzip2 / xz, 7z (also encrypted),
 * RAR 4 and older (also encrypted) and single compressed files (.gz, .bz2, .xz).
 *
 * Everything here blocks, so call it from Dispatchers.IO. It has no Android types, so it also runs in plain JVM tests.
 * [check] is called regularly and should throw when the work has been cancelled.
 */
object ArchiveEngine {
    private const val BUFFER = 64 * 1024
    /** xz can ask for a lot of memory for its dictionary; refuse streams that need more than this (in KiB). */
    private const val XZ_MEMORY_LIMIT_KIB = 96 * 1024

    // ------------------------------------------------------------------ detecting

    /** The real format of [file], decided from its content (the name is only a fallback). Null when it is not an archive. */
    fun detect(file: File, nameHint: String): ArchiveFormat? {
        val head = try {
            FileInputStream(file).use { readUpTo(it, 512) }
        } catch (e: IOException) {
            return ArchiveFormat.guessFromName(nameHint)
        }
        val outer = ArchiveFormat.fromMagic(head) ?: return ArchiveFormat.guessFromName(nameHint)
        val compression = when (outer) {
            ArchiveFormat.GZ -> ArchiveFormat.Compression.GZIP
            ArchiveFormat.BZ2 -> ArchiveFormat.Compression.BZIP2
            ArchiveFormat.XZ -> ArchiveFormat.Compression.XZ
            else -> return outer
        }
        // Look inside: a .gz that holds a tar is a .tar.gz.
        return try {
            openCompressed(file, compression).use { ArchiveFormat.refineCompressed(outer, readUpTo(it, 512)) }
        } catch (e: Exception) {
            outer
        }
    }

    /** Throws a clear [ScanFailure] for formats that are recognised but cannot be opened. */
    private fun requireSupported(spec: ArchiveSpec) {
        if (!spec.format.supported) {
            throw ScanFailure("${spec.format.title}s aren’t supported yet. Upload it as a file, or pack it as ZIP, 7z or TAR.GZ.")
        }
        if (spec.format == ArchiveFormat.RAR) {
            val head = try {
                FileInputStream(spec.file).use { readUpTo(it, 8) }
            } catch (e: IOException) {
                ByteArray(0)
            }
            if (ArchiveFormat.isRar5(head)) {
                throw ScanFailure("This is a RAR 5 archive. GitPlay opens RAR 4 and older, 7z, ZIP and TAR. Re-pack it as ZIP or 7z, or upload it as a file.")
            }
        }
    }

    // ------------------------------------------------------------------ scanning

    /** Lists and fingerprints every file in the archive. Nothing is written to disk. */
    fun scan(spec: ArchiveSpec, check: () -> Unit, onProgress: (Int) -> Unit): ScanResult {
        requireSupported(spec)
        for (charset in listOf(Charsets.UTF_8, Charsets.ISO_8859_1)) {
            try {
                return guarded(spec) { scanWith(spec, charset, check, onProgress) }
            } catch (e: IllegalArgumentException) {
                // These file-name bytes are not valid in this charset; try the next one.
            }
        }
        throw ScanFailure("Couldn’t read the file names in this archive.")
    }

    private fun scanWith(spec: ArchiveSpec, charset: Charset, check: () -> Unit, onProgress: (Int) -> Unit): ScanResult {
        val entries = ArrayList<ScannedEntry>()
        var ignored = 0
        var expanded = 0L
        walk(spec, charset, check) { item ->
            val segments = UploadRules.splitPath(item.rawName)
                ?: throw ScanFailure("This archive has an unsafe path (“${item.rawName.take(60)}”), so it won’t be extracted.")
            if (segments.isEmpty()) return@walk true
            if (UploadRules.ignoredOnScan(segments)) { ignored++; return@walk true }
            if (entries.size >= UploadRules.MAX_FILES) {
                throw ScanFailure("This archive has more than ${UploadRules.MAX_FILES} files. Split it into smaller archives.")
            }
            val sink = CappedSink(check, UploadRules.MAX_ZIP_EXPANDED_BYTES - expanded)
            item.copyTo(sink)
            expanded += sink.total
            val bytes = sink.bytes()
            entries += ScannedEntry(
                path = segments.joinToString("/"),
                size = sink.total,
                sha = bytes?.let { UploadRules.gitBlobSha(it) },
                tooLarge = bytes == null,
                key = item.ordinal.toString(),
            )
            onProgress(entries.size)
            true
        }
        entries.sortBy { it.path.lowercase() }
        return ScanResult(entries, ignored, spec.format, encrypted = spec.password != null)
    }

    // ------------------------------------------------------------------ extracting

    /**
     * Unpacks only the entries named in [keys] (the `key` of a [ScannedEntry]) into [dir], in one pass over the archive,
     * and returns key -> file. Called when the person commits, for the files that actually changed.
     */
    fun extract(spec: ArchiveSpec, keys: Set<String>, dir: File, check: () -> Unit, onFile: () -> Unit): Map<String, File> {
        requireSupported(spec)
        for (charset in listOf(Charsets.UTF_8, Charsets.ISO_8859_1)) {
            try {
                return guarded(spec) {
                    val found = HashMap<String, File>()
                    walk(spec, charset, check) { item ->
                        val key = item.ordinal.toString()
                        if (key in keys) {
                            val target = File(dir, "a${found.size}")
                            FileOutputStream(target).use { out -> item.copyTo(CheckedSink(out, check)) }
                            found[key] = target
                            onFile()
                        }
                        found.size < keys.size
                    }
                    if (!found.keys.containsAll(keys)) throw ScanFailure("The archive changed after it was checked. Remove it and add it again.")
                    found
                }
            } catch (e: IllegalArgumentException) {
                // try the next charset
            }
        }
        throw ScanFailure("Couldn’t read the file names in this archive.")
    }

    // ------------------------------------------------------------------ browsing

    /** The files in the archive, without unpacking them. Stops after [max] entries. */
    fun list(spec: ArchiveSpec, check: () -> Unit, max: Int = 20_000): List<ArchiveEntry> = anyCharset(spec) { charset ->
        val entries = ArrayList<ArchiveEntry>()
        walk(spec, charset, check) { item ->
            entries += ArchiveEntry(item.ordinal, item.rawName, item.size)
            entries.size < max
        }
        entries
    }

    /** The bytes of the file numbered [ordinal] by [list]. Refuses files larger than [max] bytes. */
    fun read(spec: ArchiveSpec, ordinal: Int, max: Int, check: () -> Unit): ByteArray = anyCharset(spec) { charset ->
        var found: ByteArray? = null
        walk(spec, charset, check) { item ->
            if (item.ordinal != ordinal) return@walk true
            val out = ByteArrayOutputStream()
            val limited = object : OutputStream() {
                override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
                override fun write(b: ByteArray, off: Int, len: Int) {
                    check()
                    if (out.size() + len.toLong() > max) {
                        throw ScanFailure("This file is larger than ${max / (1024 * 1024)} MB, which is too big to open here.")
                    }
                    out.write(b, off, len)
                }
            }
            item.copyTo(limited)
            found = out.toByteArray()
            false
        }
        found ?: throw ScanFailure("That file is no longer in the archive.")
    }

    private fun <T> anyCharset(spec: ArchiveSpec, block: (Charset) -> T): T {
        requireSupported(spec)
        for (charset in listOf(Charsets.UTF_8, Charsets.ISO_8859_1)) {
            try {
                return guarded(spec) { block(charset) }
            } catch (e: IllegalArgumentException) {
                // try the next charset
            }
        }
        throw ScanFailure("Couldn’t read the file names in this archive.")
    }

    // ------------------------------------------------------------------ walking

    /** One regular file inside an archive. [copyTo] streams its bytes; it is only valid inside the visit call. */
    private class Item(val ordinal: Int, val rawName: String, val size: Long, val copyTo: (OutputStream) -> Unit)

    /**
     * Calls [visit] for every regular file, in archive order (directories, links and devices are skipped). [visit] returns
     * false to stop early. Ordinals count regular files only, so they are the same on every pass over the same archive.
     */
    private fun walk(spec: ArchiveSpec, charset: Charset, check: () -> Unit, visit: (Item) -> Boolean) {
        val tarCompression = spec.format.tarCompression
        when {
            spec.format == ArchiveFormat.ZIP ->
                if (spec.password == null) walkZip(spec.file, charset, check, visit)
                else walkZipEncrypted(spec.file, spec.password, charset, check, visit)
            tarCompression != null -> walkTar(spec.file, tarCompression, charset, check, visit)
            spec.format == ArchiveFormat.SEVEN_Z -> walkSevenZ(spec.file, spec.password, check, visit)
            spec.format == ArchiveFormat.RAR -> walkRar(spec.file, spec.password, check, visit)
            else -> walkSingle(spec, check, visit)
        }
    }

    /** ZIP without a password, read with the JDK (fast and streaming). An encrypted entry asks for a password. */
    private fun walkZip(file: File, charset: Charset, check: () -> Unit, visit: (Item) -> Boolean) {
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(file), BUFFER), charset).use { zip ->
                var ordinal = 0
                while (true) {
                    check()
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    if (!visit(Item(ordinal++, entry.name, entry.size) { out -> copy(zip, out) })) break
                }
            }
        } catch (e: ZipException) {
            if (e.message.orEmpty().contains("encrypted", ignoreCase = true)) throw PasswordNeeded(false)
            throw e
        }
    }

    /** ZIP with a password (ZipCrypto or AES), read with zip4j. */
    private fun walkZipEncrypted(file: File, password: CharArray, charset: Charset, check: () -> Unit, visit: (Item) -> Boolean) {
        var lastWasEncrypted = false
        try {
            Zip4jInputStream(BufferedInputStream(FileInputStream(file), BUFFER), password, charset).use { zip ->
                var ordinal = 0
                while (true) {
                    check()
                    val header = zip.nextEntry ?: break
                    if (header.isDirectory) continue
                    lastWasEncrypted = header.isEncrypted
                    val name = header.fileName
                    // zip4j never throws on odd bytes, it substitutes U+FFFD; treat that like the JDK's refusal so Latin-1 is tried.
                    if (charset == Charsets.UTF_8 && name.contains('�')) throw IllegalArgumentException("not UTF-8")
                    if (!visit(Item(ordinal++, name, header.uncompressedSize) { out -> copy(zip, out) })) break
                }
            }
        } catch (e: Zip4jException) {
            val wrongPassword = e.type == Zip4jType.WRONG_PASSWORD ||
                (e.type == Zip4jType.CHECKSUM_MISMATCH && lastWasEncrypted)
            if (wrongPassword) throw PasswordNeeded(true)
            throw e
        }
    }

    private fun walkTar(file: File, compression: ArchiveFormat.Compression, charset: Charset, check: () -> Unit, visit: (Item) -> Boolean) {
        openCompressed(file, compression).use { raw ->
            TarArchiveInputStream(raw, charset.name()).use { tar ->
                var ordinal = 0
                while (true) {
                    check()
                    val entry = tar.nextEntry ?: break
                    val regular = !entry.isDirectory && !entry.isSymbolicLink && !entry.isLink &&
                        !entry.isCharacterDevice && !entry.isBlockDevice && !entry.isFIFO
                    if (!regular) continue
                    if (!visit(Item(ordinal++, entry.name, entry.size) { out -> copy(tar, out) })) break
                }
            }
        }
    }

    private fun walkSevenZ(file: File, password: CharArray?, check: () -> Unit, visit: (Item) -> Boolean) {
        val archive = try {
            if (password != null) SevenZFile(file, password) else SevenZFile(file)
        } catch (e: PasswordRequiredException) {
            throw PasswordNeeded(false)
        } catch (e: IOException) {
            // Names can be encrypted too, so a bad password already fails here.
            if (password != null) throw PasswordNeeded(true) else throw e
        }
        archive.use { sz ->
            var ordinal = 0
            val buffer = ByteArray(BUFFER)
            while (true) {
                check()
                val entry = sz.nextEntry ?: break
                if (entry.isDirectory || entry.isAntiItem) continue
                val name = entry.name ?: "unnamed"
                val keepGoing = visit(
                    Item(ordinal++, name, entry.size) { out ->
                        while (true) {
                            val n = sz.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    },
                )
                if (!keepGoing) break
            }
        }
    }

    private fun walkRar(file: File, password: CharArray?, check: () -> Unit, visit: (Item) -> Boolean) {
        val archive = try {
            if (password != null) Archive(file, String(password)) else Archive(file)
        } catch (e: Exception) {
            val text = (e.message.orEmpty() + " " + e.javaClass.simpleName).lowercase()
            if (text.contains("encrypt") || text.contains("password")) {
                if (password != null) {
                    throw ScanFailure("This RAR also hides its file list behind the password, which GitPlay can’t open yet. Re-pack it as 7z or ZIP.")
                }
                throw PasswordNeeded(false)
            }
            throw e
        }
        archive.use { rar ->
            var ordinal = 0
            for (header in rar.fileHeaders) {
                check()
                if (header.isDirectory) continue
                if (header.isEncrypted && password == null) throw PasswordNeeded(false)
                var consumed = false
                val keepGoing = visit(
                    Item(ordinal++, header.fileName, header.fullUnpackSize) { out ->
                        consumed = true
                        rar.extractFile(header, out)
                    },
                )
                // Solid RAR files depend on the ones before them, so an entry nobody asked for still has to be decoded.
                if (!consumed && keepGoing) rar.extractFile(header, DiscardSink)
                if (!keepGoing) break
            }
        }
    }

    /** `.gz`, `.bz2` and `.xz` that hold a single file: exposes that file under the archive's name minus the suffix. */
    private fun walkSingle(spec: ArchiveSpec, check: () -> Unit, visit: (Item) -> Boolean) {
        val compression = when (spec.format) {
            ArchiveFormat.GZ -> ArchiveFormat.Compression.GZIP
            ArchiveFormat.BZ2 -> ArchiveFormat.Compression.BZIP2
            ArchiveFormat.XZ -> ArchiveFormat.Compression.XZ
            else -> throw ScanFailure("GitPlay can’t open this kind of file.")
        }
        check()
        openCompressed(spec.file, compression).use { stream ->
            visit(Item(0, ArchiveFormat.innerName(spec.displayName, spec.format), -1) { out -> copy(stream, out) })
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun openCompressed(file: File, compression: ArchiveFormat.Compression): InputStream {
        val base = BufferedInputStream(FileInputStream(file), BUFFER)
        return try {
            when (compression) {
                ArchiveFormat.Compression.NONE -> base
                ArchiveFormat.Compression.GZIP -> GzipCompressorInputStream(base, true)
                ArchiveFormat.Compression.BZIP2 -> BZip2CompressorInputStream(base, true)
                ArchiveFormat.Compression.XZ -> XZCompressorInputStream(base, true, XZ_MEMORY_LIMIT_KIB)
            }
        } catch (e: Throwable) {
            runCatching { base.close() }
            throw e
        }
    }

    private fun readUpTo(input: InputStream, count: Int): ByteArray {
        val buffer = ByteArray(count)
        var filled = 0
        while (filled < count) {
            val n = input.read(buffer, filled, count - filled)
            if (n < 0) break
            filled += n
        }
        return if (filled == count) buffer else buffer.copyOf(filled)
    }

    private fun copy(input: InputStream, out: OutputStream) {
        val buffer = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
    }

    /** Turns every way a read can go wrong into either a [PasswordNeeded] or a [ScanFailure] with a sentence a person can act on. */
    private inline fun <T> guarded(spec: ArchiveSpec, block: () -> T): T {
        val what = spec.format.title
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ScanFailure) {
            throw e
        } catch (e: PasswordNeeded) {
            throw e
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: PasswordRequiredException) {
            throw PasswordNeeded(false)
        } catch (e: OutOfMemoryError) {
            throw ScanFailure("This $what needs more memory than the phone can spare to open.")
        } catch (e: MemoryLimitException) {
            throw ScanFailure("This $what needs more memory than the phone can spare to open.")
        } catch (e: IOException) {
            val text = e.message.orEmpty()
            when {
                text.contains("No space left", ignoreCase = true) || text.contains("ENOSPC") ->
                    throw ScanFailure("The phone ran out of free space while unpacking.")
                // With a password in play, a read error is almost always the password (ZipCrypto's 1-byte check lets 1 in 256 wrong ones through).
                spec.password != null && spec.format.canBeEncrypted -> throw PasswordNeeded(true)
                else -> throw ScanFailure("This $what looks damaged or incomplete.")
            }
        } catch (e: Exception) {
            if (spec.password != null && spec.format.canBeEncrypted) throw PasswordNeeded(true)
            throw ScanFailure("Couldn’t read this $what.")
        }
    }

    /** Keeps the bytes of one file while they stay under the per-file limit (it still counts the rest) and enforces the unpack budget. */
    private class CappedSink(private val check: () -> Unit, private val budget: Long) : OutputStream() {
        private val buffer = ByteArrayOutputStream()
        private var keep = true
        private var calls = 0
        var total = 0L
            private set

        fun bytes(): ByteArray? = if (keep) buffer.toByteArray() else null

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            if ((++calls and 31) == 0) check()
            total += len
            if (total > budget) {
                throw ScanFailure("This archive unpacks to more than ${UploadRules.MAX_ZIP_EXPANDED_BYTES / (1024 * 1024)} MB, which is too much for a phone.")
            }
            if (keep) {
                if (total > UploadRules.MAX_FILE_BYTES) {
                    keep = false
                    buffer.reset()
                } else {
                    buffer.write(b, off, len)
                }
            }
        }
    }

    /** Throws everything away (needs no API 33 `OutputStream.nullOutputStream`). */
    private object DiscardSink : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }

    /** Writes through to [out] and checks for cancellation now and then. */
    private class CheckedSink(private val out: OutputStream, private val check: () -> Unit) : OutputStream() {
        private var calls = 0
        override fun write(b: Int) = out.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) {
            if ((++calls and 31) == 0) check()
            out.write(b, off, len)
        }
    }
}
