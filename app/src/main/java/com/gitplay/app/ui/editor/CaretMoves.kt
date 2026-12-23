package com.gitplay.app.ui.editor

/** The symbol row's line keys. No Android in here, so it can be unit-tested. */
object CaretMoves {
    private fun startOf(text: String, at: Int) = if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1
    private fun endOf(text: String, at: Int) = text.indexOf('\n', at).let { if (it < 0) text.length else it }

    /** Up (-1) or down (+1) one line, keeping the column. Down on the last line opens a new empty one. */
    fun vertical(t: Typed, by: Int): Typed {
        val text = t.text
        val at = (if (by < 0) minOf(t.start, t.end) else maxOf(t.start, t.end)).coerceIn(0, text.length)
        val start = startOf(text, at)
        val column = at - start
        if (by < 0) {
            if (start == 0) return Typed(text, 0)
            val prev = startOf(text, start - 1)
            return Typed(text, minOf(prev + column, start - 1))
        }
        val end = endOf(text, at)
        if (end == text.length) return Typed(text + "\n", text.length + 1)
        return Typed(text, minOf(end + 1 + column, endOf(text, end + 1)))
    }

    /** Adds an empty line above or below the current one and puts the cursor on it. */
    fun blankLine(t: Typed, above: Boolean): Typed {
        val text = t.text
        val at = t.end.coerceIn(0, text.length)
        val spot = if (above) startOf(text, at) else endOf(text, at)
        val next = text.substring(0, spot) + "\n" + text.substring(spot)
        return Typed(next, if (above) spot else spot + 1)
    }

    fun lineEdge(t: Typed, end: Boolean): Typed {
        val at = t.end.coerceIn(0, t.text.length)
        return Typed(t.text, if (end) endOf(t.text, at) else startOf(t.text, at))
    }
}
