package com.gitplay.app.ui.code

/*
 * GitPlay code engine, part 1: turning text into coloured ranges.
 *
 * This file is plain Kotlin on purpose (no Compose, no Android) so it can be unit-tested on the JVM and reused by
 * every surface that shows code: the file viewer, diffs, README blocks, search hits, gists and the editor.
 * It is a single forward pass over the text. It is not a parser. It aims to colour what a reader expects and to
 * never throw, loop forever or swallow the rest of a file because of one stray quote.
 */

/** What kind of thing a range of text is. The theme decides which colour each one gets. */
enum class Tok {
    KEYWORD, STRING, COMMENT, NUMBER, TYPE, FUNCTION, PROPERTY, CONSTANT, ANNOTATION, OPERATOR,
    TAG, ATTRIBUTE, KEY, VARIABLE, HEADING, ADDED, REMOVED, HUNK, META,
}

/** [start] inclusive, [end] exclusive, offsets into the tokenised text. Spans never overlap and are sorted. */
class Span(val start: Int, val end: Int, val tok: Tok) {
    override fun toString() = "$tok[$start,$end)"
}

enum class Family { PLAIN, CLIKE, CSS, JSON, SCRIPT, CONFIG, MARKUP, SQL, MARKDOWN, DIFF }

/** A language: how to tokenise it ([family]) and what to call it in the UI ([label]). */
class CodeLang(val family: Family, val label: String) {
    val isPlain get() = family == Family.PLAIN
}

object CodeLangs {
    val Plain = CodeLang(Family.PLAIN, "Plain text")

    private val table: Map<String, CodeLang> = buildMap {
        fun add(family: Family, label: String, vararg keys: String) {
            val lang = CodeLang(family, label)
            keys.forEach { put(it, lang) }
        }
        add(Family.CLIKE, "Kotlin", "kt", "kts", "kotlin")
        add(Family.CLIKE, "Java", "java")
        add(Family.CLIKE, "JavaScript", "js", "jsx", "mjs", "cjs", "javascript", "node")
        add(Family.CLIKE, "TypeScript", "ts", "tsx", "typescript")
        add(Family.CLIKE, "C", "c", "h")
        add(Family.CLIKE, "C++", "cpp", "hpp", "cc", "cxx", "hh", "c++")
        add(Family.CLIKE, "C#", "cs", "csharp")
        add(Family.CLIKE, "Go", "go", "golang")
        add(Family.CLIKE, "Rust", "rs", "rust")
        add(Family.CLIKE, "Swift", "swift")
        add(Family.CLIKE, "Dart", "dart")
        add(Family.CLIKE, "PHP", "php")
        add(Family.CLIKE, "Scala", "scala")
        add(Family.CLIKE, "Groovy", "groovy", "gradle")
        add(Family.CLIKE, "Protobuf", "proto")
        add(Family.CSS, "CSS", "css")
        add(Family.CSS, "SCSS", "scss", "sass")
        add(Family.CSS, "Less", "less")
        add(Family.JSON, "JSON", "json", "jsonc", "json5", "geojson")
        add(Family.SCRIPT, "Python", "py", "python", "pyi")
        add(Family.SCRIPT, "Ruby", "rb", "ruby")
        add(Family.SCRIPT, "Shell", "sh", "bash", "zsh", "shell", "console", "fish")
        add(Family.SCRIPT, "R", "r")
        add(Family.SCRIPT, "Perl", "pl")
        add(Family.SCRIPT, "Makefile", "mk", "makefile")
        add(Family.SCRIPT, "Dockerfile", "dockerfile")
        add(Family.CONFIG, "YAML", "yml", "yaml")
        add(Family.CONFIG, "TOML", "toml")
        add(Family.CONFIG, "INI", "ini", "cfg", "conf")
        add(Family.CONFIG, "Properties", "properties")
        add(Family.CONFIG, "Env", "env")
        add(Family.CONFIG, "Git ignore", "gitignore", "dockerignore")
        add(Family.MARKUP, "HTML", "html", "htm", "xhtml", "vue")
        add(Family.MARKUP, "XML", "xml", "xaml", "plist", "xsd")
        add(Family.MARKUP, "SVG", "svg")
        add(Family.SQL, "SQL", "sql")
        add(Family.MARKDOWN, "Markdown", "md", "markdown", "mdx")
        add(Family.DIFF, "Diff", "diff", "patch")
    }

    /** [nameOrLang] is a file name or path ("src/Main.kt", ".gitignore") or a Markdown fence label ("kotlin"). */
    fun of(nameOrLang: String?): CodeLang {
        val raw = nameOrLang?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty()) return Plain
        val base = raw.substringAfterLast('/')
        table[base]?.let { return it }
        val ext = if (base.contains('.')) base.substringAfterLast('.') else base
        return table[ext] ?: Plain
    }
}

/** The same clean-up everywhere, so offsets and line numbers agree between the tokenizer and what is drawn. */
fun normalizeCode(text: String): String = text.replace("\r", "").replace("\t", "    ")

// ---------------------------------------------------------------------------------------------------- entry points

fun tokenize(text: String, lang: CodeLang): List<Span> {
    if (text.isEmpty()) return emptyList()
    return when (lang.family) {
        Family.PLAIN -> emptyList()
        Family.MARKUP -> scanMarkup(text)
        Family.CONFIG -> scanConfig(text)
        Family.MARKDOWN -> scanMarkdown(text)
        Family.DIFF -> scanDiff(text)
        else -> CodeScanner(text, rulesFor(lang)).run()
    }
}

/**
 * Tokenises several lines as one document, so a block comment or a multi-line string is still seen as one,
 * and returns the spans per line, relative to the start of each line.
 */
fun tokenizeLines(lines: List<String>, lang: CodeLang): List<List<Span>> {
    val result = List(lines.size) { ArrayList<Span>(0) }
    if (lines.isEmpty() || lang.isPlain) return result
    val blob = lines.joinToString("\n")
    val starts = IntArray(lines.size)
    var at = 0
    for (i in lines.indices) { starts[i] = at; at += lines[i].length + 1 }
    var line = 0
    for (span in tokenize(blob, lang)) {
        while (line < lines.size - 1 && starts[line + 1] <= span.start) line++
        var l = line
        var from = span.start
        while (l < lines.size && from < span.end) {
            val lineEnd = starts[l] + lines[l].length
            val to = minOf(span.end, lineEnd)
            if (to > from) result[l] += Span(from - starts[l], to - starts[l], span.tok)
            from = lineEnd + 1
            l++
        }
    }
    return result
}

// ---------------------------------------------------------------------------------------------------- unified patches

enum class PatchKind { HUNK, ADD, DEL, CONTEXT, NOTE }

/** One line of a unified diff. [oldNo] / [newNo] are 0 when the line does not exist on that side. [text] has no +/- marker. */
class PatchLine(val kind: PatchKind, val oldNo: Int, val newNo: Int, val text: String)

private val hunkHeader = Regex("""^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@""")

fun parsePatch(patch: String): List<PatchLine> {
    val out = ArrayList<PatchLine>()
    var oldNo = 0
    var newNo = 0
    val raw = patch.split('\n')
    for ((index, original) in raw.withIndex()) {
        val line = original.removeSuffix("\r")
        if (line.isEmpty() && index == raw.lastIndex) break // a trailing newline is not a blank context line
        when {
            line.startsWith("@@") -> {
                hunkHeader.find(line)?.let { oldNo = it.groupValues[1].toInt(); newNo = it.groupValues[2].toInt() }
                out += PatchLine(PatchKind.HUNK, 0, 0, line)
            }
            line.startsWith("+") -> out += PatchLine(PatchKind.ADD, 0, newNo++, line.substring(1))
            line.startsWith("-") -> out += PatchLine(PatchKind.DEL, oldNo++, 0, line.substring(1))
            line.startsWith("\\") -> out += PatchLine(PatchKind.NOTE, 0, 0, line.removePrefix("\\").trim())
            else -> out += PatchLine(PatchKind.CONTEXT, oldNo++, newNo++, if (line.startsWith(" ")) line.substring(1) else line)
        }
    }
    return out
}

// ---------------------------------------------------------------------------------------------------- word lists

private fun words(s: String) = s.trim().split(Regex("\\s+")).toHashSet()

private val CLIKE_KEYWORDS = words(
    """abstract as async await break case catch class const continue default defer do else enum export extends extern
    final finally fn for fun func function if impl import in interface is let match mod new object override package
    private protected public pub return sealed static struct super switch this throw throws trait try typealias typeof
    val var void when while with yield suspend inline internal companion lateinit instanceof delete unsafe mut loop
    crate using namespace virtual implements operator volatile synchronized transient native goto readonly declare
    union satisfies keyof infer protocol extension guard fileprivate mutating lazy typedef register auto constexpr
    template typename foreach dynamic required mixin chan fallthrough self assert"""
)
private val CLIKE_SOFT = words("data open by init where inner vararg reified type from use value annotation")
private val CLIKE_LITERALS = words("true false null nil undefined NaN Infinity nullptr")
private val CLIKE_TYPES = words(
    """int long float double bool boolean char byte short string number any unknown never bigint symbol unsigned signed
    i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 uint int8 int16 int32 int64 uint8 uint16 uint32 uint64
    rune size_t str"""
)

private val SCRIPT_KEYWORDS = words(
    """and as assert async await begin break case class continue def del do done elif else elsif end ensure esac except
    export fi finally for from function global if import in is lambda local module next nonlocal not or pass raise
    readonly redo rescue retry return select self cls super then try unless until when while with yield echo exit
    source alias unset declare typeset trap shift"""
)
private val SCRIPT_LITERALS = words("True False None true false nil null")
private val SCRIPT_TYPES = words("str int float bool list dict tuple set bytes")

private val SQL_KEYWORDS = words(
    """select from where and or not in is null as join left right inner outer full cross on group by order having limit
    offset insert into values update set delete create table alter drop add column index primary key foreign references
    unique default check constraint view database schema union all distinct case when then else end exists between like
    ilike asc desc begin commit rollback transaction with returning if cascade truncate grant revoke use explain over
    partition window"""
)
private val SQL_LITERALS = words("true false")
private val SQL_TYPES = words(
    """int integer bigint smallint serial varchar char text boolean bool date time timestamp timestamptz numeric decimal
    float double real json jsonb uuid blob bytea"""
)

// ---------------------------------------------------------------------------------------------------- code scanner

private class Rules(
    val lineComment: String?,
    val blockComment: Boolean,
    val keywords: Set<String>,
    val soft: Set<String>,
    val literals: Set<String>,
    val types: Set<String>,
    val ignoreCase: Boolean = false,
    val backtick: Boolean = false,
    val tripleQuotes: Boolean = false,
    val dollarVars: Boolean = false,
    val atNames: Boolean = false,
    val hashDirectives: Boolean = false,
    val operators: Boolean = true,
    val jsonKeys: Boolean = false,
    val css: Boolean = false,
    val rust: Boolean = false,
    val guessTypes: Boolean = true,
)

private fun rulesFor(lang: CodeLang): Rules = when (lang.family) {
    Family.JSON -> Rules("//", true, emptySet(), emptySet(), setOf("true", "false", "null"), emptySet(), operators = false, jsonKeys = true, guessTypes = false)
    Family.CSS -> Rules(
        if (lang.label == "CSS") null else "//", true, emptySet(), emptySet(), emptySet(), emptySet(),
        atNames = true, operators = false, css = true, guessTypes = false,
    )
    Family.SCRIPT -> Rules(
        "#", false, SCRIPT_KEYWORDS, emptySet(), SCRIPT_LITERALS, SCRIPT_TYPES,
        tripleQuotes = true, dollarVars = true, atNames = true,
    )
    Family.SQL -> Rules("--", true, SQL_KEYWORDS, emptySet(), SQL_LITERALS, SQL_TYPES, ignoreCase = true, guessTypes = false)
    else -> Rules(
        "//", true, CLIKE_KEYWORDS, CLIKE_SOFT, CLIKE_LITERALS, CLIKE_TYPES,
        backtick = true, tripleQuotes = lang.label == "Kotlin" || lang.label == "Swift" || lang.label == "Dart" || lang.label == "Java" || lang.label == "Scala",
        atNames = true, hashDirectives = true, rust = lang.label == "Rust",
    )
}

private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'
private fun isIdentPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'
private fun isAllCaps(w: String): Boolean {
    if (w.length < 2 || !w[0].isLetter()) return false
    var hasLetter = false
    for (ch in w) {
        if (ch.isLetter()) { if (!ch.isUpperCase()) return false; hasLetter = true }
        else if (!(ch.isDigit() || ch == '_')) return false
    }
    return hasLetter
}

private class CodeScanner(private val s: String, private val r: Rules) {
    private val n = s.length
    private val out = ArrayList<Span>()
    private var braceDepth = 0 // CSS: tells selectors from declarations

    private fun add(start: Int, end: Int, tok: Tok) {
        if (end > start) out += Span(start, end, tok)
    }

    private fun lineEnd(from: Int): Int = s.indexOf('\n', from).let { if (it < 0) n else it }

    /** The next character that is not a blank, staying on the same line. */
    private fun nextSig(from: Int): Char {
        var j = from
        while (j < n && (s[j] == ' ' || s[j] == '\t')) j++
        return if (j < n) s[j] else '\u0000'
    }

    private fun prevSig(before: Int): Char {
        var j = before - 1
        while (j >= 0 && (s[j] == ' ' || s[j] == '\t')) j--
        return if (j >= 0) s[j] else '\u0000'
    }

    private fun atLineStart(i: Int): Boolean {
        var j = i - 1
        while (j >= 0 && (s[j] == ' ' || s[j] == '\t')) j--
        return j < 0 || s[j] == '\n'
    }

    /** End of the string that starts at [i], or -1 when the quote is not really a string. */
    private fun stringEnd(i: Int, q: Char): Int {
        if (r.rust && q == '\'') {
            // 'a' is a char, 'a is a lifetime.
            if (i + 2 < n && s[i + 1] != '\\' && s[i + 2] != '\'') return -1
        }
        if (r.tripleQuotes && i + 2 < n && s[i + 1] == q && s[i + 2] == q) {
            val close = s.indexOf("$q$q$q", i + 3)
            return if (close < 0) n else close + 3
        }
        var j = i + 1
        while (j < n) {
            val d = s[j]
            if (d == '\\') { j += 2; continue }
            if (d == q) return j + 1
            if (d == '\n' && q != '`') break
            j++
        }
        return when (q) {
            '\'' -> -1
            '`' -> n
            else -> minOf(j, n)
        }
    }

    fun run(): List<Span> {
        var i = 0
        while (i < n) {
            val c = s[i]
            if (c == ' ' || c == '\n' || c == '\t') { i++; continue }

            // comments
            val lc = r.lineComment
            if (lc != null && s.startsWith(lc, i) && (lc != "#" || i == 0 || s[i - 1] != '$')) {
                val e = lineEnd(i); add(i, e, Tok.COMMENT); i = e; continue
            }
            if (r.blockComment && c == '/' && i + 1 < n && s[i + 1] == '*') {
                val e = s.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                add(i, e, Tok.COMMENT); i = e; continue
            }

            // strings
            if (c == '"' || c == '\'' || (c == '`' && r.backtick)) {
                val e = stringEnd(i, c)
                if (e > i) {
                    val tok = if (r.jsonKeys && nextSig(e) == ':') Tok.KEY else Tok.STRING
                    add(i, e, tok); i = e; continue
                }
                i++; continue
            }

            // rust attributes, C preprocessor directives, CSS colours and ids
            if (c == '#') {
                if (r.css) { i = cssHash(i); continue }
                if (r.hashDirectives) {
                    if (i + 1 < n && (s[i + 1] == '[' || (s[i + 1] == '!' && i + 2 < n && s[i + 2] == '['))) {
                        val close = s.indexOf(']', i).let { if (it < 0 || it > lineEnd(i)) lineEnd(i) else it + 1 }
                        add(i, close, Tok.ANNOTATION); i = close; continue
                    }
                    if (atLineStart(i) && i + 1 < n && s[i + 1].isLetter()) {
                        var j = i + 1
                        while (j < n && s[j].isLetter()) j++
                        add(i, j, Tok.ANNOTATION)
                        if (s.substring(i + 1, j) == "include") {
                            var k = j
                            while (k < n && s[k] == ' ') k++
                            if (k < n && s[k] == '<') {
                                val close = s.indexOf('>', k).let { if (it < 0 || it > lineEnd(k)) -1 else it + 1 }
                                if (close > 0) { add(k, close, Tok.STRING); j = close }
                            }
                        }
                        i = j; continue
                    }
                }
                i++; continue
            }

            // annotations, decorators, @media
            if (r.atNames && c == '@' && i + 1 < n && isIdentStart(s[i + 1])) {
                var j = i + 1
                while (j < n && (isIdentPart(s[j]) || s[j] == '.' || (r.css && s[j] == '-'))) j++
                add(i, j, Tok.ANNOTATION); i = j; continue
            }

            // shell / ruby style variables
            if (r.dollarVars && c == '$') { i = dollar(i); continue }

            // CSS custom properties and class selectors
            if (r.css) {
                if (c == '{') braceDepth++
                if (c == '}' && braceDepth > 0) braceDepth--
                if (c == '-' && i + 1 < n && s[i + 1] == '-') {
                    var j = i + 2
                    while (j < n && (isIdentPart(s[j]) || s[j] == '-')) j++
                    add(i, j, Tok.VARIABLE); i = j; continue
                }
                if (c == '.' && braceDepth == 0 && i + 1 < n && isIdentStart(s[i + 1])) {
                    var j = i + 1
                    while (j < n && (isIdentPart(s[j]) || s[j] == '-')) j++
                    add(i, j, Tok.TYPE); i = j; continue
                }
                if (c == '!' && s.startsWith("!important", i)) { add(i, i + 10, Tok.KEYWORD); i += 10; continue }
            }

            // numbers
            if (c.isDigit() && (i == 0 || !isIdentPart(s[i - 1]))) { i = number(i); continue }

            // identifiers
            if (isIdentStart(c)) { i = identifier(i); continue }

            // operators
            if (r.operators && c in OPERATOR_CHARS) {
                var j = i + 1
                while (j < n && s[j] in OPERATOR_CHARS) j++
                if (j - i >= 2 || c !in "<>") add(i, j, Tok.OPERATOR)
                i = j; continue
            }

            i++
        }
        return out
    }

    private fun cssHash(i: Int): Int {
        var j = i + 1
        while (j < n && (isIdentPart(s[j]) || s[j] == '-')) j++
        if (j == i + 1) return i + 1
        val word = s.substring(i + 1, j)
        val hex = word.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        add(i, j, if (hex && (word.length == 3 || word.length == 4 || word.length == 6 || word.length == 8)) Tok.NUMBER else Tok.TYPE)
        return j
    }

    private fun dollar(i: Int): Int {
        if (i + 1 >= n) return i + 1
        val d = s[i + 1]
        val j = when {
            d == '{' -> s.indexOf('}', i).let { if (it < 0 || it > lineEnd(i)) i + 2 else it + 1 }
            d.isLetter() || d == '_' -> { var k = i + 1; while (k < n && (s[k].isLetterOrDigit() || s[k] == '_')) k++; k }
            d.isDigit() || d in "@*#?!$" -> i + 2
            else -> return i + 1
        }
        add(i, j, Tok.VARIABLE)
        return j
    }

    private fun number(i: Int): Int {
        var j = i
        if (s[i] == '0' && i + 1 < n && s[i + 1] in "xXbBoO") {
            j = i + 2
            while (j < n && (s[j].isLetterOrDigit() || s[j] == '_')) j++
        } else {
            while (j < n && (s[j].isDigit() || s[j] == '_')) j++
            if (j + 1 < n && s[j] == '.' && s[j + 1].isDigit()) {
                j++
                while (j < n && (s[j].isDigit() || s[j] == '_')) j++
            }
            if (j < n && (s[j] == 'e' || s[j] == 'E')) {
                var k = j + 1
                if (k < n && (s[k] == '+' || s[k] == '-')) k++
                if (k < n && s[k].isDigit()) { j = k; while (j < n && s[j].isDigit()) j++ }
            }
            var suffix = 0 // 12px, 3.5f, 10L, 100%
            while (j < n && suffix < 4 && (s[j].isLetter() || s[j] == '%')) { j++; suffix++ }
        }
        add(i, j, Tok.NUMBER)
        return j
    }

    private fun identifier(i: Int): Int {
        var j = i + 1
        while (j < n && (isIdentPart(s[j]) || (r.css && s[j] == '-'))) j++
        val word = s.substring(i, j)
        val key = if (r.ignoreCase) word.lowercase() else word
        val after = nextSig(j)
        val afterMember = prevSig(i) == '.'

        if (r.css) {
            val tok = when {
                after == '(' -> Tok.FUNCTION
                braceDepth == 0 -> Tok.TAG
                after == ':' && !(j + 1 < n && s[j + 1] == ':') -> Tok.PROPERTY
                else -> null
            }
            if (tok != null) add(i, j, tok)
            return j
        }

        val tok: Tok? = when {
            afterMember && onImportLine(i) -> if (r.guessTypes && word[0].isUpperCase()) Tok.TYPE else null
            afterMember -> when {
                after == '(' -> Tok.FUNCTION
                isAllCaps(word) -> Tok.CONSTANT
                r.guessTypes && word[0].isUpperCase() -> Tok.TYPE
                else -> Tok.PROPERTY
            }
            key in r.literals -> Tok.CONSTANT
            key in r.keywords -> Tok.KEYWORD
            key in r.soft && softKeywordHere(word, j, after) -> Tok.KEYWORD
            key in r.types -> Tok.TYPE
            after == '(' -> if (r.guessTypes && word[0].isUpperCase() && !isAllCaps(word)) Tok.TYPE else Tok.FUNCTION
            r.guessTypes && isAllCaps(word) -> Tok.CONSTANT
            r.guessTypes && word[0].isUpperCase() -> Tok.TYPE
            else -> null
        }
        if (tok != null) add(i, j, tok)
        return j
    }

    /** `import a.b.C` / `package a.b` / `use a::b`: the dotted path is a name, not member access. */
    private fun onImportLine(i: Int): Boolean {
        var ls = i
        while (ls > 0 && s[ls - 1] != '\n') ls--
        while (ls < i && (s[ls] == ' ' || s[ls] == '\t')) ls++
        return s.startsWith("import ", ls) || s.startsWith("package ", ls) || s.startsWith("using ", ls) || s.startsWith("from ", ls)
    }

    /** Words such as `data` or `type` are only keywords when something that looks like a declaration follows. */
    private fun softKeywordHere(word: String, end: Int, after: Char): Boolean = when (word) {
        "init" -> after == '{'
        "from" -> after.isLetter() || after == '"' || after == '\''
        else -> after.isLetter() && end < n && (s[end] == ' ')
    }

    private companion object {
        const val OPERATOR_CHARS = "+-*/%=<>!&|^~?"
    }
}

// ---------------------------------------------------------------------------------------------------- markup

private fun scanMarkup(s: String): List<Span> {
    val n = s.length
    val out = ArrayList<Span>()
    fun add(a: Int, b: Int, t: Tok) { if (b > a) out += Span(a, b, t) }
    var i = 0
    while (i < n) {
        val c = s[i]
        if (c == '<' && s.startsWith("<!--", i)) {
            val e = s.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
            add(i, e, Tok.COMMENT); i = e; continue
        }
        if (c == '<' && i + 1 < n && (s[i + 1] == '!' || s[i + 1] == '?')) {
            val e = s.indexOf('>', i).let { if (it < 0) n else it + 1 }
            add(i, e, Tok.ANNOTATION); i = e; continue
        }
        if (c == '<' && i + 1 < n && (s[i + 1].isLetter() || (s[i + 1] == '/' && i + 2 < n && s[i + 2].isLetter()))) {
            var k = i + 1
            if (s[k] == '/') k++
            while (k < n && (s[k].isLetterOrDigit() || s[k] in ":_.-")) k++
            add(i, k, Tok.TAG)
            while (k < n) {
                val ch = s[k]
                if (ch == '>') { add(k, k + 1, Tok.TAG); k++; break }
                if (ch == '/' && k + 1 < n && s[k + 1] == '>') { add(k, k + 2, Tok.TAG); k += 2; break }
                if (ch == '"' || ch == '\'') {
                    val e = s.indexOf(ch, k + 1).let { if (it < 0) n else it + 1 }
                    add(k, e, Tok.STRING); k = e; continue
                }
                if (ch.isLetter() || ch == '_' || ch == ':' || ch == '@') {
                    var e = k + 1
                    while (e < n && (s[e].isLetterOrDigit() || s[e] in "_:.@-")) e++
                    add(k, e, Tok.ATTRIBUTE); k = e; continue
                }
                k++
            }
            i = k; continue
        }
        if (c == '&' && i + 1 < n && (s[i + 1].isLetter() || s[i + 1] == '#')) {
            var k = i + 1
            while (k < n && k - i < 10 && (s[k].isLetterOrDigit() || s[k] == '#')) k++
            if (k < n && s[k] == ';') { add(i, k + 1, Tok.CONSTANT); i = k + 1; continue }
        }
        i++
    }
    return out
}

// ---------------------------------------------------------------------------------------------------- config files

private val CONFIG_CONSTANTS = words("true false null yes no on off ~ True False None")

private fun scanConfig(s: String): List<Span> {
    val n = s.length
    val out = ArrayList<Span>()
    fun add(a: Int, b: Int, t: Tok) { if (b > a) out += Span(a, b, t) }

    var start = 0
    while (start <= n) {
        val end = s.indexOf('\n', start).let { if (it < 0) n else it }
        var p = start
        while (p < end && (s[p] == ' ' || s[p] == '\t')) p++
        if (p < end) {
            val c = s[p]
            if (c == '#' || c == ';') {
                add(p, end, Tok.COMMENT)
            } else {
                if (c == '[') {
                    val close = s.indexOf(']', p)
                    if (close in p + 1 until end && s.substring(close + 1, end).isBlank()) {
                        add(p, close + 1, Tok.TYPE); p = end
                    }
                }
                if (p < end && s[p] == '-' && (p + 1 == end || s[p + 1] == ' ')) {
                    add(p, p + 1, Tok.OPERATOR); p++
                    while (p < end && s[p] == ' ') p++
                }
                if (p < end) p = configKey(s, p, end, ::add)
                configValue(s, p, end, ::add)
            }
        }
        start = end + 1
    }
    return out
}

/** Marks `key:` or `key =` at [from] and returns where the value starts. */
private fun configKey(s: String, from: Int, end: Int, add: (Int, Int, Tok) -> Unit): Int {
    var j = from
    val quoted = s[j] == '"' || s[j] == '\''
    if (quoted) {
        val close = s.indexOf(s[j], j + 1)
        if (close < 0 || close >= end) return from
        j = close + 1
    } else {
        while (j < end && (s[j].isLetterOrDigit() || s[j] in "_.-/$@")) j++
        if (j == from) return from
    }
    var k = j
    while (k < end && s[k] == ' ') k++
    val isColon = k < end && s[k] == ':' && (k + 1 >= end || s[k + 1] == ' ')
    val isEquals = k < end && s[k] == '=' && !(k + 1 < end && s[k + 1] == '=')
    if (!isColon && !isEquals) return from
    add(from, j, Tok.KEY)
    add(k, k + 1, Tok.OPERATOR)
    return k + 1
}

private fun configValue(s: String, from: Int, end: Int, add: (Int, Int, Tok) -> Unit) {
    var i = from
    while (i < end) {
        val c = s[i]
        when {
            c == ' ' || c == '\t' -> i++
            c == '#' && (i == 0 || s[i - 1] == ' ' || s[i - 1] == '\t') -> { add(i, end, Tok.COMMENT); return }
            c == '"' || c == '\'' -> {
                var j = i + 1
                while (j < end && s[j] != c) { if (s[j] == '\\') j++; j++ }
                if (j < end) { add(i, j + 1, Tok.STRING); i = j + 1 } else i++
            }
            c == '$' -> {
                var j = i + 1
                if (j < end && s[j] == '{') { val close = s.indexOf('}', j); j = if (close in j until end) close + 1 else j }
                else while (j < end && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                add(i, j, Tok.VARIABLE); i = maxOf(j, i + 1)
            }
            c == '&' || c == '*' || c == '!' -> {
                var j = i + 1
                while (j < end && (s[j].isLetterOrDigit() || s[j] in "_-")) j++
                if (j > i + 1) add(i, j, Tok.ANNOTATION)
                i = maxOf(j, i + 1)
            }
            c.isLetterOrDigit() || c == '-' || c == '~' || c == '.' -> {
                var j = i + 1
                while (j < end && s[j] !in " ,[]{}:\"'#") j++
                val word = s.substring(i, j)
                when {
                    word in CONFIG_CONSTANTS -> add(i, j, Tok.CONSTANT)
                    word.first().isDigit() || (word.length > 1 && word[0] == '-' && word[1].isDigit()) ->
                        if (word.all { it.isDigit() || it in "._-+eE" }) add(i, j, Tok.NUMBER)
                }
                i = j
            }
            else -> i++
        }
    }
}

// ---------------------------------------------------------------------------------------------------- markdown

private fun scanMarkdown(s: String): List<Span> {
    val n = s.length
    val out = ArrayList<Span>()
    fun add(a: Int, b: Int, t: Tok) { if (b > a) out += Span(a, b, t) }
    var inFence = false
    var start = 0
    while (start <= n) {
        val end = s.indexOf('\n', start).let { if (it < 0) n else it }
        var p = start
        while (p < end && s[p] == ' ') p++
        if (p < end) {
            val fence = s.startsWith("```", p) || s.startsWith("~~~", p)
            when {
                fence -> { add(p, end, Tok.COMMENT); inFence = !inFence }
                inFence -> Unit
                s[p] == '#' -> {
                    var j = p
                    while (j < end && s[j] == '#') j++
                    if (j - p <= 6 && (j == end || s[j] == ' ')) add(p, end, Tok.HEADING) else markdownInline(s, p, end, ::add)
                }
                s[p] == '>' -> add(p, end, Tok.COMMENT)
                end - p >= 3 && (p until end).all { s[it] == '-' } || end - p >= 3 && (p until end).all { s[it] == '*' } -> add(p, end, Tok.COMMENT)
                else -> {
                    var q = p
                    if ((s[q] == '-' || s[q] == '*' || s[q] == '+') && q + 1 < end && s[q + 1] == ' ') {
                        add(q, q + 1, Tok.OPERATOR); q += 2
                        if (s.startsWith("[ ]", q) || s.startsWith("[x]", q) || s.startsWith("[X]", q)) { add(q, q + 3, Tok.CONSTANT); q += 3 }
                    } else if (s[q].isDigit()) {
                        var j = q
                        while (j < end && s[j].isDigit()) j++
                        if (j < end - 1 && s[j] == '.' && s[j + 1] == ' ') { add(q, j + 1, Tok.OPERATOR); q = j + 2 }
                    }
                    markdownInline(s, q, end, ::add)
                }
            }
        }
        start = end + 1
    }
    return out
}

private fun markdownInline(s: String, from: Int, end: Int, add: (Int, Int, Tok) -> Unit) {
    var i = from
    while (i < end) {
        val c = s[i]
        if (c == '`') {
            val close = s.indexOf('`', i + 1)
            if (close in i + 1 until end) { add(i, close + 1, Tok.STRING); i = close + 1; continue }
        }
        if (c == '[') {
            val close = s.indexOf(']', i + 1)
            if (close in i + 1 until end && close + 1 < end && s[close + 1] == '(') {
                val paren = s.indexOf(')', close + 2)
                if (paren in close + 2 until end) {
                    add(i, close + 1, Tok.FUNCTION); add(close + 1, paren + 1, Tok.PROPERTY); i = paren + 1; continue
                }
            }
        }
        i++
    }
}

// ---------------------------------------------------------------------------------------------------- diff files

private fun scanDiff(s: String): List<Span> {
    val n = s.length
    val out = ArrayList<Span>()
    var start = 0
    while (start <= n) {
        val end = s.indexOf('\n', start).let { if (it < 0) n else it }
        if (end > start) {
            val tok = when {
                s.startsWith("+++", start) || s.startsWith("---", start) -> Tok.META
                s.startsWith("diff ", start) || s.startsWith("index ", start) || s.startsWith("new file", start) ||
                    s.startsWith("deleted file", start) || s.startsWith("similarity", start) || s.startsWith("rename ", start) -> Tok.META
                s[start] == '+' -> Tok.ADDED
                s[start] == '-' -> Tok.REMOVED
                s.startsWith("@@", start) -> Tok.HUNK
                else -> null
            }
            if (tok != null) out += Span(start, end, tok)
        }
        start = end + 1
    }
    return out
}
