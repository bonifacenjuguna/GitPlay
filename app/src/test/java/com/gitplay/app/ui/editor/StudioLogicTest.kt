package com.gitplay.app.ui.editor

import com.gitplay.app.ui.downloads.Download
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioLogicTest {
    private fun f(name: String, bytes: Long = 100, edited: Long = 0) = StudioFile(Download(name, "content://$name", bytes, edited), edited)

    @Test fun filesAreGroupedByWhatTheyAre() {
        assertEquals(StudioKind.WEB, studioKindOf("index.html"))
        assertEquals(StudioKind.WEB, studioKindOf("app.CSS"))
        assertEquals(StudioKind.CODE, studioKindOf("main.py"))
        assertEquals(StudioKind.SCRIPTS, studioKindOf("run.sh"))
        assertEquals(StudioKind.SCRIPTS, studioKindOf("Makefile"))
        assertEquals(StudioKind.DATA, studioKindOf("data.json"))
        assertEquals(StudioKind.NOTES, studioKindOf("README.md"))
        assertEquals(StudioKind.NOTES, studioKindOf("anything.unknown"))
    }

    @Test fun searchAndFilterTogether() {
        val all = listOf(f("index.html"), f("main.py"), f("notes.txt"), f("my notes.md"))
        assertEquals(listOf("index.html"), all.matching(StudioKind.WEB, "").map { it.name })
        assertEquals(listOf("notes.txt", "my notes.md"), all.matching(StudioKind.NOTES, "NOTES").map { it.name })
        assertEquals(listOf("my notes.md"), all.matching(StudioKind.ALL, "my  notes").map { it.name })
        assertEquals(4, all.matching(StudioKind.ALL, "   ").size)
        assertTrue(all.matching(StudioKind.CODE, "html").isEmpty())
    }

    @Test fun sortingWorks() {
        val all = listOf(f("b.txt", 5, 10), f("a.py", 50, 30), f("c.html", 20, 20))
        assertEquals(listOf("a.py", "c.html", "b.txt"), all.ordered(StudioSort.RECENT).map { it.name })
        assertEquals(listOf("a.py", "b.txt", "c.html"), all.ordered(StudioSort.NAME).map { it.name })
        assertEquals(listOf("a.py", "c.html", "b.txt"), all.ordered(StudioSort.SIZE).map { it.name })
        assertEquals(listOf("c.html", "a.py", "b.txt"), all.ordered(StudioSort.TYPE).map { it.name }) // HTML, Python, Text
    }

    @Test fun languageMixAddsUpBytes() {
        val mix = languageMix(listOf(f("a.py", 30), f("b.py", 20), f("c.html", 40), f("empty.txt", 0)))
        assertEquals("Python" to 50L, mix[0])
        assertEquals("HTML" to 40L, mix[1])
        assertEquals("Text" to 1L, mix[2]) // an empty file still shows up
    }

    @Test fun timeInWords() {
        val now = 10_000_000_000L
        assertEquals("just now", agoText(now, now - 10_000))
        assertEquals("just now", agoText(now, now + 60_000)) // a clock that is a little ahead
        assertEquals("5 min ago", agoText(now, now - 5 * 60_000))
        assertEquals("1 h ago", agoText(now, now - 60 * 60_000))
        assertEquals("3 h ago", agoText(now, now - 3 * 3_600_000))
        assertEquals("yesterday", agoText(now, now - 30 * 3_600_000))
        assertEquals("3 d ago", agoText(now, now - 3 * 86_400_000))
        assertEquals("", agoText(now, 0))
        assertTrue(agoText(now, now - 90L * 86_400_000).matches(Regex("\\d{1,2} \\w+ \\d{4}")))
    }

    @Test fun previewKeepsTheFirstLinesOnly() {
        val text = "\n\n  \nfirst line   \n\tsecond\nthird\nfourth\n"
        assertEquals("first line\n  second\nthird", previewOf(text))
        assertEquals("a…", previewOf("abcdef", width = 2))
        assertEquals("", previewOf("  \n\n"))
    }

    @Test fun namesNeverClash() {
        assertEquals("notes.txt", uniqueName("notes.txt", listOf("a.txt")))
        assertEquals("notes-2.txt", uniqueName("notes.txt", listOf("Notes.TXT")))
        assertEquals("notes-3.txt", uniqueName("notes.txt", listOf("notes.txt", "notes-2.txt")))
        assertEquals("Makefile-2", uniqueName("Makefile", listOf("makefile")))
        assertEquals("my-shop", slug("My Shop!"))
        assertEquals("project", slug("???"))
        assertTrue(slug("x".repeat(100)).length <= 24)
    }

    @Test fun pastedTextGetsASensibleName() {
        assertEquals("clip.json", guessClipName("{\"a\": 1}"))
        assertEquals("clip.json", guessClipName("  [1, 2, 3]\n"))
        assertEquals("clip.html", guessClipName("<!DOCTYPE html><html></html>"))
        assertEquals("clip.xml", guessClipName("<?xml version=\"1.0\"?><a/>"))
        assertEquals("clip.py", guessClipName("#!/usr/bin/env python3\nprint(1)"))
        assertEquals("clip.sh", guessClipName("#!/bin/bash\necho hi"))
        assertEquals("clip.py", guessClipName("# helper\nimport os\n"))
        assertEquals("clip.py", guessClipName("def run(x):\n    return x"))
        assertEquals("clip.js", guessClipName("const a = 1;"))
        assertEquals("clip.md", guessClipName("# Title\n\nSome text"))
        assertEquals("clip.md", guessClipName("see [docs](https://example.com)"))
        assertEquals("clip.txt", guessClipName("just words"))
    }

    @Test fun projectNames() {
        assertNotNull(projectNameProblem("  ", emptyList()))
        assertNotNull(projectNameProblem("x".repeat(41), emptyList()))
        assertNotNull(projectNameProblem("shop", listOf("Shop")))
        assertNull(projectNameProblem("shop", listOf("Shop"), ignore = "shop")) // renaming to its own name in other case
        assertNull(projectNameProblem("Blog", listOf("Shop")))
    }

    @Test fun projectsAndPinsFollowTheirFiles() {
        var s = StudioState()
        val (withProject, shop) = s.addProject("  Shop ", listOf("u1", "u1", "u2"), now = 1_000)
        s = withProject
        assertEquals("Shop", shop.name)
        assertEquals(listOf("u1", "u2"), shop.files)
        s = s.addFiles(shop.id, listOf("u2", "u3")).removeFile(shop.id, "u1")
        assertEquals(listOf("u2", "u3"), s.project(shop.id)!!.files)

        s = s.togglePin("u2")
        assertTrue(s.isPinned("u2"))
        assertEquals(listOf("Shop"), s.projectsOf("u2").map { it.name })

        s = s.move("u2", "u9")
        assertTrue(s.isPinned("u9"))
        assertFalse(s.isPinned("u2"))
        assertEquals(listOf("u9", "u3"), s.project(shop.id)!!.files)

        s = s.forget("u9")
        assertFalse(s.isPinned("u9"))
        assertEquals(listOf("u3"), s.project(shop.id)!!.files)

        s = s.renameProject(shop.id, " Store ")
        assertEquals("Store", s.project(shop.id)!!.name)
        assertTrue(s.deleteProject(shop.id).projects.isEmpty())
    }

    @Test fun twoProjectsMadeAtTheSameInstantGetDifferentIds() {
        val (s1, a) = StudioState().addProject("A", emptyList(), 5)
        val (_, b) = s1.addProject("B", emptyList(), 5)
        assertTrue(a.id != b.id)
    }

    @Test fun savedStateRoundTripsAndBadDataIsHarmless() {
        val (s, _) = StudioState(pinned = listOf("x")).addProject("Shop", listOf("x"), 1)
        assertEquals(s, StudioCodec.decode(StudioCodec.encode(s)))
        assertEquals(StudioState(), StudioCodec.decode(null))
        assertEquals(StudioState(), StudioCodec.decode("{not json"))
        assertEquals(listOf("a"), StudioCodec.decode("{\"pinned\":[\"a\"],\"future\":1}").pinned)
    }

    @Test fun starterKitsUseTheNamesTheyEndedUpWith() {
        assertTrue(kitFiles(ProjectKit.EMPTY, "x", emptyList()).isEmpty())

        val free = kitFiles(ProjectKit.WEB, "Shop", emptyList())
        assertEquals(listOf("index.html", "style.css", "script.js"), free.map { it.name })
        assertTrue(free[0].text.contains("href=\"style.css\""))
        assertTrue(free[0].text.contains("src=\"script.js\""))

        val busy = kitFiles(ProjectKit.WEB, "My Shop", listOf("index.html"))
        assertEquals(listOf("my-shop-index.html", "my-shop-style.css", "my-shop-script.js"), busy.map { it.name })
        assertTrue(busy[0].text.contains("href=\"my-shop-style.css\""))

        val py = kitFiles(ProjectKit.PYTHON, "Tool", listOf("README.md"))
        assertEquals(listOf("tool-main.py", "tool-README.md"), py.map { it.name })
        assertTrue(py[1].text.contains("python tool-main.py"))
    }
}
