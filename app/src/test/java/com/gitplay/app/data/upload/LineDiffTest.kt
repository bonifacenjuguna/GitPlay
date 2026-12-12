package com.gitplay.app.data.upload

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineDiffTest {
    private fun lines(n: Int) = (1..n).joinToString("\n") { "line $it" } + "\n"

    @Test fun newFileIsAllAdded() {
        val d = LineDiff.compute(null, "a\nb\n")
        assertEquals(2, d.added)
        assertEquals(0, d.removed)
        assertTrue(d.lines.all { it.kind == DiffKind.ADD })
    }

    @Test fun deletedFileIsAllRemoved() {
        val d = LineDiff.compute("a\nb\n", null)
        assertEquals(0, d.added)
        assertEquals(2, d.removed)
        assertTrue(d.lines.all { it.kind == DiffKind.DEL })
    }

    @Test fun editShowsOneRemovalAndOneAdditionWithNumbers() {
        val d = LineDiff.compute(lines(10), lines(10).replace("line 5\n", "line five\n"))
        assertEquals(1, d.added)
        assertEquals(1, d.removed)
        val del = d.lines.single { it.kind == DiffKind.DEL }
        val add = d.lines.single { it.kind == DiffKind.ADD }
        assertEquals(5, del.oldNo)
        assertEquals(5, add.newNo)
        assertEquals("line five", add.text)
    }

    @Test fun farApartChangesFoldTheMiddle() {
        val d = LineDiff.compute(lines(40), lines(40).replace("line 2\n", "two\n").replace("line 38\n", "thirty-eight\n"))
        assertTrue(d.lines.any { it.kind == DiffKind.GAP && it.folded > 10 })
    }

    @Test fun lineEndingsAloneAreNotAChange() {
        val d = LineDiff.compute("a\r\nb\r\n", "a\nb\n")
        assertFalse(d.changed)
        assertTrue(d.lines.isEmpty())
    }
}
