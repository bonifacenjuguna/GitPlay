package com.gitplay.app.data.inspect

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

/** What a file is, decided from its first bytes and its name. */
enum class FileKind { PDF, AUDIO, VIDEO, FONT, SQLITE, ARCHIVE, DOCUMENT, CLASS, DEX, ANDROID_XML, ELF, PE, OTHER }

/**
 * Reads binary formats into something a person can look at. Pure Kotlin (no Android types), so it can be unit-tested.
 * Everything here may throw on a damaged file; callers fall back to the hex view.
 */
object FileInspect {
    private const val MAX_OUTPUT = 300_000
    private const val MAX_PART = 8 * 1024 * 1024

    private val AUDIO = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "mid", "midi", "amr")
    private val VIDEO = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp")
    private val FONT = setOf("ttf", "otf", "ttc")
    private val DOCUMENT = setOf("docx", "dotx", "xlsx", "xlsm", "pptx", "odt", "ods", "odp", "epub")

    /** Archives that are ZIP files under another name. */
    private val ZIP_FAMILY = setOf(
        "zip", "jar", "aar", "war", "ear", "apk", "aab", "apks", "xapk", "apkm", "ipa", "whl", "egg", "nupkg", "vsix",
        "xpi", "crx", "cbz", "kmz", "msix", "appx", "klib", "sketch", "3mf",
    )
    private val ARCHIVE = setOf("tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "7z", "cb7", "rar", "cbr", "gem", "deb")

    fun extension(name: String): String = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()

    fun kindOf(name: String, bytes: ByteArray): FileKind {
        val ext = extension(name)
        fun starts(vararg sig: Int) = bytes.size >= sig.size && sig.indices.all { (bytes[it].toInt() and 0xff) == sig[it] }
        val zip = starts(0x50, 0x4B, 0x03, 0x04) || starts(0x50, 0x4B, 0x05, 0x06)
        val binary = bytes.take(8000).any { it == 0.toByte() }
        return when {
            starts(0x25, 0x50, 0x44, 0x46, 0x2D) -> FileKind.PDF
            starts(0xCA, 0xFE, 0xBA, 0xBE) && ext == "class" -> FileKind.CLASS
            starts(0x64, 0x65, 0x78, 0x0A) -> FileKind.DEX
            starts(0x7F, 0x45, 0x4C, 0x46) -> FileKind.ELF
            starts(0x4D, 0x5A) && binary -> FileKind.PE
            starts(0x03, 0x00, 0x08, 0x00) && ext == "xml" -> FileKind.ANDROID_XML
            starts(0x53, 0x51, 0x4C, 0x69, 0x74, 0x65, 0x20, 0x66, 0x6F, 0x72, 0x6D, 0x61, 0x74) -> FileKind.SQLITE
            zip && ext in DOCUMENT -> FileKind.DOCUMENT
            zip -> FileKind.ARCHIVE
            // By name, but only for content that really isn't text (a ".ts" or ".tar" text file stays text).
            (ext in ARCHIVE || ext in ZIP_FAMILY) && (binary || starts(0x1F, 0x8B) || starts(0x37, 0x7A, 0xBC, 0xAF)) -> FileKind.ARCHIVE
            ext in AUDIO -> FileKind.AUDIO
            ext in VIDEO -> FileKind.VIDEO
            ext in FONT -> FileKind.FONT
            else -> FileKind.OTHER
        }
    }

    /** Text saved as UTF-16 (with its byte order mark), which looks binary because of the zero bytes. Null otherwise. */
    fun utf16Text(bytes: ByteArray): String? {
        if (bytes.size < 2) return null
        val a = bytes[0].toInt() and 0xff
        val b = bytes[1].toInt() and 0xff
        return if ((a == 0xFF && b == 0xFE) || (a == 0xFE && b == 0xFF)) String(bytes, Charsets.UTF_16) else null
    }

    /** Whether content should be treated as bytes, not text: zero bytes, or many control characters near the start. */
    fun isBinary(bytes: ByteArray): Boolean {
        val head = minOf(bytes.size, 8000)
        var odd = 0
        for (i in 0 until head) {
            val c = bytes[i].toInt() and 0xff
            if (c == 0) return true
            if (c < 32 && c != 9 && c != 10 && c != 12 && c != 13 && c != 27) odd++
        }
        return odd > head / 10
    }

    /** One 16-byte row of the hex view. */
    fun hexRow(bytes: ByteArray, row: Int): String {
        val start = row * 16
        val hex = StringBuilder()
        val text = StringBuilder()
        for (i in 0 until 16) {
            if (start + i < bytes.size) {
                val v = bytes[start + i].toInt() and 0xff
                hex.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 15])
                text.append(if (v in 32..126) v.toChar() else '.')
            } else {
                hex.append("  ")
            }
            hex.append(if (i == 7) "  " else " ")
        }
        return start.toString(16).padStart(8, '0') + "  " + hex + " " + text
    }

    /** Runs of readable characters inside a binary file, like the `strings` tool. */
    fun strings(bytes: ByteArray, min: Int = 5, limit: Int = 3000): List<String> {
        val out = ArrayList<String>()
        val run = StringBuilder()
        for (b in bytes) {
            val c = b.toInt() and 0xff
            if (c in 32..126 || c == 9) run.append(c.toChar())
            else {
                if (run.length >= min) out.add(run.toString())
                run.setLength(0)
                if (out.size >= limit) return out
            }
        }
        if (run.length >= min) out.add(run.toString())
        return out
    }

    // ----- Java class files -----

    fun classReport(bytes: ByteArray): String {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        require(input.readInt() == 0xCAFEBABE.toInt()) { "Not a class file" }
        val minor = input.readUnsignedShort()
        val major = input.readUnsignedShort()
        val count = input.readUnsignedShort()
        val utf = HashMap<Int, String>()
        val classes = HashMap<Int, Int>()
        var i = 1
        while (i < count) {
            when (val tag = input.readUnsignedByte()) {
                1 -> utf[i] = input.readUTF()
                7 -> classes[i] = input.readUnsignedShort()
                8, 16, 19, 20 -> input.readUnsignedShort()
                3, 4, 9, 10, 11, 12, 17, 18 -> input.readInt()
                5, 6 -> { input.readLong(); i++ }
                15 -> { input.readUnsignedByte(); input.readUnsignedShort() }
                else -> error("Unknown constant $tag")
            }
            i++
        }
        fun className(index: Int) = classes[index]?.let { utf[it] }?.replace('/', '.').orEmpty()
        val access = input.readUnsignedShort()
        val self = className(input.readUnsignedShort())
        val parent = className(input.readUnsignedShort())
        val interfaces = List(input.readUnsignedShort()) { className(input.readUnsignedShort()) }

        fun members(method: Boolean): List<String> = List(input.readUnsignedShort()) {
            val flags = input.readUnsignedShort()
            val name = utf[input.readUnsignedShort()].orEmpty()
            val descriptor = utf[input.readUnsignedShort()].orEmpty()
            repeat(input.readUnsignedShort()) {
                input.readUnsignedShort()
                input.skipBytes(input.readInt())
            }
            val words = modifiers(flags, method)
            if (method) {
                val args = ArrayList<String>()
                var at = 1
                while (at < descriptor.length && descriptor[at] != ')') {
                    val (type, next) = typeAt(descriptor, at)
                    args.add(type)
                    at = next
                }
                val result = typeAt(descriptor, at + 1).first
                "$words$result $name(${args.joinToString(", ")})"
            } else {
                "$words${typeAt(descriptor, 0).first} $name"
            }
        }

        val fields = members(false)
        val methods = members(true)
        val type = when {
            access and 0x2000 != 0 -> "annotation"
            access and 0x0200 != 0 -> "interface"
            access and 0x4000 != 0 -> "enum"
            else -> "class"
        }
        return buildString {
            appendLine("Java $type $self")
            appendLine("Class file version $major.$minor" + if (major >= 45) " (Java ${major - 44})" else "")
            if (parent.isNotEmpty()) appendLine("Extends $parent")
            if (interfaces.isNotEmpty()) appendLine("Implements ${interfaces.joinToString(", ")}")
            appendLine()
            appendLine("Fields (${fields.size})")
            fields.forEach { appendLine("  $it") }
            appendLine()
            appendLine("Methods (${methods.size})")
            methods.forEach { appendLine("  $it") }
        }
    }

    private fun modifiers(flags: Int, method: Boolean): String = buildString {
        if (flags and 0x1 != 0) append("public ")
        if (flags and 0x2 != 0) append("private ")
        if (flags and 0x4 != 0) append("protected ")
        if (flags and 0x8 != 0) append("static ")
        if (flags and 0x10 != 0) append("final ")
        if (method && flags and 0x400 != 0) append("abstract ")
        if (method && flags and 0x100 != 0) append("native ")
    }

    private fun typeAt(descriptor: String, start: Int): Pair<String, Int> {
        var at = start
        var arrays = ""
        while (descriptor[at] == '[') { arrays += "[]"; at++ }
        val name = when (descriptor[at]) {
            'B' -> "byte"
            'C' -> "char"
            'D' -> "double"
            'F' -> "float"
            'I' -> "int"
            'J' -> "long"
            'S' -> "short"
            'Z' -> "boolean"
            'V' -> "void"
            'L' -> {
                val end = descriptor.indexOf(';', at)
                val full = descriptor.substring(at + 1, end).replace('/', '.')
                at = end
                full.removePrefix("java.lang.")
            }
            else -> "?"
        }
        return (name + arrays) to at + 1
    }

    // ----- Android: DEX and binary XML -----

    private fun little(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    fun dexReport(bytes: ByteArray): String {
        val b = little(bytes)
        val strings = b.getInt(0x38)
        val stringsAt = b.getInt(0x3C)
        val types = b.getInt(0x40)
        val typesAt = b.getInt(0x44)
        val methods = b.getInt(0x58)
        val classes = b.getInt(0x60)
        val classesAt = b.getInt(0x64)
        fun string(index: Int): String {
            var at = b.getInt(stringsAt + index * 4)
            while (bytes[at++].toInt() and 0x80 != 0) Unit // skip the length (uleb128)
            var end = at
            while (bytes[end] != 0.toByte()) end++
            return String(bytes, at, end - at, Charsets.UTF_8)
        }
        val names = (0 until minOf(classes, 20_000)).map {
            val type = b.getInt(classesAt + it * 32)
            string(b.getInt(typesAt + type * 4)).removePrefix("L").removeSuffix(";").replace('/', '.')
        }.sorted()
        return buildString {
            appendLine("Android DEX, version ${String(bytes, 4, 3)}")
            appendLine("$classes classes · $methods method references · $types types · $strings strings")
            appendLine()
            names.forEach { if (length < MAX_OUTPUT) appendLine(it) }
        }
    }

    /** Turns the compiled XML found inside an APK (AndroidManifest.xml, layouts) back into readable XML. */
    fun androidXml(bytes: ByteArray): String {
        val b = little(bytes)
        val pool = ArrayList<String>()
        val prefixes = HashMap<Int, String>()
        val pending = ArrayList<Int>()
        val out = StringBuilder()
        var depth = 0
        var at = 8
        fun str(i: Int) = pool.getOrNull(i).orEmpty()
        while (at + 8 <= bytes.size && out.length < MAX_OUTPUT) {
            val type = b.getShort(at).toInt() and 0xffff
            val size = b.getInt(at + 4)
            require(size >= 8) { "Damaged XML" }
            when (type) {
                0x0001 -> {
                    val count = b.getInt(at + 8)
                    val utf8 = b.getInt(at + 16) and 0x100 != 0
                    val start = at + b.getInt(at + 20)
                    for (i in 0 until count) {
                        var p = start + b.getInt(at + 28 + i * 4)
                        if (utf8) {
                            if (bytes[p++].toInt() and 0x80 != 0) p++
                            var length = bytes[p++].toInt() and 0xff
                            if (length and 0x80 != 0) length = ((length and 0x7f) shl 8) or (bytes[p++].toInt() and 0xff)
                            pool.add(String(bytes, p, length, Charsets.UTF_8))
                        } else {
                            var length = b.getShort(p).toInt() and 0xffff
                            p += 2
                            if (length and 0x8000 != 0) {
                                length = ((length and 0x7fff) shl 16) or (b.getShort(p).toInt() and 0xffff)
                                p += 2
                            }
                            pool.add(String(bytes, p, length * 2, Charsets.UTF_16LE))
                        }
                    }
                }
                0x0100 -> {
                    val uri = b.getInt(at + 20)
                    prefixes[uri] = str(b.getInt(at + 16))
                    pending.add(uri)
                }
                0x0102 -> {
                    val indent = "    ".repeat(depth)
                    out.append(indent).append('<').append(str(b.getInt(at + 20)))
                    pending.forEach { out.append('\n').append(indent).append("    xmlns:").append(prefixes[it]).append("=\"").append(str(it)).append('"') }
                    pending.clear()
                    val first = at + 16 + (b.getShort(at + 24).toInt() and 0xffff)
                    val each = b.getShort(at + 26).toInt() and 0xffff
                    val count = b.getShort(at + 28).toInt() and 0xffff
                    for (i in 0 until count) {
                        val a = first + i * each
                        val ns = b.getInt(a)
                        val raw = b.getInt(a + 8)
                        val dataType = bytes[a + 15].toInt() and 0xff
                        val data = b.getInt(a + 16)
                        val value = when {
                            raw >= 0 -> str(raw)
                            dataType == 0x03 -> str(data)
                            dataType == 0x12 -> (data != 0).toString()
                            dataType == 0x10 -> data.toString()
                            dataType == 0x01 -> "@0x" + Integer.toHexString(data)
                            else -> "0x" + Integer.toHexString(data)
                        }
                        out.append('\n').append(indent).append("    ")
                        prefixes[ns]?.let { out.append(it).append(':') }
                        out.append(str(b.getInt(a + 4))).append("=\"").append(value).append('"')
                    }
                    out.append(">\n")
                    depth++
                }
                0x0103 -> {
                    depth = maxOf(0, depth - 1)
                    out.append("    ".repeat(depth)).append("</").append(str(b.getInt(at + 20))).append(">\n")
                }
            }
            at += size
        }
        return out.toString()
    }

    // ----- Native programs -----

    fun elfReport(bytes: ByteArray): String {
        val wide = bytes[4].toInt() == 2
        val b = ByteBuffer.wrap(bytes).order(if (bytes[5].toInt() == 2) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN)
        val type = when (b.getShort(16).toInt()) {
            1 -> "object file"
            2 -> "program"
            3 -> "shared library or position-independent program"
            4 -> "core dump"
            else -> "file"
        }
        val machine = when (val m = b.getShort(18).toInt() and 0xffff) {
            3 -> "x86"
            8 -> "MIPS"
            40 -> "ARM (32-bit)"
            62 -> "x86-64"
            183 -> "ARM64"
            243 -> "RISC-V"
            else -> "machine $m"
        }
        return "ELF $type\n${if (wide) "64-bit" else "32-bit"} · $machine\n"
    }

    fun peReport(bytes: ByteArray): String {
        val b = little(bytes)
        val header = b.getInt(0x3C)
        if (header <= 0 || header + 24 > bytes.size || b.getInt(header) != 0x4550) return "DOS program\n"
        val machine = when (val m = b.getShort(header + 4).toInt() and 0xffff) {
            0x14c -> "x86"
            0x8664 -> "x86-64"
            0xaa64 -> "ARM64"
            else -> "machine 0x" + Integer.toHexString(m)
        }
        val dll = b.getShort(header + 22).toInt() and 0x2000 != 0
        return "Windows ${if (dll) "library (DLL)" else "program (EXE)"}\n$machine\n"
    }

    // ----- Office documents and e-books -----

    /** The text of a Word, Excel, PowerPoint, OpenDocument or EPUB file, without its layout. */
    fun documentText(name: String, bytes: ByteArray): String {
        val ext = extension(name)
        val parts = sortedMapOf<String, String>(compareBy<String> { it.filter(Char::isDigit).toIntOrNull() ?: 0 }.thenBy { it })
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name
                val wanted = when (ext) {
                    "docx", "dotx" -> path == "word/document.xml"
                    "pptx" -> path.startsWith("ppt/slides/slide") && path.endsWith(".xml")
                    "xlsx", "xlsm" -> path == "xl/sharedStrings.xml" || (path.startsWith("xl/worksheets/") && path.endsWith(".xml"))
                    "epub" -> path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm")
                    else -> path == "content.xml"
                }
                if (!wanted) continue
                // Capped, so a small file that unpacks to something enormous can't use up the phone's memory.
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                while (buffer.size() < MAX_PART) {
                    val n = zip.read(chunk)
                    if (n < 0) break
                    buffer.write(chunk, 0, n)
                }
                parts[path] = buffer.toString("UTF-8")
                total += buffer.size()
                if (total > MAX_PART * 4L) break
            }
        }
        val out = StringBuilder()
        if (ext == "xlsx" || ext == "xlsm") {
            val shared = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
                .findAll(parts.remove("xl/sharedStrings.xml").orEmpty())
                .map { plain(it.groupValues[1]) }.toList()
            val row = Regex("<row[ >].*?</row>", RegexOption.DOT_MATCHES_ALL)
            val cell = Regex("<c ([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL)
            parts.entries.forEachIndexed { index, (_, xml) ->
                out.appendLine("── Sheet ${index + 1} ──")
                for (r in row.findAll(xml)) {
                    if (out.length >= MAX_OUTPUT) break
                    out.appendLine(
                        cell.findAll(r.value).joinToString("\t") { c ->
                            val attributes = c.groupValues[1]
                            val inner = c.groupValues[2]
                            val value = Regex("<v>(.*?)</v>").find(inner)?.groupValues?.get(1)
                            when {
                                "t=\"s\"" in attributes -> shared.getOrNull(value?.toIntOrNull() ?: -1).orEmpty()
                                value != null -> plain(value)
                                else -> plain(inner)
                            }
                        },
                    )
                }
                out.appendLine()
            }
        } else {
            parts.values.forEachIndexed { index, xml ->
                if (out.length >= MAX_OUTPUT) return@forEachIndexed
                if (ext == "pptx") out.appendLine("── Slide ${index + 1} ──")
                val spaced = xml
                    .replace(Regex("<(style|script|head)[ >].*?</\\1>", RegexOption.DOT_MATCHES_ALL), "")
                    .replace(Regex("</(w:p|a:p|text:p|text:h|p|h[1-6]|li|div|tr)>|<(w:br|br|text:line-break)\\s*/>"), "\n")
                    .replace(Regex("<(w:tab|text:tab)\\s*/>"), "\t")
                out.appendLine(plain(spaced).replace(Regex("\n{3,}"), "\n\n").trim())
                out.appendLine()
            }
        }
        return out.toString().take(MAX_OUTPUT).trim()
    }

    private fun plain(xml: String): String = xml.replace(Regex("<[^>]*>"), "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&nbsp;", " ").replace("&amp;", "&")
}
