package com.gitplay.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle

/** Dependency-free, single-pass syntax highlighter. Good enough for reading code on a phone. */
object Highlighter {

    class Palette(
        val keyword: Color,
        val string: Color,
        val comment: Color,
        val number: Color,
        val type: Color,
    )

    val LightPalette = Palette(
        keyword = Color(0xFF8250DF),
        string = Color(0xFF0A7D4B),
        comment = Color(0xFF8A8F98),
        number = Color(0xFFB35900),
        type = Color(0xFF0969DA),
    )

    val DarkPalette = Palette(
        keyword = Color(0xFFC4A1FF),
        string = Color(0xFF7EE2B8),
        comment = Color(0xFF6B7782),
        number = Color(0xFFFFB86B),
        type = Color(0xFF79C0FF),
    )

    private enum class Family { CLIKE, HASH, MARKUP, PLAIN }

    private val clike = setOf(
        "kt", "kts", "java", "js", "jsx", "ts", "tsx", "mjs", "cjs", "c", "h", "cpp", "hpp", "cc", "cs",
        "go", "rs", "swift", "dart", "php", "scala", "gradle", "css", "scss", "json", "jsonc", "groovy", "proto",
    )
    private val hash = setOf(
        "py", "rb", "sh", "bash", "zsh", "yml", "yaml", "toml", "ini", "properties", "conf", "gitignore",
        "dockerfile", "r", "pl", "mk", "makefile", "env", "cfg",
    )
    private val markup = setOf("html", "htm", "xml", "svg", "vue", "xaml", "plist")

    private fun familyOf(fileName: String): Family {
        val lower = fileName.lowercase()
        val ext = if (lower.contains('.')) lower.substringAfterLast('.') else lower
        return when {
            ext in clike -> Family.CLIKE
            ext in hash -> Family.HASH
            ext in markup -> Family.MARKUP
            else -> Family.PLAIN
        }
    }

    private val keywords = setOf(
        "abstract", "as", "async", "await", "break", "case", "catch", "class", "const", "continue", "data",
        "def", "default", "defer", "do", "else", "enum", "export", "extends", "extern", "false", "final",
        "finally", "fn", "for", "from", "fun", "func", "function", "if", "impl", "import", "in", "interface",
        "is", "lambda", "let", "match", "mod", "new", "null", "nil", "object", "open", "override", "package",
        "private", "protected", "public", "pub", "return", "sealed", "self", "static", "struct", "super",
        "switch", "this", "throw", "trait", "true", "try", "type", "typealias", "use", "val", "var", "void",
        "when", "while", "with", "yield", "None", "True", "False", "elif", "except", "pass", "raise", "not",
        "and", "or", "fi", "then", "done", "esac", "local", "readonly", "go", "select", "chan", "range",
        "where", "suspend", "inline", "internal", "companion", "init", "lateinit", "by", "typeof",
        "instanceof", "delete", "undefined", "unsafe", "mut", "ref", "loop", "crate", "using", "namespace",
        "virtual", "int", "long", "float", "double", "bool", "boolean", "string", "char", "byte", "short",
        "unsigned", "signed", "include", "define", "require", "module", "begin", "end", "unless", "implements",
    )

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isIdentPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    /** [text] must already be normalised (no tabs / carriage returns) so offsets match what the UI draws. */
    fun highlight(text: String, fileName: String, p: Palette): AnnotatedString {
        val family = familyOf(fileName)
        if (family == Family.PLAIN) return AnnotatedString(text)
        return buildAnnotatedString {
            append(text)
            val n = text.length
            val keywordStyle = SpanStyle(color = p.keyword)
            val stringStyle = SpanStyle(color = p.string)
            val commentStyle = SpanStyle(color = p.comment, fontStyle = FontStyle.Italic)
            val numberStyle = SpanStyle(color = p.number)
            val typeStyle = SpanStyle(color = p.type)
            var i = 0

            fun endOfLine(from: Int): Int {
                val e = text.indexOf('\n', from)
                return if (e < 0) n else e
            }

            while (i < n) {
                val c = text[i]

                if (family == Family.MARKUP) {
                    if (text.startsWith("<!--", i)) {
                        val e = text.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
                        addStyle(commentStyle, i, e)
                        i = e
                        continue
                    }
                    if (c == '<' && i + 1 < n && (text[i + 1].isLetter() || text[i + 1] in "/?!")) {
                        val e = text.indexOf('>', i).let { if (it < 0) n else it + 1 }
                        addStyle(keywordStyle, i, e)
                        var j = i
                        while (j < e) {
                            val q = text[j]
                            if (q == '"' || q == '\'') {
                                val close = text.indexOf(q, j + 1).let { if (it < 0 || it >= e) e - 1 else it }
                                addStyle(stringStyle, j, close + 1)
                                j = close + 1
                            } else j++
                        }
                        i = e
                        continue
                    }
                    i++
                    continue
                }

                // comments
                if (family == Family.CLIKE && c == '/' && i + 1 < n) {
                    if (text[i + 1] == '/') {
                        val e = endOfLine(i)
                        addStyle(commentStyle, i, e)
                        i = e
                        continue
                    }
                    if (text[i + 1] == '*') {
                        val e = text.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                        addStyle(commentStyle, i, e)
                        i = e
                        continue
                    }
                }
                if (family == Family.HASH && c == '#') {
                    val e = endOfLine(i)
                    addStyle(commentStyle, i, e)
                    i = e
                    continue
                }

                // strings
                if (c == '"' || c == '\'' || (c == '`' && family == Family.CLIKE)) {
                    val triple = family == Family.HASH && i + 2 < n && text[i + 1] == c && text[i + 2] == c
                    val e: Int
                    if (triple) {
                        val close = text.indexOf("$c$c$c", i + 3)
                        e = if (close < 0) n else close + 3
                    } else {
                        var j = i + 1
                        val multiline = c == '`'
                        while (j < n) {
                            val d = text[j]
                            if (d == '\\') { j += 2; continue }
                            if (d == c) { j++; break }
                            if (d == '\n' && !multiline) break
                            j++
                        }
                        e = j.coerceAtMost(n)
                    }
                    addStyle(stringStyle, i, e)
                    i = e
                    continue
                }

                // numbers
                if (c.isDigit() && (i == 0 || !isIdentPart(text[i - 1]))) {
                    var j = i + 1
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_')) j++
                    addStyle(numberStyle, i, j)
                    i = j
                    continue
                }

                // identifiers
                if (isIdentStart(c)) {
                    var j = i + 1
                    while (j < n && isIdentPart(text[j])) j++
                    val word = text.substring(i, j)
                    when {
                        word in keywords -> addStyle(keywordStyle, i, j)
                        word.length > 1 && word[0].isUpperCase() -> addStyle(typeStyle, i, j)
                    }
                    i = j
                    continue
                }

                i++
            }
        }
    }
}
