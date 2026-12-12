package com.gitplay.app.data

/** A line that contains the searched text. [number] starts at 1. */
data class LineHit(val number: Int, val text: String)

/** Same clean-up the file viewer applies, so line contents and columns agree. */
private fun normalise(text: String) = text.replace("\r", "").replace("\t", "    ")

fun findLines(text: String, needle: String): List<LineHit> {
    if (needle.isBlank()) return emptyList()
    return normalise(text).split('\n').mapIndexedNotNull { i, line ->
        if (line.contains(needle, ignoreCase = true)) LineHit(i + 1, line) else null
    }
}

/**
 * GitHub matches words, not exact text. So try the whole phrase first, then single words (longest first),
 * and return the one that was found together with its lines. Qualifiers such as "language:kotlin" are ignored.
 */
fun locate(text: String, query: String): Pair<String, List<LineHit>> {
    val words = query.replace("\"", " ").split(' ')
        .filter { it.isNotBlank() && ':' !in it && it !in setOf("AND", "OR", "NOT") }
    val candidates = listOf(words.joinToString(" ")) + words.sortedByDescending { it.length }
    for (needle in candidates) {
        val hits = findLines(text, needle)
        if (hits.isNotEmpty()) return needle to hits
    }
    return "" to emptyList()
}
