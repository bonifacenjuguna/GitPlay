package com.gitplay.app.ui.editor

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.ui.downloads.Download
import com.gitplay.app.ui.downloads.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A short message for the snackbar. [offerCopy] adds a "Save a copy" button, for when the file itself can't be changed. */
class Notice(val text: String, val offerCopy: Boolean = false) {
    val id: Long = SystemClock.elapsedRealtimeNanos()
}

enum class EditorPhase { LOADING, READY, FAILED }

/**
 * Holds one open file: its text and cursor, what is on disk, undo history and the save in progress. Lives through
 * rotation. The text is never dropped by a failed save: the buffer stays and a [Notice] says why.
 */
class EditorViewModel(app: Context, firstUri: String) : ViewModel() {
    private val app = app.applicationContext

    /** The file on screen. Changes when you pick another file in the panel, create one, or save a copy. */
    var currentUri by mutableStateOf(firstUri); private set

    var phase by mutableStateOf(EditorPhase.LOADING); private set
    var failure by mutableStateOf<String?>(null); private set
    var tooBig by mutableStateOf(false); private set

    var download by mutableStateOf<Download?>(null); private set

    /** The text and cursor on screen. Always uses "\n"; the file's own line ending is added again when saving. */
    var value by mutableStateOf(TextFieldValue("")); private set

    /** What is on disk right now. [dirty] is whether the screen differs from it. */
    private var saved = ""
    var dirty by mutableStateOf(false); private set

    var ending by mutableStateOf(LineEnding.LF); private set
    var bom by mutableStateOf(false); private set
    var tier by mutableStateOf(SizeTier.NORMAL); private set
    var fileBytes by mutableStateOf(0L); private set
    var saving by mutableStateOf(false); private set
    var notice by mutableStateOf<Notice?>(null); private set

    /** Unsaved text found from an earlier session, waiting for "Restore" or "Discard". */
    var pendingDraft by mutableStateOf<String?>(null); private set

    /** True after the person chose Discard: nothing is left to continue, even though the screen still differs from disk. */
    var discarded by mutableStateOf(false); private set

    /** Called when the editor screen goes away for good: a saved or discarded file is no longer "left open". */
    fun closed() {
        if (!dirty || discarded) StudioStore.setResume(app, null)
    }

    /** The file on disk no longer matches what was opened: another app changed it. Waiting for Overwrite, Save a copy or Reload. */
    var conflict by mutableStateOf(false); private set
    private var conflictAfter: (() -> Unit)? = null
    private var draftJob: Job? = null

    private val history = UndoHistory()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set

    init { load() }

    fun load() {
        phase = EditorPhase.LOADING
        failure = null
        pendingDraft = null
        val uri = currentUri
        viewModelScope.launch {
            val entry = Downloads.find(app, uri) ?: fallbackEntry(uri)
            download = entry
            when (val r = Downloads.readText(app, entry)) {
                is Downloads.ReadOutcome.Failed -> {
                    failure = r.reason
                    tooBig = r.tooBig
                    phase = EditorPhase.FAILED
                }
                is Downloads.ReadOutcome.Ok -> {
                    val f = r.file
                    saved = f.text
                    value = TextFieldValue(f.text)
                    ending = f.ending
                    bom = f.bom
                    tier = sizeTier(f.bytes)
                    fileBytes = f.bytes
                    dirty = false
                    history.clear()
                    syncHistory()
                    phase = EditorPhase.READY
                    notice = when {
                        f.mixed -> Notice("This file mixes line endings. Saving will make them all ${f.ending.label}.")
                        tier == SizeTier.LARGE -> Notice("Large file: colours are off to keep typing smooth.")
                        else -> null
                    }
                    StudioStore.setResume(app, uri)
                    discarded = false
                    val draft = EditorDrafts.read(app, uri)
                    if (draft == null) {
                        // nothing waiting
                    } else if (draft == f.text) {
                        EditorDrafts.delete(app, uri)
                    } else {
                        pendingDraft = draft
                    }
                }
            }
        }
    }

    /** The file isn't in the Downloads list (it was removed from it): edit it anyway, named after its path. */
    private fun fallbackEntry(uri: String): Download {
        val parsed = Uri.parse(uri)
        val name = Downloads.displayName(app, parsed) ?: parsed.lastPathSegment?.substringAfterLast('/') ?: "file"
        return Download(name, uri, 0L, 0L, "text/plain")
    }

    fun onChange(incoming: TextFieldValue) {
        if (phase != EditorPhase.READY) return
        val next = if (incoming.text.indexOf('\r') >= 0) stripCarriageReturns(incoming) else incoming
        val old = value
        if (old.text != next.text) {
            history.record(old.text, next.text, old.selection.start, next.selection.end, SystemClock.elapsedRealtime())
            dirty = next.text != saved
            syncHistory()
            scheduleDraft(next.text)
        }
        value = next
    }

    /** A moment after you stop typing, the text is copied to a private draft (or the draft is removed if it matches the file again). */
    private fun scheduleDraft(text: String) {
        draftJob?.cancel()
        val key = currentUri
        draftJob = viewModelScope.launch {
            delay(800)
            if (dirty) EditorDrafts.write(app, key, text) else EditorDrafts.delete(app, key)
        }
    }

    fun restoreDraft() {
        val draft = pendingDraft ?: return
        pendingDraft = null
        history.record(saved, draft, 0, draft.length, SystemClock.elapsedRealtime())
        value = TextFieldValue(draft, TextRange(draft.length))
        dirty = draft != saved
        syncHistory()
    }

    fun dropDraft() {
        pendingDraft = null
        discard()
    }

    /** Throws away the draft of the open file. Called when you choose Discard. */
    fun discard() {
        discarded = true
        draftJob?.cancel()
        val key = currentUri
        viewModelScope.launch { EditorDrafts.delete(app, key) }
    }

    fun undo() {
        history.undo(value.text)?.let { show(it) }
    }

    fun redo() {
        history.redo(value.text)?.let { show(it) }
    }

    private fun show(a: Applied) {
        value = TextFieldValue(a.text, TextRange(a.cursor))
        dirty = a.text != saved
        syncHistory()
        scheduleDraft(a.text)
    }

    private fun syncHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    /**
     * Writes the text to the same file. [after] runs once it is safely on disk (or at once if there was nothing to save).
     * Unless [force], it first checks the file still holds what was opened; if another app changed it, [conflict] asks you.
     */
    fun save(force: Boolean = false, quiet: Boolean = false, after: (() -> Unit)? = null) {
        val entry = download ?: return
        if (saving || phase != EditorPhase.READY) return
        if (!dirty) { after?.invoke(); return }
        saving = true
        val text = value.text
        viewModelScope.launch {
            if (!force) {
                val onDisk = (Downloads.readText(app, entry) as? Downloads.ReadOutcome.Ok)?.file?.text
                if (onDisk != null && onDisk != saved) {
                    conflictAfter = after
                    conflict = true
                    saving = false
                    return@launch
                }
            }
            when (val r = Downloads.writeText(app, entry, text, ending, bom)) {
                is Downloads.WriteOutcome.Saved -> {
                    saved = text
                    dirty = value.text != text
                    download = r.download
                    fileBytes = r.bytes
                    if (!quiet) notice = Notice("Saved")
                    if (!dirty) {
                        draftJob?.cancel()
                        EditorDrafts.delete(app, currentUri)
                    }
                    after?.invoke()
                }
                is Downloads.WriteOutcome.Failed -> notice = Notice(r.reason, offerCopy = r.canCopy)
            }
            saving = false
        }
    }

    /** The conflict dialog's three answers. */
    fun overwrite() {
        val after = conflictAfter
        conflict = false
        conflictAfter = null
        save(force = true, after = after)
    }

    fun reload() {
        conflict = false
        conflictAfter = null
        draftJob?.cancel()
        val key = currentUri
        viewModelScope.launch {
            EditorDrafts.delete(app, key)
            load()
        }
    }

    fun copyInsteadOfOverwrite() {
        conflict = false
        conflictAfter = null
        saveCopy()
    }

    /** Puts the current text in a new file next to the original and carries on editing that one. */
    fun saveCopy() {
        val entry = download ?: return
        if (saving || phase != EditorPhase.READY) return
        saving = true
        val text = value.text
        viewModelScope.launch {
            val name = copyName(entry.name, Downloads.list(app).map { it.name })
            val made = Downloads.createText(app, name, text, ending, bom)
            if (made == null) {
                notice = Notice("Couldn’t save a copy. Your text is still here.")
            } else {
                draftJob?.cancel()
                EditorDrafts.delete(app, currentUri) // its text now lives in the copy
                saved = text
                dirty = value.text != text
                download = made
                currentUri = made.uri
                fileBytes = made.bytes
                notice = Notice("Saved a copy as ${made.name}")
            }
            saving = false
        }
    }

    /** Renames the open file in place. Unsaved text stays, and its draft moves with the file if the Uri changes. */
    fun rename(newName: String) {
        val entry = download ?: return
        if (saving || phase != EditorPhase.READY) return
        viewModelScope.launch {
            when (val r = Downloads.rename(app, entry, newName)) {
                is Downloads.RenameOutcome.Renamed -> {
                    val old = currentUri
                    download = r.download
                    if (r.download.uri != old) {
                        currentUri = r.download.uri
                        EditorDrafts.move(app, old, r.download.uri)
                    }
                    notice = Notice("Renamed to ${r.download.name}")
                }
                is Downloads.RenameOutcome.Failed -> notice = Notice(r.reason)
            }
        }
    }

    /** Creates a new file (with a starter for its type) and opens it. The caller has already dealt with unsaved changes. */
    fun createFile(name: String) {
        if (saving) return
        viewModelScope.launch {
            val made = Downloads.createText(app, name.trim(), starterFor(name.trim()))
            if (made == null) notice = Notice("Couldn’t create the file.") else open(made.uri)
        }
    }

    /** Switches to another file. The caller has already dealt with unsaved changes. */
    fun open(newUri: String) {
        if (newUri == currentUri && phase == EditorPhase.READY) return
        draftJob?.cancel()
        currentUri = newUri
        value = TextFieldValue("")
        saved = ""
        dirty = false
        history.clear()
        syncHistory()
        conflict = false
        conflictAfter = null
        load()
    }

    fun noticeShown(n: Notice) {
        if (notice === n) notice = null
    }
}

/** Pasted text can carry "\r\n" or a lone "\r". The editor keeps only "\n", with the cursor moved to match. */
internal fun stripCarriageReturns(v: TextFieldValue): TextFieldValue {
    val src = v.text
    val out = StringBuilder(src.length)
    val map = IntArray(src.length + 1)
    var i = 0
    while (i < src.length) {
        map[i] = out.length
        val ch = src[i]
        if (ch == '\r') {
            if (!(i + 1 < src.length && src[i + 1] == '\n')) out.append('\n')
        } else {
            out.append(ch)
        }
        i++
    }
    map[src.length] = out.length
    fun at(offset: Int) = map[offset.coerceIn(0, src.length)]
    return TextFieldValue(out.toString(), TextRange(at(v.selection.start), at(v.selection.end)))
}
