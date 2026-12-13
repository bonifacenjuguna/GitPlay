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

class EditorAssistTest {
    private val s = EditorSettings()
    private fun type(before: String, caret: Int, c: Char, settings: EditorSettings = s, ext: String = ""): Typed? {
        val after = before.substring(0, caret) + c + before.substring(caret)
        return Assist.adjust(Typed(before, caret), Typed(after, caret + 1), settings, ext)
    }
    private fun show(t: Typed) = t.text.substring(0, t.start) + "|" + t.text.substring(t.start)

    @Test fun enterKeepsTheIndentOfTheLine() {
        assertEquals("  foo\n  |", show(type("  foo", 5, '\n')!!))
    }
    @Test fun enterAfterAnOpenerIndentsOneMore() {
        assertEquals("if (x) {\n    |", show(type("if (x) {", 8, '\n')!!))
    }
    @Test fun enterBetweenBracketsOpensABlock() {
        assertEquals("f() {\n    |\n}", show(type("f() {}", 5, '\n')!!))
        assertEquals("  a {\n      |\n  }", show(type("  a {}", 5, '\n')!!))
    }
    @Test fun colonOnlyIndentsForPythonAndYaml() {
        assertEquals("def f():\n    |", show(type("def f():", 8, '\n', ext = "py")!!))
        assertEquals("Note:\n|", show(type("Note:", 5, '\n', ext = "md")!!))
    }
    @Test fun tabsSettingIndentsWithTabs() {
        val t = s.copy(useTabs = true)
        assertEquals("{\n\t|", show(type("{", 1, '\n', t)!!))
    }
    @Test fun autoIndentCanBeSwitchedOff() {
        assertNull(type("  foo", 5, '\n', s.copy(autoIndent = false)))
    }
    @Test fun openersGetTheirCloser() {
        assertEquals("(|)", show(type("", 0, '(')!!))
        assertEquals("a = [|]", show(type("a = ", 4, '[')!!))
        assertEquals("\"|\"", show(type("", 0, '"')!!))
    }
    @Test fun noPairBeforeAWordOrInsideAWord() {
        assertNull(type("word", 0, '('))
        assertNull(type("don", 3, '\''))
        assertEquals("(|) x", show(type(" x", 0, '(')!!))
    }
    @Test fun typingTheCloserStepsOver() {
        val r = type("()", 1, ')')!!
        assertEquals("()", r.text); assertEquals(2, r.start)
        val q = type("\"\"", 1, '"')!!
        assertEquals("\"\"", q.text); assertEquals(2, q.start)
    }
    @Test fun backspaceRemovesAnEmptyPair() {
        val r = Assist.adjust(Typed("a()b", 2), Typed("a)b", 1), s)!!
        assertEquals("ab", r.text); assertEquals(1, r.start)
        // Backspace on a non-empty pair deletes just the one character.
        assertNull(Assist.adjust(Typed("a(x)b", 3), Typed("a()b", 2), s))
    }
    @Test fun pasteAndBigEditsAreLeftAlone() {
        assertNull(Assist.adjust(Typed("ab", 1), Typed("a(c)b", 4), s))
        assertNull(Assist.adjust(Typed("ab", 0, 2), Typed("(", 1), s))
    }
    @Test fun hardwareTabBecomesSpacesToTheNextStop() {
        assertEquals("ab  |", show(type("ab", 2, '\t')!!))
        assertEquals("    |", show(type("", 0, '\t')!!))
    }
    @Test fun tabIndentsSelectedLines() {
        val r = Assist.indent(Typed("a\nb\n\nc", 0, 5), s)
        assertEquals("    a\n    b\n\n    c", r.text)
        assertEquals(4, r.start); assertEquals(5 + 12, r.end)
        assertEquals("  x", Assist.indent(Typed("x", 0), s.copy(tabWidth = 2)).text)
    }
    @Test fun softTabAlignsToTheStop() {
        assertEquals("ab  ", Assist.indent(Typed("ab", 2), s).text)
    }
    @Test fun outdentRemovesOneUnitFromEachLine() {
        val r = Assist.outdent(Typed("    a\n  b\nc", 0, 12), s)
        assertEquals("a\nb\nc", r.text)
        assertEquals(0, r.start)
        val single = Assist.outdent(Typed("      x", 8), s)
        assertEquals("  x", single.text); assertEquals(4, single.start)
    }
    @Test fun findHonoursCaseAndWholeWords() {
        assertEquals(listOf(0..2, 4..6, 8..10), Assist.findAll("Cat cat cat", "cat", matchCase = false, wholeWord = false))
        assertEquals(1, Assist.findAll("Cat cat concat", "cat", matchCase = true, wholeWord = true).size)
        assertEquals(3, Assist.findAll("Cat cat concat", "cat", matchCase = false, wholeWord = false).size)
        assertTrue(Assist.findAll("abc", "", false, false).isEmpty())
    }
    @Test fun replaceRangesWorks() {
        val text = "one two one"
        val hits = Assist.findAll(text, "one", true, false)
        assertEquals("1 two 1", Assist.replace(text, hits, "1"))
        assertEquals("one two one", Assist.replace(text, emptyList(), "x"))
    }
    @Test fun lineStartIsClamped() {
        assertEquals(0, Assist.lineStart("a\nbb\nc", 1))
        assertEquals(2, Assist.lineStart("a\nbb\nc", 2))
        assertEquals(5, Assist.lineStart("a\nbb\nc", 3))
        assertEquals(5, Assist.lineStart("a\nbb\nc", 99))
    }
}
