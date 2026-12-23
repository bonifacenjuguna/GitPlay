package com.gitplay.app.ui.editor

/** How the editor helps while you type. Saved in Settings and shared by the file editor and the repository editor. */
data class EditorSettings(
    val tabWidth: Int = 4,
    val useTabs: Boolean = false,
    val autoIndent: Boolean = true,
    val autoPair: Boolean = true,
    val highlightLine: Boolean = true,
    /** The device-file editor writes your changes a moment after you stop typing. */
    val autoSave: Boolean = true,
) {
    /** What one press of Tab inserts at the start of a line. */
    val indentUnit: String get() = if (useTabs) "\t" else " ".repeat(tabWidth.coerceIn(1, 8))
}

/** Text with a selection, as the pure rules see it. */
data class Typed(val text: String, val start: Int, val end: Int = start)

/**
 * Typing help with no Android in it, so it can be unit-tested: auto-indent, paired brackets and quotes, Tab, and
 * find and replace. [adjust] looks at one change the keyboard just made and, when it is a single typed character that
 * deserves help, returns the improved result. Anything else (paste, cut, undo, several characters at once) is left alone.
 */
object Assist {
    private val PAIRS = mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'', '`' to '`')
    private val CLOSERS = setOf(')', ']', '}', '"', '\'', '`')
    private val QUOTES = setOf('"', '\'', '`')

    /** Languages where a line ending in ":" starts an indented block. */
    private val COLON_BLOCKS = setOf("py", "pyw", "yml", "yaml")

    fun adjust(old: Typed, new: Typed, settings: EditorSettings, extension: String = ""): Typed? {
        if (new.start != new.end || old.start != old.end) return null
        val p = old.start
        val o = old.text
        val n = new.text

        if (n.length == o.length + 1 && new.start == p + 1 && n.regionMatches(0, o, 0, p) && n.regionMatches(p + 1, o, p, o.length - p)) {
            val c = n[p]
            val next = o.getOrNull(p)
            val prev = o.getOrNull(p - 1)
            return when {
                c == '\n' && settings.autoIndent -> newline(o, p, settings, extension.lowercase() in COLON_BLOCKS)
                c == '\t' && !settings.useTabs -> {
                    val col = p - (o.lastIndexOf('\n', p - 1) + 1)
                    val spaces = " ".repeat(settings.tabWidth - col % settings.tabWidth)
                    Typed(o.substring(0, p) + spaces + o.substring(p), p + spaces.length)
                }
                !settings.autoPair -> null
                c in CLOSERS && next == c -> Typed(o, p + 1) // typing the closer that is already there just steps over it
                c in PAIRS -> {
                    val closer = PAIRS.getValue(c)
                    val quote = c in QUOTES
                    when {
                        quote && prev != null && (prev.isLetterOrDigit() || prev == '\\') -> null // an apostrophe in a word, or an escaped quote
                        next != null && !(next.isWhitespace() || next in ")]}>,;:.") -> null // never wrap a word that follows
                        else -> Typed(o.substring(0, p) + c + closer + o.substring(p), p + 1)
                    }
                }
                else -> null
            }
        }

        // Backspace between an empty pair, "(|)", removes both halves.
        if (settings.autoPair && n.length == o.length - 1 && p > 0 && new.start == p - 1 &&
            n.regionMatches(0, o, 0, p - 1) && n.regionMatches(p - 1, o, p, o.length - p)
        ) {
            val opener = o[p - 1]
            if (PAIRS[opener] != null && o.getOrNull(p) == PAIRS[opener]) {
                return Typed(o.substring(0, p - 1) + o.substring(p + 1), p - 1)
            }
        }
        return null
    }

    private fun newline(o: String, p: Int, settings: EditorSettings, colonBlocks: Boolean): Typed {
        val lineStart = o.lastIndexOf('\n', p - 1) + 1
        val before = o.substring(lineStart, p)
        val indent = before.takeWhile { it == ' ' || it == '\t' }
        val last = before.trimEnd().lastOrNull()
        val opens = last != null && (last in "{[(" || (colonBlocks && last == ':'))
        val unit = settings.indentUnit
        val next = o.getOrNull(p)
        val closes = opens && last != null && last != ':' && next == PAIRS[last]
        return if (closes) {
            // "{|}" becomes an indented empty line between the brackets, with the closer on its own line.
            val middle = "\n" + indent + unit
            Typed(o.substring(0, p) + middle + "\n" + indent + o.substring(p), p + middle.length)
        } else {
            val inserted = "\n" + indent + (if (opens) unit else "")
            Typed(o.substring(0, p) + inserted + o.substring(p), p + inserted.length)
        }
    }

    // ---- Tab, and Shift-Tab ----

    /** Tab: indents every selected line, or inserts one indent unit at the cursor. */
    fun indent(t: Typed, settings: EditorSettings): Typed {
        val from = minOf(t.start, t.end)
        val to = maxOf(t.start, t.end)
        val text = t.text
        if (from == to) {
            val col = from - (text.lastIndexOf('\n', from - 1) + 1)
            val unit = if (settings.useTabs) "\t" else " ".repeat(settings.tabWidth - col % settings.tabWidth)
            return Typed(text.substring(0, from) + unit + text.substring(to), from + unit.length)
        }
        val unit = settings.indentUnit
        val first = text.lastIndexOf('\n', from - 1) + 1
        val lastEnd = text.indexOf('\n', to).let { if (it < 0) text.length else it }
        val lines = text.substring(first, lastEnd).split('\n')
        val starts = lineOffsets(lines, first)
        val out = text.substring(0, first) + lines.joinToString("\n") { if (it.isEmpty()) it else unit + it } + text.substring(lastEnd)
        fun moved(pos: Int) = pos + unit.length * lines.indices.count { lines[it].isNotEmpty() && starts[it] <= pos }
        return Typed(out, moved(t.start), moved(t.end))
    }

    /** Shift-Tab: removes up to one indent unit from the start of the cursor's line or of every selected line. */
    fun outdent(t: Typed, settings: EditorSettings): Typed {
        val from = minOf(t.start, t.end)
        val to = maxOf(t.start, t.end)
        val text = t.text
        val first = text.lastIndexOf('\n', from - 1) + 1
        val lastEnd = text.indexOf('\n', to).let { if (it < 0) text.length else it }
        val width = settings.tabWidth.coerceIn(1, 8)
        val lines = text.substring(first, lastEnd).split('\n')
        val starts = lineOffsets(lines, first)
        val cuts = lines.map { line -> if (line.startsWith("\t")) 1 else line.takeWhile { it == ' ' }.length.coerceAtMost(width) }
        val out = text.substring(0, first) + lines.indices.joinToString("\n") { lines[it].substring(cuts[it]) } + text.substring(lastEnd)
        fun moved(pos: Int) = pos - lines.indices.sumOf { minOf(cuts[it], maxOf(0, pos - starts[it])) }
        return Typed(out, moved(t.start), moved(t.end))
    }

    private fun lineOffsets(lines: List<String>, first: Int): IntArray {
        val at = IntArray(lines.size)
        var offset = first
        for (i in lines.indices) { at[i] = offset; offset += lines[i].length + 1 }
        return at
    }

    // ---- find and replace ----

    /** Every non-overlapping match, in order. Stops at [limit] so a one-letter search in a huge file stays fast. */
    fun findAll(text: String, query: String, matchCase: Boolean, wholeWord: Boolean, limit: Int = 5000): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val found = ArrayList<IntRange>()
        var from = 0
        while (found.size < limit) {
            val at = text.indexOf(query, from, ignoreCase = !matchCase)
            if (at < 0) break
            val end = at + query.length
            val okStart = !wholeWord || !isWord(query.first()) || at == 0 || !isWord(text[at - 1])
            val okEnd = !wholeWord || !isWord(query.last()) || end >= text.length || !isWord(text[end])
            if (okStart && okEnd) {
                found.add(at until end)
                from = end
            } else {
                from = at + 1
            }
        }
        return found
    }

    private fun isWord(c: Char) = c.isLetterOrDigit() || c == '_'

    /** The text with each of [ranges] (sorted, not overlapping) replaced. */
    fun replace(text: String, ranges: List<IntRange>, replacement: String): String {
        if (ranges.isEmpty()) return text
        val out = StringBuilder(text.length)
        var at = 0
        for (r in ranges) {
            out.append(text, at, r.first).append(replacement)
            at = r.last + 1
        }
        return out.append(text, at, text.length).toString()
    }

    /** Where line [line] (counting from 1) starts. Too large a number means the last line. */
    fun lineStart(text: String, line: Int): Int {
        var at = 0
        var current = 1
        while (current < line) {
            val next = text.indexOf('\n', at)
            if (next < 0) return at
            at = next + 1
            current++
        }
        return at
    }
}
