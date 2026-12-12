package com.gitplay.app.data.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadPlannerTest {
    private fun entry(path: String, content: String = path) =
        ScannedEntry(path, content.length.toLong(), UploadRules.gitBlobSha(content.toByteArray()), false, path)

    private fun zip(vararg paths: String, strip: Boolean = true) = PlanSource(
        1, SourceKind.ARCHIVE, "repo.zip", extract = true, stripWrapper = strip, includeFolderName = true, entries = paths.map { entry(it) },
    )

    @Test fun blobShaMatchesGit() {
        // `printf 'hello\n' | git hash-object --stdin`
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", UploadRules.gitBlobSha("hello\n".toByteArray()))
    }

    @Test fun unsafePathsAreRejected() {
        assertNull(UploadRules.splitPath("../evil.txt"))
        assertNull(UploadRules.splitPath("a/../../b"))
        assertEquals(listOf("a", "b.txt"), UploadRules.splitPath("\\a\\\\b.txt"))
    }

    @Test fun dirRejectsGit() {
        assertNull(UploadRules.cleanDir("x/.git"))
        assertEquals("a/b", UploadRules.cleanDir("/a//b/"))
        assertEquals("", UploadRules.cleanDir(""))
    }

    @Test fun wrapperIsRemovedIgnoringMacJunk() {
        val src = zip("repo-main/a.txt", "repo-main/src/b.kt", "__MACOSX/repo-main/._a.txt")
        val items = UploadPlanner.buildPlan(listOf(src), "docs", skipJunk = true).items
        assertEquals(listOf("docs/a.txt", "docs/src/b.kt"), items.filter { it.skip == null }.map { it.path })
        assertEquals(SkipReason.JUNK, items.single { it.path.contains("MACOSX") }.skip)
    }

    @Test fun noWrapperWhenFilesSitAtTheTop() {
        val src = zip("README.md", "src/a.kt")
        assertNull(UploadPlanner.wrapperOf(src.entries!!))
        assertEquals(listOf("README.md", "src/a.kt"), UploadPlanner.buildPlan(listOf(src), "", true).items.map { it.path })
    }

    @Test fun wrapperKeptWhenSwitchedOff() {
        val src = zip("repo-main/a.txt", strip = false)
        assertEquals("repo-main/a.txt", UploadPlanner.buildPlan(listOf(src), "", true).items.single().path)
    }

    @Test fun zipIsAFileUnlessExtracted() {
        val src = PlanSource(1, SourceKind.ARCHIVE, "a.zip", extract = false, stripWrapper = true, includeFolderName = true, entries = listOf(entry("a.zip")))
        assertEquals("up/a.zip", UploadPlanner.buildPlan(listOf(src), "up", true).items.single().path)
    }

    @Test fun laterDuplicateWins() {
        val a = PlanSource(1, SourceKind.FILE, "x.txt", false, true, true, listOf(entry("x.txt", "one")))
        val b = PlanSource(2, SourceKind.FILE, "x.txt", false, true, true, listOf(entry("x.txt", "two")))
        val items = UploadPlanner.buildPlan(listOf(a, b), "", true).items
        assertEquals(SkipReason.OVERRIDDEN, items[0].skip)
        assertNull(items[1].skip)
    }

    @Test fun statusesComeFromComparingShas() {
        val same = entry("same.txt")
        val changed = entry("changed.txt", "new")
        val fresh = entry("fresh.txt")
        val remote = RemoteIndex(
            mapOf(
                "same.txt" to RemoteBlob(same.sha!!, "100644"),
                "changed.txt" to RemoteBlob("deadbeef", "100755"),
                "old.txt" to RemoteBlob("1", "100644"),
            ),
            emptySet(), complete = true,
        )
        val src = PlanSource(1, SourceKind.FOLDER, "f", false, true, false, listOf(same, changed, fresh))
        val plan = UploadPlanner.buildPlan(listOf(src), "", true)
        val rows = UploadPlanner.evaluate(plan.items, remote, "", deleteMissing = true).associateBy { it.path }
        assertEquals(ChangeStatus.UNCHANGED, rows.getValue("same.txt").status)
        assertEquals(ChangeStatus.MODIFIED, rows.getValue("changed.txt").status)
        assertEquals("100755", rows.getValue("changed.txt").mode)
        assertEquals(ChangeStatus.NEW, rows.getValue("fresh.txt").status)
        assertEquals(ChangeStatus.DELETE, rows.getValue("old.txt").status)
    }

    @Test fun fileVersusFolderConflict() {
        val remote = RemoteIndex(mapOf("a" to RemoteBlob("1", "100644")), emptySet(), complete = true)
        val src = PlanSource(1, SourceKind.FOLDER, "f", false, true, false, listOf(entry("a/b.txt")))
        val rows = UploadPlanner.evaluate(UploadPlanner.buildPlan(listOf(src), "", true).items, remote, "", false)
        assertTrue(rows.single().status == ChangeStatus.CONFLICT)
    }

    @Test fun deleteNeverRunsForAnEmptyUpload() {
        val remote = RemoteIndex(mapOf("a" to RemoteBlob("1", "100644")), emptySet(), complete = true)
        assertTrue(UploadPlanner.evaluate(emptyList(), remote, "", deleteMissing = true).isEmpty())
    }
}
