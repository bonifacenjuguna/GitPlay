package com.gitplay.app.local

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRepoStoreTest {
    private fun store(): LocalRepoStore = LocalRepoStore(Files.createTempDirectory("repos").toFile())

    @Test
    fun blobShaMatchesGit() {
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", LocalRepoStore.blobSha("hello\n".toByteArray()))
    }

    @Test
    fun commitThenStatus() {
        val s = store()
        val id = s.create("demo").id
        s.import(id, "src/a.txt", "one".byteInputStream())
        s.commit(id, "first")
        assertTrue(s.status(id).clean)
        s.remove(id, "src/a.txt")
        assertEquals(listOf("src/a.txt"), s.status(id).deleted)
    }

    @Test
    fun pathsCannotEscape() {
        val s = store()
        val id = s.create("demo").id
        assertThrows(IllegalArgumentException::class.java) { s.file(id, "../x") }
        assertThrows(IllegalArgumentException::class.java) { s.file(id, ".git/config") }
    }
}
