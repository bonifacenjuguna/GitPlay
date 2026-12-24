package com.gitplay.app.data

import com.gitplay.app.data.inspect.FileInspect
import com.gitplay.app.data.inspect.FileKind
import com.gitplay.app.data.upload.ArchiveEngine
import com.gitplay.app.data.upload.ArchiveFormat
import com.gitplay.app.data.upload.ArchiveSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileInspectTest {
    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test fun jarIsAnArchiveAndTextStaysText() {
        assertEquals(FileKind.ARCHIVE, FileInspect.kindOf("lib.jar", zip("a.txt" to "hi")))
        assertEquals(FileKind.OTHER, FileInspect.kindOf("notes.jar", "just text".toByteArray()))
    }

    @Test fun documentTextIsRead() {
        val docx = zip("word/document.xml" to "<w:p><w:t>a &amp; b</w:t></w:p><w:p><w:t>two</w:t></w:p>")
        assertEquals("a & b\ntwo", FileInspect.documentText("x.docx", docx))
    }

    @Test fun archiveEntriesCanBeListedAndRead() {
        val file = File.createTempFile("t", ".jar").apply { writeBytes(zip("d/a.txt" to "one", "b.txt" to "two")); deleteOnExit() }
        val spec = ArchiveSpec(file, ArchiveFormat.ZIP, "t.jar")
        val entries = ArchiveEngine.list(spec, {})
        assertEquals(listOf("d/a.txt", "b.txt"), entries.map { it.name })
        assertEquals("two", String(ArchiveEngine.read(spec, entries[1].ordinal, 100, {})))
    }

    @Test fun hexRowShowsOffsetBytesAndText() {
        val row = FileInspect.hexRow("AB".toByteArray(), 0)
        assertTrue(row.startsWith("00000000  41 42"))
        assertTrue(row.endsWith("AB"))
    }
}
