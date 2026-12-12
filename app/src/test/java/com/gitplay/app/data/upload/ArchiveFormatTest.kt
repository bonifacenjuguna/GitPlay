package com.gitplay.app.data.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveFormatTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun namesAreRecognised() {
        assertEquals(ArchiveFormat.TAR_GZ, ArchiveFormat.guessFromName("Project.TAR.GZ"))
        assertEquals(ArchiveFormat.TAR_GZ, ArchiveFormat.guessFromName("a.tgz"))
        assertEquals(ArchiveFormat.TAR_BZ2, ArchiveFormat.guessFromName("a.tar.bz2"))
        assertEquals(ArchiveFormat.TAR_XZ, ArchiveFormat.guessFromName("a.txz"))
        assertEquals(ArchiveFormat.SEVEN_Z, ArchiveFormat.guessFromName("a.7z"))
        assertEquals(ArchiveFormat.RAR, ArchiveFormat.guessFromName("a.rar"))
        assertEquals(ArchiveFormat.GZ, ArchiveFormat.guessFromName("dump.sql.gz"))
        assertEquals(ArchiveFormat.ZSTD, ArchiveFormat.guessFromName("a.tar.zst"))
        assertNull(ArchiveFormat.guessFromName("report.docx"))
        assertNull(ArchiveFormat.guessFromName("notes.txt"))
    }

    @Test fun zstdIsRecognisedButNotOpenable() {
        assertFalse(ArchiveFormat.isOpenableName("a.tar.zst"))
        assertTrue(ArchiveFormat.isOpenableName("a.zip"))
    }

    @Test fun magicBytesBeatTheName() {
        assertEquals(ArchiveFormat.ZIP, ArchiveFormat.fromMagic(bytes(0x50, 0x4B, 0x03, 0x04, 0)))
        assertEquals(ArchiveFormat.SEVEN_Z, ArchiveFormat.fromMagic(bytes(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C, 0, 4)))
        assertEquals(ArchiveFormat.RAR, ArchiveFormat.fromMagic(bytes(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)))
        assertEquals(ArchiveFormat.GZ, ArchiveFormat.fromMagic(bytes(0x1F, 0x8B, 8)))
        assertEquals(ArchiveFormat.BZ2, ArchiveFormat.fromMagic(bytes(0x42, 0x5A, 0x68, 0x39)))
        assertEquals(ArchiveFormat.XZ, ArchiveFormat.fromMagic(bytes(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00)))
        assertEquals(ArchiveFormat.ZSTD, ArchiveFormat.fromMagic(bytes(0x28, 0xB5, 0x2F, 0xFD)))
        assertNull(ArchiveFormat.fromMagic("just some text".toByteArray()))
        assertNull(ArchiveFormat.fromMagic(ByteArray(0)))
    }

    @Test fun rar4AndRar5AreTold() {
        assertFalse(ArchiveFormat.isRar5(bytes(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x00)))
        assertTrue(ArchiveFormat.isRar5(bytes(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)))
    }

    private fun tarBlock(withUstar: Boolean): ByteArray {
        val block = ByteArray(512)
        "hello.txt".toByteArray().copyInto(block)
        if (withUstar) "ustar".toByteArray().copyInto(block, 257)
        // checksum: sum of all bytes with the checksum field read as spaces, written as 6 octal digits, NUL, space
        for (i in 148..155) block[i] = 0x20
        val sum = block.sumOf { it.toInt() and 0xff }
        val text = String.format("%06o", sum)
        text.toByteArray().copyInto(block, 148)
        block[154] = 0
        block[155] = 0x20
        return block
    }

    @Test fun tarHeadersAreRecognisedWithAndWithoutUstar() {
        assertTrue(ArchiveFormat.looksLikeTar(tarBlock(withUstar = true)))
        assertTrue(ArchiveFormat.looksLikeTar(tarBlock(withUstar = false)))
        assertFalse(ArchiveFormat.looksLikeTar(ByteArray(512) { (it * 7).toByte() }))
        assertFalse(ArchiveFormat.looksLikeTar(ByteArray(100)))
        assertEquals(ArchiveFormat.TAR_GZ, ArchiveFormat.refineCompressed(ArchiveFormat.GZ, tarBlock(true)))
        assertEquals(ArchiveFormat.GZ, ArchiveFormat.refineCompressed(ArchiveFormat.GZ, "plain".toByteArray()))
    }

    @Test fun innerNameDropsTheCompressionSuffix() {
        assertEquals("dump.sql", ArchiveFormat.innerName("dump.sql.gz", ArchiveFormat.GZ))
        assertEquals("a.csv", ArchiveFormat.innerName("a.csv.XZ", ArchiveFormat.XZ))
        assertEquals("file.out", ArchiveFormat.innerName("file", ArchiveFormat.GZ))
    }
}
