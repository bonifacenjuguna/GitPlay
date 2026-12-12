package com.gitplay.app.data.upload

/**
 * The archive and compression formats GitPlay recognises. Pure Kotlin (no Android types), so it can be unit-tested.
 *
 * The format is decided from the file's first bytes, not from its name: a download called "backup.zip" that is really a
 * .tar.gz still opens, and a file with no extension at all can be recognised. The name is only a fallback and a hint.
 */
enum class ArchiveFormat(
    /** Short badge text shown on the card. */
    val label: String,
    /** Longer name used in sentences. */
    val title: String,
    /** True when the format holds many files (as opposed to one compressed file such as `data.csv.gz`). */
    val multiFile: Boolean = true,
    /** False for formats we can recognise but not open (so we can say so clearly instead of failing mysteriously). */
    val supported: Boolean = true,
) {
    ZIP("ZIP", "ZIP archive"),
    TAR("TAR", "TAR archive"),
    TAR_GZ("TAR.GZ", "gzip-compressed TAR"),
    TAR_BZ2("TAR.BZ2", "bzip2-compressed TAR"),
    TAR_XZ("TAR.XZ", "xz-compressed TAR"),
    SEVEN_Z("7Z", "7-Zip archive"),
    RAR("RAR", "RAR archive"),
    GZ("GZ", "gzip file", multiFile = false),
    BZ2("BZ2", "bzip2 file", multiFile = false),
    XZ("XZ", "xz file", multiFile = false),
    ZSTD("ZST", "Zstandard file", multiFile = false, supported = false);

    /** True for formats that can carry a password. */
    val canBeEncrypted: Boolean
        get() = this == ZIP || this == SEVEN_Z || this == RAR

    /** The compression layer around a tar stream, or null when this is not a tar flavour. */
    val tarCompression: Compression?
        get() = when (this) {
            TAR -> Compression.NONE
            TAR_GZ -> Compression.GZIP
            TAR_BZ2 -> Compression.BZIP2
            TAR_XZ -> Compression.XZ
            else -> null
        }

    enum class Compression { NONE, GZIP, BZIP2, XZ }

    companion object {
        private val BY_SUFFIX: List<Pair<String, ArchiveFormat>> = listOf(
            ".tar.gz" to TAR_GZ, ".tgz" to TAR_GZ, ".taz" to TAR_GZ,
            ".tar.bz2" to TAR_BZ2, ".tbz2" to TAR_BZ2, ".tbz" to TAR_BZ2, ".tb2" to TAR_BZ2,
            ".tar.xz" to TAR_XZ, ".txz" to TAR_XZ,
            ".tar.zst" to ZSTD, ".tzst" to ZSTD, ".zst" to ZSTD,
            ".tar" to TAR,
            ".zip" to ZIP, ".cbz" to ZIP,
            ".7z" to SEVEN_Z, ".cb7" to SEVEN_Z,
            ".rar" to RAR, ".cbr" to RAR,
            ".gz" to GZ, ".bz2" to BZ2, ".xz" to XZ,
        )

        /** What the file name suggests, or null when it does not look like an archive. */
        fun guessFromName(name: String): ArchiveFormat? {
            val lower = name.lowercase()
            return BY_SUFFIX.firstOrNull { lower.endsWith(it.first) }?.second
        }

        /** True when the name ends with something GitPlay can open (zstd is recognised, but not openable). */
        fun isOpenableName(name: String): Boolean = guessFromName(name)?.supported == true

        /**
         * The outer container, judged from the first bytes of the file. For gzip, bzip2 and xz this returns the plain
         * compressed-file format; call [refineCompressed] with the first bytes of the *decompressed* data to find out
         * whether it is really a tar.
         */
        fun fromMagic(head: ByteArray): ArchiveFormat? {
            fun starts(vararg sig: Int): Boolean =
                head.size >= sig.size && sig.indices.all { (head[it].toInt() and 0xff) == sig[it] }
            return when {
                starts(0x50, 0x4B, 0x03, 0x04) || starts(0x50, 0x4B, 0x05, 0x06) || starts(0x50, 0x4B, 0x07, 0x08) -> ZIP
                starts(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> SEVEN_Z
                starts(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07) -> RAR
                starts(0x1F, 0x8B) -> GZ
                starts(0x42, 0x5A, 0x68) -> BZ2
                starts(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00) -> XZ
                starts(0x28, 0xB5, 0x2F, 0xFD) -> ZSTD
                looksLikeTar(head) -> TAR
                else -> null
            }
        }

        /** Turns GZ / BZ2 / XZ into their tar flavour when the decompressed bytes start with a tar header. */
        fun refineCompressed(outer: ArchiveFormat, decompressedHead: ByteArray): ArchiveFormat {
            if (!looksLikeTar(decompressedHead)) return outer
            return when (outer) {
                GZ -> TAR_GZ
                BZ2 -> TAR_BZ2
                XZ -> TAR_XZ
                else -> outer
            }
        }

        /** RAR 5 starts with the same bytes as RAR 4 plus `01 00`; RAR 4 has `00`. */
        fun isRar5(head: ByteArray): Boolean =
            head.size >= 8 && (head[6].toInt() and 0xff) == 0x01 && (head[7].toInt() and 0xff) == 0x00

        /**
         * A tar header is one 512-byte block. Modern tars carry "ustar" at byte 257; very old ones do not, so as a second
         * chance the header checksum (octal, bytes 148..155) is checked against the block, which random data will not match.
         */
        fun looksLikeTar(block: ByteArray): Boolean {
            if (block.size < 512) return false
            val magic = String(block, 257, 5, Charsets.ISO_8859_1)
            if (magic == "ustar") return true
            val field = String(block, 148, 8, Charsets.ISO_8859_1).trim { it == ' ' || it == '\u0000' }
            if (field.isEmpty() || !field.all { it in '0'..'7' }) return false
            val expected = field.toIntOrNull(8) ?: return false
            var sum = 0
            for (i in 0 until 512) sum += if (i in 148..155) 0x20 else (block[i].toInt() and 0xff)
            return sum == expected && sum > 0
        }

        /** `data.csv.gz` -> `data.csv`; used as the file name inside a single-file compressed source. */
        fun innerName(name: String, format: ArchiveFormat): String {
            val lower = name.lowercase()
            val suffix = when (format) {
                GZ -> listOf(".gz", ".z")
                BZ2 -> listOf(".bz2", ".bz")
                XZ -> listOf(".xz")
                else -> emptyList()
            }.firstOrNull { lower.endsWith(it) && name.length > it.length }
            return if (suffix != null) name.dropLast(suffix.length) else "$name.out"
        }
    }
}
