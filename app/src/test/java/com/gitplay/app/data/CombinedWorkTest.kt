package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CombinedWorkTest {
    private fun item(kind: CombinedKind, n: String, account: String = "a") = CombinedItem("GL", account, kind, "g/p", n, "t$n", "")

    @Test
    fun reviewsComeFirstAndKeepTheirOrder() {
        val out = orderCombined(listOf(item(CombinedKind.ASSIGNED, "1"), item(CombinedKind.REVIEW, "2"), item(CombinedKind.REVIEW, "3")))
        assertEquals(listOf("2", "3", "1"), out.map { it.number })
    }

    @Test
    fun theSameItemTwiceShowsOnce() {
        assertEquals(1, orderCombined(listOf(item(CombinedKind.REVIEW, "2"), item(CombinedKind.REVIEW, "2"))).size)
    }

    @Test
    fun twoAccountsOnOnePlatformStayApart() {
        assertEquals(2, orderCombined(listOf(item(CombinedKind.REVIEW, "2", "a"), item(CombinedKind.REVIEW, "2", "b"))).size)
    }

    @Test
    fun marksHaveTheirColors() {
        assertEquals(0xFFE8590C, markColor("GL"))
        assertEquals(0xFF57606A, markColor("GH"))
    }
}
