package com.gitplay.app.data

import com.gitplay.app.data.model.GhTreeEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRenameTest {
    private fun blob(path: String, sha: String = "s-$path") = GhTreeEntry(path = path, type = "blob", sha = sha)
    private fun dir(path: String) = GhTreeEntry(path = path, type = "tree", mode = "040000")

    private val tree = listOf(
        blob("README.md"),
        dir("docs"), blob("docs/a.md"), dir("docs/img"), blob("docs/img/x.png"),
        dir("docsmore"), blob("docsmore/b.md"),
        blob("notes"),
    )

    private fun blocked(to: String, from: String = "docs") =
        (planFolderRename(tree, from, to) as FolderRenameCheck.Blocked).reason

    @Test
    fun movesEveryFileUnderTheFolderAndNothingElse() {
        val ready = planFolderRename(tree, "docs", "guide") as FolderRenameCheck.Ready
        assertEquals(listOf("docs/a.md", "docs/img/x.png"), ready.moves.map { it.path })
    }

    @Test
    fun aSiblingWithTheSamePrefixIsNotTouched() {
        val ready = planFolderRename(tree, "docs", "guide") as FolderRenameCheck.Ready
        assertTrue(ready.moves.none { it.path.startsWith("docsmore") })
    }

    @Test
    fun slashesAroundThePathAreIgnored() {
        assertTrue(planFolderRename(tree, "/docs/", " /guide/ ") is FolderRenameCheck.Ready)
    }

    @Test
    fun moveIntoAnotherFolderIsAllowed() {
        assertTrue(planFolderRename(tree, "docs", "site/guide") is FolderRenameCheck.Ready)
    }

    @Test
    fun emptyAndUnchangedNamesAreRejected() {
        assertEquals("Enter a folder name.", blocked(""))
        assertEquals("Enter a folder name.", blocked("  /  "))
        assertEquals("That is already the folder’s name.", blocked("docs"))
    }

    @Test
    fun aFolderCannotMoveIntoItself() {
        assertEquals("A folder can’t be moved inside itself.", blocked("docs/inner"))
    }

    @Test
    fun anExistingNameIsRejected() {
        assertTrue(blocked("docsmore").contains("already exists"))
        assertTrue(blocked("README.md").contains("already exists"))
    }

    @Test
    fun aFileInTheWayIsRejected() {
        assertTrue(blocked("notes/guide").contains("is a file"))
    }

    @Test
    fun invalidSegmentsAreRejected() {
        listOf("a//b", "a/../b", "./x", ".git", "a/.GIT/b", "a\\b").forEach {
            assertEquals("That isn’t a valid folder path.", blocked(it))
        }
    }

    @Test
    fun aFolderWithoutFilesIsRejected() {
        assertTrue(blocked("x", from = "missing").contains("Couldn’t find any files"))
    }

    @Test
    fun submodulesMoveToo() {
        val withModule = tree + GhTreeEntry(path = "docs/vendor", type = "commit", sha = "m1", mode = "160000")
        val ready = planFolderRename(withModule, "docs", "guide") as FolderRenameCheck.Ready
        assertTrue(ready.moves.any { it.path == "docs/vendor" && it.type == "commit" })
    }
}
