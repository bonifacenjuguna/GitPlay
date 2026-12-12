package com.gitplay.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeTokenizerTest {

    /** Every coloured piece as "text" to token, so tests read like the code they describe. */
    private fun colored(src: String, file: String): List<Pair<String, Tok>> =
        tokenize(src, CodeLangs.of(file)).map { src.substring(it.start, it.end) to it.tok }

    private fun has(src: String, file: String, text: String, tok: Tok) =
        assertTrue("expected '$text' to be $tok in ${colored(src, file)}", (text to tok) in colored(src, file))

    private fun lacks(src: String, file: String, text: String) =
        assertFalse("did not expect '$text' to be coloured in ${colored(src, file)}", colored(src, file).any { it.first == text })

    // ---- language lookup

    @Test fun languageFromFileNameOrFenceLabel() {
        assertEquals("Kotlin", CodeLangs.of("app/src/Main.kt").label)
        assertEquals("Kotlin", CodeLangs.of("kotlin").label)
        assertEquals("TypeScript", CodeLangs.of("Page.TSX").label)
        assertEquals("Dockerfile", CodeLangs.of("docker/Dockerfile").label)
        assertEquals("Git ignore", CodeLangs.of(".gitignore").label)
        assertTrue(CodeLangs.of("notes.xyz").isPlain)
        assertTrue(CodeLangs.of(null).isPlain)
        assertTrue(CodeLangs.of("").isPlain)
    }

    // ---- C-like

    @Test fun kotlinBasics() {
        val src = """
            @Composable
            fun greet(name: String, times: Int = 3): Boolean {
                // say hi
                val msg = "Hello, ${'$'}name" /* block */
                return times > 0x1F && Config.DEBUG
            }
        """.trimIndent()
        has(src, "A.kt", "@Composable", Tok.ANNOTATION)
        has(src, "A.kt", "fun", Tok.KEYWORD)
        has(src, "A.kt", "greet", Tok.FUNCTION)
        has(src, "A.kt", "String", Tok.TYPE)
        has(src, "A.kt", "Int", Tok.TYPE)
        has(src, "A.kt", "3", Tok.NUMBER)
        has(src, "A.kt", "// say hi", Tok.COMMENT)
        has(src, "A.kt", "\"Hello, \$name\"", Tok.STRING)
        has(src, "A.kt", "/* block */", Tok.COMMENT)
        has(src, "A.kt", "return", Tok.KEYWORD)
        has(src, "A.kt", "0x1F", Tok.NUMBER)
        has(src, "A.kt", "&&", Tok.OPERATOR)
        has(src, "A.kt", "DEBUG", Tok.CONSTANT)
    }

    @Test fun softKeywordsOnlyWhenTheyReadAsKeywords() {
        has("data class User(val id: Int)", "A.kt", "data", Tok.KEYWORD)
        lacks("val data = load()", "A.kt", "data")
        has("x.data.size", "A.kt", "data", Tok.PROPERTY) // member access, not a keyword
        has("import a from 'a'", "a.js", "from", Tok.KEYWORD)
        lacks("val from = 1", "a.kt", "from")
    }

    @Test fun memberAccessAndCalls() {
        has("list.map { it }.size", "A.kt", "map", Tok.PROPERTY)
        has("modifier.fillMaxWidth()", "A.kt", "fillMaxWidth", Tok.FUNCTION)
        has("a.default", "A.kt", "default", Tok.PROPERTY) // a keyword after a dot is just a name
    }

    @Test fun importPathsAreNotMemberAccess() {
        val src = "import com.gitplay.app.Foo"
        lacks(src, "A.kt", "gitplay")
        has(src, "A.kt", "Foo", Tok.TYPE)
        has(src, "A.kt", "import", Tok.KEYWORD)
    }

    @Test fun anApostropheNeverSwallowsTheRestOfTheFile() {
        val src = "val a = 'x\nval b = 2"
        has(src, "A.java", "val", Tok.KEYWORD)
        has(src, "A.java", "2", Tok.NUMBER)
    }

    @Test fun rustLifetimesAreNotStrings() {
        val src = "fn f<'a>(x: &'a str) -> char { 'z' }"
        assertTrue(colored(src, "m.rs").none { it.second == Tok.STRING && it.first.length > 3 })
        has(src, "m.rs", "'z'", Tok.STRING)
        has(src, "m.rs", "fn", Tok.KEYWORD)
    }

    @Test fun cPreprocessor() {
        val src = "#include <stdio.h>\n#define MAX 10\nint main() { return MAX; }"
        has(src, "m.c", "#include", Tok.ANNOTATION)
        has(src, "m.c", "<stdio.h>", Tok.STRING)
        has(src, "m.c", "#define", Tok.ANNOTATION)
        has(src, "m.c", "int", Tok.TYPE)
        has(src, "m.c", "main", Tok.FUNCTION)
    }

    @Test fun kotlinTripleQuotedStringSpansLines() {
        val src = "val s = \"\"\"\nline // not a comment\n\"\"\"\nval n = 1"
        val all = colored(src, "A.kt")
        assertTrue(all.any { it.second == Tok.STRING && it.first.contains("not a comment") })
        assertTrue(all.none { it.second == Tok.COMMENT })
        has(src, "A.kt", "1", Tok.NUMBER)
    }

    // ---- other families

    @Test fun jsonKeysAreNotValues() {
        val src = """{ "name": "gitplay", "stars": 12, "ok": true, "none": null }"""
        has(src, "a.json", "\"name\"", Tok.KEY)
        has(src, "a.json", "\"gitplay\"", Tok.STRING)
        has(src, "a.json", "12", Tok.NUMBER)
        has(src, "a.json", "true", Tok.CONSTANT)
        has(src, "a.json", "null", Tok.CONSTANT)
    }

    @Test fun cssDeclarations() {
        val src = "a:hover, .btn { color: #fff; margin: 0 .5em; background: url(//x.png) }"
        has(src, "a.css", "color", Tok.PROPERTY)
        has(src, "a.css", "#fff", Tok.NUMBER)
        has(src, "a.css", ".btn", Tok.TYPE)
        has(src, "a.css", "url", Tok.FUNCTION)
        assertTrue("// in url() must not start a comment", colored(src, "a.css").none { it.second == Tok.COMMENT })
    }

    @Test fun pythonAndShell() {
        val py = "@cache\ndef run(self, n=10):\n    \"\"\"doc\"\"\"\n    # note\n    return None"
        has(py, "a.py", "@cache", Tok.ANNOTATION)
        has(py, "a.py", "def", Tok.KEYWORD)
        has(py, "a.py", "run", Tok.FUNCTION)
        has(py, "a.py", "\"\"\"doc\"\"\"", Tok.STRING)
        has(py, "a.py", "# note", Tok.COMMENT)
        has(py, "a.py", "None", Tok.CONSTANT)

        val sh = "export PATH=\"\$HOME/bin:\$PATH\" # tweak\necho \$1 \${NAME}"
        has(sh, "a.sh", "export", Tok.KEYWORD)
        has(sh, "a.sh", "# tweak", Tok.COMMENT)
        has(sh, "a.sh", "\$1", Tok.VARIABLE)
        has(sh, "a.sh", "\${NAME}", Tok.VARIABLE)
    }

    @Test fun yamlTomlAndEnv() {
        val yaml = "name: CI # trigger\non:\n  push:\n    branches: [main]\nsteps:\n  - uses: actions/checkout@v4\n    with: { depth: 1 }\nenabled: true"
        has(yaml, "ci.yml", "name", Tok.KEY)
        has(yaml, "ci.yml", "# trigger", Tok.COMMENT)
        has(yaml, "ci.yml", "branches", Tok.KEY)
        has(yaml, "ci.yml", "uses", Tok.KEY)
        has(yaml, "ci.yml", "true", Tok.CONSTANT)
        has(yaml, "ci.yml", "1", Tok.NUMBER)

        val toml = "[package]\nname = \"gitplay\"\nversion = \"1.0\"\n# c"
        has(toml, "a.toml", "[package]", Tok.TYPE)
        has(toml, "a.toml", "name", Tok.KEY)
        has(toml, "a.toml", "\"gitplay\"", Tok.STRING)

        has("API_KEY=abc123\n", "x.env", "API_KEY", Tok.KEY)
    }

    @Test fun htmlTagsAttributesAndEntities() {
        val src = "<!-- hi --><div class=\"a b\" id='x'>5 &amp; 6 <br/></div>"
        has(src, "a.html", "<!-- hi -->", Tok.COMMENT)
        has(src, "a.html", "<div", Tok.TAG)
        has(src, "a.html", "class", Tok.ATTRIBUTE)
        has(src, "a.html", "\"a b\"", Tok.STRING)
        has(src, "a.html", "&amp;", Tok.CONSTANT)
        has(src, "a.html", "</div", Tok.TAG)
        lacks("if (a < b) {}", "a.html", "<")
    }

    @Test fun sqlIsCaseInsensitive() {
        val src = "SELECT count(*) FROM users WHERE id = 1 -- all"
        has(src, "a.sql", "SELECT", Tok.KEYWORD)
        has(src, "a.sql", "FROM", Tok.KEYWORD)
        has(src, "a.sql", "count", Tok.FUNCTION)
        has(src, "a.sql", "-- all", Tok.COMMENT)
        has("select 1", "a.sql", "select", Tok.KEYWORD)
    }

    @Test fun markdown() {
        val src = "# Title\n- item with `code` and [a link](http://x)\n```kt\nval x = 1\n```\n> quote"
        has(src, "a.md", "# Title", Tok.HEADING)
        has(src, "a.md", "`code`", Tok.STRING)
        has(src, "a.md", "[a link]", Tok.FUNCTION)
        has(src, "a.md", "> quote", Tok.COMMENT)
        lacks(src, "a.md", "val") // inside a fence it stays plain
    }

    @Test fun diffFile() {
        val src = "diff --git a/x b/x\n--- a/x\n+++ b/x\n@@ -1 +1 @@\n-old\n+new\n same"
        has(src, "a.patch", "-old", Tok.REMOVED)
        has(src, "a.patch", "+new", Tok.ADDED)
        has(src, "a.patch", "@@ -1 +1 @@", Tok.HUNK)
        has(src, "a.patch", "+++ b/x", Tok.META)
    }

    // ---- robustness

    @Test fun spansAreSortedInBoundsAndNeverOverlap() {
        val samples = listOf(
            "fun main() { println(\"hi\") } // end" to "a.kt",
            "<a href=\"x\">t</a><!-- c" to "a.html",
            "{\"a\": [1, 2, {\"b\": null}]}" to "a.json",
            "key: 'unterminated\nother: 2" to "a.yml",
            "\"unterminated\n'also\n`tick" to "a.js",
            "/* never closed" to "a.c",
            "\\" to "a.kt",
            "\"\\" to "a.kt",
            "" to "a.kt",
            "\n\n\n" to "a.py",
        )
        for ((src, file) in samples) {
            var last = 0
            for (s in tokenize(src, CodeLangs.of(file))) {
                assertTrue("$file: $s starts before $last", s.start >= last)
                assertTrue("$file: $s is empty or out of bounds", s.end > s.start && s.end <= src.length)
                last = s.end
            }
        }
    }

    @Test fun largeInputIsFast() {
        val line = "val x = listOf(1, 2, 3).map { it * 2 } // comment \"string\"\n"
        val src = line.repeat(20_000)
        val started = System.nanoTime()
        val spans = tokenize(src, CodeLangs.of("A.kt"))
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue(spans.size > 100_000)
        assertTrue("took ${ms}ms for ${src.length} chars", ms < 3_000)
    }

    // ---- per-line spans

    @Test fun spansAreSplitPerLine() {
        val lines = listOf("val a = 1 /* start", "still comment", "end */ val b = 2")
        val perLine = tokenizeLines(lines, CodeLangs.of("A.kt"))
        assertEquals(lines.size, perLine.size)
        assertEquals(Span(10, 18, Tok.COMMENT).toString(), perLine[0].last { it.tok == Tok.COMMENT }.toString())
        assertEquals(listOf(Span(0, 13, Tok.COMMENT).toString()), perLine[1].map { it.toString() })
        assertEquals(Span(0, 6, Tok.COMMENT).toString(), perLine[2].first().toString())
        assertTrue(perLine[2].any { it.tok == Tok.NUMBER })
    }

    // ---- unified patches

    @Test fun patchLinesGetTheirNumbers() {
        val patch = "@@ -10,3 +10,4 @@ fun x()\n keep\n-gone\n+new1\n+new2\n tail\n\\ No newline at end of file\n"
        val lines = parsePatch(patch)
        assertEquals(PatchKind.HUNK, lines[0].kind)
        val keep = lines.first { it.text == "keep" }
        assertEquals(10 to 10, keep.oldNo to keep.newNo)
        assertEquals(listOf(11), lines.filter { it.kind == PatchKind.DEL }.map { it.oldNo })
        val adds = lines.filter { it.kind == PatchKind.ADD }
        assertEquals(listOf(11, 12), adds.map { it.newNo })
        assertEquals("new1", adds.first().text)
        val tail = lines.first { it.text == "tail" }
        assertEquals(12 to 13, tail.oldNo to tail.newNo)
        assertEquals(PatchKind.NOTE, lines.last().kind)
        assertEquals(7, lines.size) // no phantom blank line from the trailing newline
    }
}
