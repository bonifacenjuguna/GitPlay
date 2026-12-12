package com.gitplay.app.ui.code

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.gitplay.app.ui.theme.MonoFont

/**
 * The look of code in GitPlay, in one place.
 *
 * Code never inherits the app's Material surfaces. Those are translucent and tinted by the wallpaper or the theme,
 * which is what made code hard to read. Code gets its own opaque, calm "editor" surface and one syntax palette per
 * theme (Night, Black for AMOLED, Day). Every syntax colour clears WCAG AA (4.5:1) on its own background.
 */
@Immutable
class CodeColors(
    val dark: Boolean,
    /** The editor surface. */
    val bg: Color,
    /** Title bars and status strips, a step away from [bg]. */
    val chrome: Color,
    /** The line-number gutter. */
    val gutter: Color,
    val border: Color,
    /** Plain, uncoloured code. */
    val text: Color,
    /** Secondary text on [chrome]. */
    val muted: Color,
    val lineNumber: Color,
    val lineNumberActive: Color,
    /** Translucent band for the current / linked line. */
    val activeLine: Color,
    /** Translucent highlight behind search matches. */
    val match: Color,
    val cursor: Color,
    // diffs: translucent so they sit on any surface
    val addBg: Color,
    val delBg: Color,
    val addGutter: Color,
    val delGutter: Color,
    val addInk: Color,
    val delInk: Color,
    val hunkBg: Color,
    val hunkInk: Color,
    syntax: Map<Tok, Color>,
) {
    private val styles: Array<SpanStyle> = Array(Tok.entries.size) { i ->
        val tok = Tok.entries[i]
        SpanStyle(
            color = syntax[tok] ?: text,
            fontStyle = if (tok == Tok.COMMENT) FontStyle.Italic else null,
            fontWeight = if (tok == Tok.HEADING) FontWeight.Bold else null,
        )
    }

    fun style(tok: Tok): SpanStyle = styles[tok.ordinal]
}

private fun c(hex: Long) = Color(0xFF000000 or hex)

private val NightSyntax = mapOf(
    Tok.KEYWORD to c(0xBB9AF7), Tok.STRING to c(0x9ECE6A), Tok.COMMENT to c(0x7F89B0), Tok.NUMBER to c(0xFF9E64),
    Tok.TYPE to c(0x2AC3DE), Tok.FUNCTION to c(0x7AA2F7), Tok.PROPERTY to c(0x73DACA), Tok.CONSTANT to c(0xFF966C),
    Tok.ANNOTATION to c(0xE0AF68), Tok.OPERATOR to c(0x89DDFF), Tok.TAG to c(0xF7768E), Tok.ATTRIBUTE to c(0xE0AF68),
    Tok.KEY to c(0x7AA2F7), Tok.VARIABLE to c(0xFFC777), Tok.HEADING to c(0x7AA2F7), Tok.ADDED to c(0x9ECE6A),
    Tok.REMOVED to c(0xF7768E), Tok.HUNK to c(0x7DCFFF), Tok.META to c(0x7F89B0),
)

private val DaySyntax = mapOf(
    Tok.KEYWORD to c(0x8250DF), Tok.STRING to c(0x0A7D4B), Tok.COMMENT to c(0x6B7280), Tok.NUMBER to c(0xB35900),
    Tok.TYPE to c(0x0369A1), Tok.FUNCTION to c(0x1558D6), Tok.PROPERTY to c(0x0F766E), Tok.CONSTANT to c(0xB54708),
    Tok.ANNOTATION to c(0x9A6700), Tok.OPERATOR to c(0x0E7490), Tok.TAG to c(0xBE185D), Tok.ATTRIBUTE to c(0x9A6700),
    Tok.KEY to c(0x1558D6), Tok.VARIABLE to c(0xB54708), Tok.HEADING to c(0x1558D6), Tok.ADDED to c(0x1A7F37),
    Tok.REMOVED to c(0xCF222E), Tok.HUNK to c(0x0969DA), Tok.META to c(0x6B7280),
)

private val Night = CodeColors(
    dark = true,
    bg = c(0x1A1B26), chrome = c(0x16161E), gutter = c(0x171822), border = c(0x2A2E42),
    text = c(0xC0CAF5), muted = c(0x8A93B8), lineNumber = c(0x5F6894), lineNumberActive = c(0xA9B1D6),
    activeLine = Color(0x247AA2F7), match = Color(0x59E0AF68), cursor = c(0x7AA2F7),
    addBg = Color(0x229ECE6A), delBg = Color(0x22F7768E), addGutter = Color(0x389ECE6A), delGutter = Color(0x38F7768E),
    addInk = c(0x9ECE6A), delInk = c(0xF7768E), hunkBg = Color(0x1A7AA2F7), hunkInk = c(0x7DCFFF),
    syntax = NightSyntax,
)

/** AMOLED: the Night palette on near-black, so the editor does not glow on a true-black page. */
private val Black = CodeColors(
    dark = true,
    bg = c(0x0A0B10), chrome = c(0x05060A), gutter = c(0x07080C), border = c(0x1C2030),
    text = c(0xC0CAF5), muted = c(0x8A93B8), lineNumber = c(0x5F6894), lineNumberActive = c(0xA9B1D6),
    activeLine = Color(0x267AA2F7), match = Color(0x59E0AF68), cursor = c(0x7AA2F7),
    addBg = Color(0x229ECE6A), delBg = Color(0x22F7768E), addGutter = Color(0x389ECE6A), delGutter = Color(0x38F7768E),
    addInk = c(0x9ECE6A), delInk = c(0xF7768E), hunkBg = Color(0x1A7AA2F7), hunkInk = c(0x7DCFFF),
    syntax = NightSyntax,
)

private val Day = CodeColors(
    dark = false,
    bg = c(0xFFFFFF), chrome = c(0xF4F5F8), gutter = c(0xF8F9FB), border = c(0xDADDE5),
    text = c(0x1F2430), muted = c(0x5D6475), lineNumber = c(0x8A91A5), lineNumberActive = c(0x1F2430),
    activeLine = Color(0x1F1558D6), match = Color(0x73FFD33D), cursor = c(0x1558D6),
    addBg = Color(0x1F1A7F37), delBg = Color(0x1ACF222E), addGutter = Color(0x331A7F37), delGutter = Color(0x2DCF222E),
    addInk = c(0x1A7F37), delInk = c(0xCF222E), hunkBg = Color(0x140969DA), hunkInk = c(0x0969DA),
    syntax = DaySyntax,
)

/** Picks the palette from the app's current theme (including the AMOLED black option). */
@Composable
fun rememberCodeColors(): CodeColors {
    val background = MaterialTheme.colorScheme.background
    val lum = background.luminance()
    return when {
        lum >= 0.5f -> Day
        lum < 0.002f -> Black
        else -> Night
    }
}

// ---------------------------------------------------------------------------------------------------- text styles

/** Line height as a multiple of the font size. One value everywhere, so gutters and code always line up. */
const val CODE_LINE_FACTOR = 1.55f

/** JetBrains Mono advances exactly 0.6 em per character, which is how gutters and wide-line widths are sized. */
const val CODE_CHAR_WIDTH_EM = 0.6f

/**
 * The one text style for code. Each line is exactly `fontSize * [CODE_LINE_FACTOR]` tall (no trimming), ligatures are
 * off so `->` and `!=` stay two characters wide, and the style is the same in a gutter, a diff and an editor.
 */
fun codeTextStyle(fontSize: Float, color: Color): TextStyle = TextStyle(
    fontFamily = MonoFont,
    fontSize = fontSize.sp,
    lineHeight = (fontSize * CODE_LINE_FACTOR).sp,
    color = color,
    fontFeatureSettings = "calt 0, liga 0",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

// ---------------------------------------------------------------------------------------------------- applying tokens

/** Texts longer than this are shown plain: highlighting them would cost more than it helps on a phone. */
const val MAX_HIGHLIGHT_CHARS = 250_000

fun highlightCode(text: String, lang: CodeLang, colors: CodeColors, maxChars: Int = MAX_HIGHLIGHT_CHARS): AnnotatedString {
    if (lang.isPlain || text.length > maxChars) return AnnotatedString(text)
    val spans = tokenize(text, lang)
    if (spans.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (s in spans) addStyle(colors.style(s.tok), s.start, s.end)
    }
}

/** One styled string per line, tokenised together so multi-line comments and strings colour correctly. */
fun highlightEachLine(lines: List<String>, lang: CodeLang, colors: CodeColors, maxChars: Int = MAX_HIGHLIGHT_CHARS): List<AnnotatedString> {
    val total = lines.sumOf { it.length + 1 }
    if (lang.isPlain || total > maxChars) return lines.map { AnnotatedString(it) }
    val perLine = tokenizeLines(lines, lang)
    return lines.mapIndexed { i, line ->
        val spans = perLine[i]
        if (spans.isEmpty()) AnnotatedString(line) else buildAnnotatedString {
            append(line)
            for (s in spans) addStyle(colors.style(s.tok), s.start, s.end)
        }
    }
}
