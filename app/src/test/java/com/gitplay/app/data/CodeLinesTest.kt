package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeLinesTest {
    private val code = "fun a() = 1\r\n\tval Total = a()\nprint(total)"

    @Test fun findsLinesIgnoringCase() =
        assertEquals(listOf(2, 3), findLines(code, "total").map { it.number })

    @Test fun fallsBackToOneWordAndSkipsQualifiers() {
        val (needle, hits) = locate(code, "missing print language:kotlin")
        assertEquals("print", needle)
        assertEquals(3, hits.single().number)
    }

    @Test fun nothingFound() = assertTrue(locate(code, "zzz").second.isEmpty())
}
