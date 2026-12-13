package com.gitplay.app.ui.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLogicTest {
    private fun bytes(s: String) = s.toByteArray(Charsets.UTF_8)
    private fun text(b: ByteArray) = decodeText(b) as Decoded.Text

    // ---- what opens in the editor ----

    @Test fun knownTextAndBinaryExtensionsDecideWithoutReading() {
        assertTrue(isTextCandidate("main.kt", null))
        assertTrue(isTextCandidate("Dockerfile", null))
        assertTrue(isTextCandidate(".gitignore", null))
        assertFalse(isTextCandidate("GitPlay.apk", bytes("hello")))
        assertFalse(isTextCandidate("photo.PNG", bytes("hello")))
    }

    @Test fun unknownExtensionsAreJudgedByTheirFirstBytes() {
        assertTrue(isTextCandidate("notes.xyz", bytes("plain words")))
        assertTrue(isTextCandidate("noext", ByteArray(0)))
        assertFalse(isTextCandidate("blob.xyz", byteArrayOf(1, 2, 0, 3)))
        assertFalse(isTextCandidate("blob.xyz", byteArrayOf(0xC3.toByte(), 0x28)))
        assertFalse(isTextCandidate("blob.xyz", null))
    }

    @Test fun aCharacterCutOffAtTheEndOfThePrefixIsStillText() {
        val whole = bytes("héllo")
        val cut = whole.copyOfRange(0, 2) // "h" + first half of "é"
        assertTrue(isTextCandidate("a.xyz", cut))
        assertFalse(isValidUtf8(cut)) // but as a whole file it is broken
    }

    @Test fun sizeTiers() {
        assertEquals(SizeTier.NORMAL, sizeTier(2L * 1024 * 1024))
        assertEquals(SizeTier.LARGE, sizeTier(2L * 1024 * 1024 + 1))
        assertEquals(SizeTier.LARGE, sizeTier(10L * 1024 * 1024))
        assertEquals(SizeTier.TOO_BIG, sizeTier(10L * 1024 * 1024 + 1))
    }

    // ---- reading and writing back ----

    @Test fun lfFileRoundTripsExactly() {
        val original = bytes("a\nb\n")
        val t = text(original)
        assertEquals(LineEnding.LF, t.ending)
        assertEquals("a\nb\n", t.text)
        assertArrayEquals(original, encodeText(t.text, t.ending, t.bom))
    }

    @Test fun crlfFileKeepsItsLineEndings() {
        val original = bytes("a\r\nb\r\n")
        val t = text(original)
        assertEquals(LineEnding.CRLF, t.ending)
        assertFalse(t.mixed)
        assertEquals("a\nb\n", t.text)
        assertArrayEquals(original, encodeText(t.text, t.ending, t.bom))
    }

    @Test fun byteOrderMarkIsRememberedAndWrittenBack() {
        val original = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes("hi")
        val t = text(original)
        assertTrue(t.bom)
        assertEquals("hi", t.text)
        assertArrayEquals(original, encodeText(t.text, t.ending, t.bom))
    }

    @Test fun mixedLineEndingsAreFlaggedAndFollowTheMajority() {
        val t = text(bytes("a\r\nb\r\nc\nd"))
        assertTrue(t.mixed)
        assertEquals(LineEnding.CRLF, t.ending)
        assertEquals("a\nb\nc\nd", t.text)
    }

    @Test fun emptyFileIsEmptyText() {
        val t = text(ByteArray(0))
        assertEquals("", t.text)
        assertEquals(LineEnding.LF, t.ending)
    }

    @Test fun nonUtf8BinaryAndUtf16AreRefusedNotGuessed() {
        assertTrue(decodeText(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte())) is Decoded.Unreadable) // Latin-1 "café"
        assertTrue(decodeText(byteArrayOf(1, 0, 2, 0)) is Decoded.Unreadable)
        assertTrue(decodeText(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'a'.code.toByte(), 0)) is Decoded.Unreadable)
    }

    @Test fun unicodeSurvives() {
        val s = "naïve ✓ 日本語 😀\n"
        assertEquals(s, text(bytes(s)).text)
    }

    @Test fun pastedWindowsTextIsNormalised() {
        assertEquals("a\nb\nc", normalizeNewlines("a\r\nb\rc"))
    }

    // ---- position ----

    @Test fun lineAndColumn() {
        val s = "ab\ncde\n"
        assertEquals(1 to 1, lineAndColumn(s, 0))
        assertEquals(1 to 3, lineAndColumn(s, 2))
        assertEquals(2 to 1, lineAndColumn(s, 3))
        assertEquals(2 to 4, lineAndColumn(s, 6))
        assertEquals(3 to 1, lineAndColumn(s, 7))
        assertEquals(3, lineCountOf(s))
        assertEquals(1, lineCountOf(""))
    }

    // ---- names ----

    @Test fun nameRules() {
        val have = listOf("notes.txt", "Main.kt")
        assertNull(nameProblem("new.txt", have))
        assertNotNull(nameProblem("", have))
        assertNotNull(nameProblem("   ", have))
        assertNotNull(nameProblem("a/b.txt", have))
        assertNotNull(nameProblem("..", have))
        assertNotNull(nameProblem("NOTES.txt", have)) // names match regardless of case
        assertNull(nameProblem("NOTES.txt", have, ignore = "notes.txt")) // renaming just the case of itself
        assertNotNull(nameProblem("x".repeat(200), have))
    }

    @Test fun copyNamesDoNotClash() {
        assertEquals("notes (copy).txt", copyName("notes.txt", emptyList()))
        assertEquals("notes (copy 2).txt", copyName("notes.txt", listOf("notes (copy).txt")))
        assertEquals("Makefile (copy)", copyName("Makefile", emptyList()))
        assertEquals(".env (copy)", copyName(".env", emptyList()))
    }

    @Test fun startersMatchTheExtension() {
        assertEquals("", starterFor("notes.txt"))
        assertEquals("# readme\n\n", starterFor("readme.md"))
        assertTrue(starterFor("page.HTML").startsWith("<!DOCTYPE html>"))
        assertTrue(starterFor("run.sh").startsWith("#!/usr/bin/env bash"))
        assertEquals("{\n  \n}\n", starterFor("data.json"))
    }

    // ---- undo ----

    private class Doc(var text: String = "") {
        val h = UndoHistory()
        fun type(newText: String, at: Long) {
            h.record(text, newText, text.length, newText.length, at)
            text = newText
        }
        fun undo() { text = h.undo(text)!!.text }
        fun redo() { text = h.redo(text)!!.text }
    }

    @Test fun quickTypingIsOneUndoStep() {
        val d = Doc()
        d.type("h", 0); d.type("he", 100); d.type("hel", 200)
        d.undo()
        assertEquals("", d.text)
        assertFalse(d.h.canUndo)
    }

    @Test fun aPauseStartsANewStep() {
        val d = Doc()
        d.type("hi", 0); d.type("hi there", 2000)
        d.undo()
        assertEquals("hi", d.text)
        d.undo()
        assertEquals("", d.text)
    }

    @Test fun redoReplaysAndANewEditClearsIt() {
        val d = Doc()
        d.type("abc", 0)
        d.undo()
        assertTrue(d.h.canRedo)
        d.redo()
        assertEquals("abc", d.text)
        d.undo()
        d.type("x", 5000)
        assertFalse(d.h.canRedo)
    }

    @Test fun backspacingJoinsIntoOneStep() {
        val d = Doc("hello")
        d.type("hell", 0); d.type("hel", 100); d.type("he", 200)
        d.undo()
        assertEquals("hello", d.text)
    }

    @Test fun editsInTheMiddleUndoExactly() {
        val d = Doc("abcdef")
        d.type("abXXcdef", 0)
        assertEquals("abXXcdef", d.text)
        d.undo()
        assertEquals("abcdef", d.text)
    }

    @Test fun aNewLineAlwaysStartsItsOwnStep() {
        val d = Doc()
        d.type("a", 0); d.type("a\n", 50); d.type("a\nb", 100)
        d.undo()
        assertEquals("a\n", d.text)
    }

    @Test fun historyIsCapped() {
        val h = UndoHistory(groupMs = 0, maxSteps = 5)
        var t = ""
        repeat(20) { i -> val n = t + "x"; h.record(t, n, t.length, n.length, i * 1000L); t = n }
        var steps = 0
        var cur = t
        while (true) { cur = h.undo(cur)?.text ?: break; steps++ }
        assertEquals(5, steps)
    }
}
