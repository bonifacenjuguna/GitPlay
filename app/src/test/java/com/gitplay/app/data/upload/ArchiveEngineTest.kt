package com.gitplay.app.data.upload

import net.lingala.zip4j.io.outputstream.ZipOutputStream as Zip4jOutput
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveEngineTest {
    @get:Rule val tmp = TemporaryFolder()

    private val files = linkedMapOf(
        "repo-main/README.md" to "# hello\n",
        "repo-main/src/App.kt" to "fun main() {}\n",
        "repo-main/docs/empty.txt" to "",
    )

    private fun spec(file: File, format: ArchiveFormat, password: String? = null, name: String = file.name) =
        ArchiveSpec(file, format, name, password?.toCharArray())

    private fun scan(spec: ArchiveSpec) = ArchiveEngine.scan(spec, {}, {})

    private fun assertScanMatches(result: ScanResult) {
        assertEquals(files.keys.sortedBy { it.lowercase() }, result.entries.map { it.path })
        for (e in result.entries) {
            assertEquals(UploadRules.gitBlobSha(files.getValue(e.path).toByteArray()), e.sha)
            assertEquals(files.getValue(e.path).length.toLong(), e.size)
        }
    }

    private fun makeZip(): File {
        val f = tmp.newFile("a.zip")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            z.putNextEntry(ZipEntry("repo-main/")); z.closeEntry()
            for ((name, text) in files) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
        }
        return f
    }

    private fun makeTarGz(): File {
        val f = tmp.newFile("a.tar.gz")
        TarArchiveOutputStream(GzipCompressorOutputStream(FileOutputStream(f))).use { t ->
            for ((name, text) in files) {
                val e = TarArchiveEntry(name); e.size = text.length.toLong()
                t.putArchiveEntry(e); t.write(text.toByteArray()); t.closeArchiveEntry()
            }
        }
        return f
    }

    private fun make7z(): File {
        val f = tmp.newFile("a.7z")
        SevenZOutputFile(f).use { out ->
            for ((name, text) in files) {
                val e = SevenZArchiveEntry(); e.name = name; e.size = text.length.toLong()
                out.putArchiveEntry(e); out.write(text.toByteArray()); out.closeArchiveEntry()
            }
        }
        return f
    }

    private fun makeEncryptedZip(method: EncryptionMethod, password: String): File {
        val f = tmp.newFile("locked-${method.name}.zip")
        Zip4jOutput(FileOutputStream(f), password.toCharArray()).use { z ->
            for ((name, text) in files) {
                val p = ZipParameters()
                p.isEncryptFiles = true
                p.encryptionMethod = method
                if (method == EncryptionMethod.AES) p.aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                p.fileNameInZip = name
                z.putNextEntry(p); z.write(text.toByteArray()); z.closeEntry()
            }
        }
        return f
    }

    @Test fun zipIsScannedAndDetected() {
        val f = makeZip()
        assertEquals(ArchiveFormat.ZIP, ArchiveEngine.detect(f, "whatever.bin"))
        assertScanMatches(scan(spec(f, ArchiveFormat.ZIP)))
    }

    @Test fun tarGzIsDetectedByContentEvenWithTheWrongName() {
        val f = makeTarGz()
        assertEquals(ArchiveFormat.TAR_GZ, ArchiveEngine.detect(f, "pretending.zip"))
        assertScanMatches(scan(spec(f, ArchiveFormat.TAR_GZ)))
    }

    @Test fun sevenZIsScanned() {
        val f = make7z()
        assertEquals(ArchiveFormat.SEVEN_Z, ArchiveEngine.detect(f, "x"))
        assertScanMatches(scan(spec(f, ArchiveFormat.SEVEN_Z)))
    }

    @Test fun singleGzipFileGetsItsInnerName() {
        val f = tmp.newFile("dump.sql.gz")
        GzipCompressorOutputStream(FileOutputStream(f)).use { it.write("select 1;\n".toByteArray()) }
        val result = scan(spec(f, ArchiveFormat.GZ))
        assertEquals(listOf("dump.sql"), result.entries.map { it.path })
    }

    @Test fun extractWritesOnlyTheRequestedEntries() {
        for ((format, file) in listOf(ArchiveFormat.ZIP to makeZip(), ArchiveFormat.TAR_GZ to makeTarGz(), ArchiveFormat.SEVEN_Z to make7z())) {
            val s = spec(file, format)
            val scanned = scan(s)
            val wanted = scanned.entries.filter { it.path.endsWith("App.kt") }
            val dir = tmp.newFolder()
            val out = ArchiveEngine.extract(s, wanted.map { it.key }.toSet(), dir, {}, {})
            assertEquals("$format", 1, out.size)
            assertEquals("$format", files.getValue("repo-main/src/App.kt"), out.getValue(wanted.single().key).readText())
        }
    }

    @Test fun encryptedZipAsksForAPasswordThenOpens() {
        for (method in listOf(EncryptionMethod.ZIP_STANDARD, EncryptionMethod.AES)) {
            val f = makeEncryptedZip(method, "s3cret")
            try {
                scan(spec(f, ArchiveFormat.ZIP))
                fail("$method: should ask for a password")
            } catch (e: PasswordNeeded) {
                assertFalse(e.wrong)
            }
            try {
                scan(spec(f, ArchiveFormat.ZIP, password = "nope"))
                fail("$method: wrong password must not pass")
            } catch (e: PasswordNeeded) {
                assertTrue(e.wrong)
            }
            val result = scan(spec(f, ArchiveFormat.ZIP, password = "s3cret"))
            assertScanMatches(result)
            assertTrue(result.encrypted)
        }
    }

    @Test fun unsafePathsAreRefused() {
        val f = tmp.newFile("evil.zip")
        ZipOutputStream(FileOutputStream(f)).use { z -> z.putNextEntry(ZipEntry("../escape.txt")); z.write(1); z.closeEntry() }
        try {
            scan(spec(f, ArchiveFormat.ZIP))
            fail("a path that escapes must be refused")
        } catch (e: ScanFailure) {
            assertTrue(e.message.orEmpty().contains("unsafe"))
        }
    }

    @Test fun junkAndGitFoldersAreIgnored() {
        val f = tmp.newFile("g.zip")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            for (n in listOf(".git/config", "node_modules/x/index.js", "keep.txt")) { z.putNextEntry(ZipEntry(n)); z.write(65); z.closeEntry() }
        }
        val r = scan(spec(f, ArchiveFormat.ZIP))
        assertEquals(listOf("keep.txt"), r.entries.map { it.path })
        assertEquals(2, r.ignored)
    }
}
