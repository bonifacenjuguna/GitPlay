package com.gitplay.app.ui.editor

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * The text and cursor of an editor plus its undo history, for screens that keep the rest of their state elsewhere (the
 * repository editor, which also has a path and commit options). Never holds "\r": pasted line breaks become "\n".
 */
class TextBuffer {
    var value by mutableStateOf(TextFieldValue("")); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private val history = UndoHistory()

    /** Replaces everything, as when a file has just been loaded. Forgets undo history. */
    fun reset(text: String) {
        value = TextFieldValue(text)
        history.clear()
        sync()
    }

    /** Replaces everything but lets Undo bring the old text back (restoring a draft, for example). */
    fun replace(text: String) {
        history.record(value.text, text, 0, text.length, SystemClock.elapsedRealtime())
        value = TextFieldValue(text, TextRange(text.length))
        sync()
    }

    /** Takes what the text field reports. Returns true when the text itself changed (not just the cursor). */
    fun onChange(incoming: TextFieldValue): Boolean {
        val next = if (incoming.text.indexOf('\r') >= 0) stripCarriageReturns(incoming) else incoming
        val old = value
        val changed = old.text != next.text
        if (changed) history.record(old.text, next.text, old.selection.start, next.selection.end, SystemClock.elapsedRealtime())
        value = next
        if (changed) sync()
        return changed
    }

    fun undo(): Boolean = history.undo(value.text)?.let { show(it) } ?: false

    fun redo(): Boolean = history.redo(value.text)?.let { show(it) } ?: false

    private fun show(a: Applied): Boolean {
        value = TextFieldValue(a.text, TextRange(a.cursor))
        sync()
        return true
    }

    private fun sync() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }
}
