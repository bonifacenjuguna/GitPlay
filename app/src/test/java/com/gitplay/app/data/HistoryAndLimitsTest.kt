package com.gitplay.app.data

import com.gitplay.app.ui.editor.CaretMoves
import com.gitplay.app.ui.editor.Typed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class HistoryAndLimitsTest {
    private val a = Entry("a")
    private val b = Entry("b")

    @Test
    fun appliesAChange() {
        assertEquals(mapOf("f" to b), TreeMath.apply(mapOf("f" to a), mapOf("f" to a), mapOf("f" to b)))
    }

    @Test
    fun refusesAConflict() {
        assertThrows(HistoryException::class.java) {
            TreeMath.apply(mapOf("f" to Entry("c")), mapOf("f" to a), mapOf("f" to b))
        }
    }

    @Test
    fun rateGateWaits() {
        var now = 100L
        val gate = RateGate { now }
        gate.record("core", 403) { if (it == "retry-after") "30" else null }
        assertEquals(30L, gate.waitFor("core"))
        now = 131
        assertNull(gate.waitFor("core"))
    }

    @Test
    fun commitTypeSwaps() {
        assertEquals("fix: crash", CommitType.apply("feat: crash", "fix"))
        assertEquals("crash", CommitType.apply("fix: crash", "fix"))
    }

    @Test
    fun downOnLastLineOpensOne() {
        assertEquals(Typed("ab\n", 3), CaretMoves.vertical(Typed("ab", 1), 1))
    }
}
