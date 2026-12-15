package com.gitplay.app.ui.auth

import com.gitplay.app.ui.code.PatchKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewDiffTest {
    private val diff = """
        diff --git a/old/Name.kt b/new/Name.kt
        similarity index 90%
        rename from old/Name.kt
        rename to new/Name.kt
        --- a/old/Name.kt
        +++ b/new/Name.kt
        @@ -1,3 +1,3 @@
         keep
        -- a dash comment
        +added
        diff --git a/b.txt b/b.txt
        @@ -5,1 +5,2 @@
         five
        +six
    """.trimIndent()

    @Test fun splitsFilesAndPaths() {
        val files = splitFiles(diff)
        assertEquals(listOf("new/Name.kt", "b.txt"), files.map { it.path })
        assertEquals("old/Name.kt", files[0].oldPath)
    }

    @Test fun keepsDeletedLinesThatLookLikeHeaders() {
        val first = splitFiles(diff)[0]
        assertEquals(1, first.removed)
        assertEquals(1, first.added)
    }

    @Test fun numbersLinesFromTheHunk() {
        val second = splitFiles(diff)[1].lines
        val added = second.first { it.kind == PatchKind.ADD }
        assertEquals(6, added.newNo)
    }
}
