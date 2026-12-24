package com.gitplay.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BlameTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    @Test
    fun readsRanges() {
        val range = Blame.parse(
            json(
                """{"data":{"repository":{"object":{"blame":{"ranges":[{"startingLine":1,"endingLine":3,
                "commit":{"oid":"abc","messageHeadline":"first","committedDate":"2026-01-01T00:00:00Z",
                "author":{"name":"A","user":null}}}]}}}}}""",
            ),
        ).single()
        assertEquals(3, range.end)
        assertEquals("A", range.author)
    }

    @Test
    fun reportsGitHubsReason() {
        assertThrows(HistoryException::class.java) { Blame.parse(json("""{"errors":[{"message":"nope"}]}""")) }
    }
}
