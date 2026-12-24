package com.gitplay.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Lines [start]..[end] (counted from 1) were last changed by one commit. */
data class BlameRange(val start: Int, val end: Int, val sha: String, val message: String, val date: String, val author: String)

/** Reads GitHub's GraphQL answer. Pure. */
object Blame {
    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.text() = if (this == null || this is JsonNull) "" else (this as? JsonPrimitive)?.content.orEmpty()

    fun parse(response: JsonObject): List<BlameRange> {
        val ranges = response["data"].obj()?.get("repository").obj()?.get("object").obj()?.get("blame").obj()?.get("ranges") as? JsonArray
        if (ranges == null) {
            val said = (response["errors"] as? JsonArray)?.firstOrNull().obj()?.get("message").text()
            throw HistoryException(said.ifBlank { "GitHub has no blame for this file." })
        }
        return ranges.mapNotNull { element ->
            val range = element.obj() ?: return@mapNotNull null
            val commit = range["commit"].obj() ?: return@mapNotNull null
            val author = commit["author"].obj()
            BlameRange(
                start = range["startingLine"].text().toIntOrNull() ?: return@mapNotNull null,
                end = range["endingLine"].text().toIntOrNull() ?: return@mapNotNull null,
                sha = commit["oid"].text(),
                message = commit["messageHeadline"].text(),
                date = commit["committedDate"].text(),
                author = author?.get("user").obj()?.get("login").text().ifBlank { author?.get("name").text() },
            )
        }
    }
}
