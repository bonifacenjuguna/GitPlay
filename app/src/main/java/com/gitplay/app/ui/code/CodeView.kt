package com.gitplay.app.ui.code

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.copyText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * GitPlay code engine, part 2: the pieces every screen builds code UI from.
 *
 *   CodePanel        the opaque, bordered editor surface
 *   CodeTitleBar     file icon, name, language / line count, actions
 *   CodeCopyButton   copy with a checkmark confirmation
 *   CodeBlock        read-only snippet: gutter, highlighting, selection, collapse. README fences, gists, previews
 *   CodeEditorField  editable: the same look, with live highlighting while you type
 *
 * The file viewer and the diff views are built from the same colours and text style (CodeTheme.kt), so code looks
 * like one thing everywhere in the app.
 */

val CodeShape = RoundedCornerShape(12.dp)

@Composable
fun CodePanel(
    modifier: Modifier = Modifier,
    colors: CodeColors = rememberCodeColors(),
    borderColor: Color = colors.border,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(CodeShape)
            .background(colors.bg)
            .border(1.dp, borderColor, CodeShape),
        content = content,
    )
}

/** A slim title bar in the editor "chrome" colour. Draws its own bottom rule. */
@Composable
fun CodeTitleBar(
    title: String,
    colors: CodeColors,
    modifier: Modifier = Modifier,
    fileName: String? = null,
    meta: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().background(colors.chrome).height(40.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (fileName != null) {
                FileTypeIcon(fileName, isDir = false, size = 16.dp)
            } else {
                Icon(painterResource(Ic.Code), null, Modifier.size(16.dp), tint = colors.muted)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = codeTextStyle(12f, colors.text).copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (meta != null) {
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                )
            }
            actions()
        }
        HorizontalDivider(color = colors.border)
    }
}

@Composable
fun CodeCopyButton(text: String, colors: CodeColors, modifier: Modifier = Modifier, label: String = "Code") {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    IconButton(onClick = { copyText(context, label, text); copied = true }, modifier = modifier.size(36.dp)) {
        Icon(
            painterResource(if (copied) Ic.CheckCircle else Ic.Copy),
            if (copied) "Copied" else "Copy code",
            Modifier.size(16.dp),
            tint = if (copied) colors.addInk else colors.muted,
        )
    }
}

private const val SYNC_HIGHLIGHT_CHARS = 8_000
private const val COLLAPSE_SLACK = 6
private const val HARD_LINE_CAP = 3_000
private val BlockPad = 10.dp

/**
 * A read-only code snippet that looks like an editor.
 *
 * @param fileName used for the title, the icon and to pick the language
 * @param language a fence label such as "kotlin"; wins over [fileName] when it is a known language
 * @param collapseAfter show this many lines first and offer the rest behind a tap; 0 never collapses
 * @param highlightLines 1-based lines to mark, e.g. the line a search result points at
 */
@Composable
fun CodeBlock(
    code: String,
    modifier: Modifier = Modifier,
    fileName: String? = null,
    language: String? = null,
    title: String? = null,
    showHeader: Boolean = true,
    lineNumbers: Boolean = true,
    fontSize: Float = 12.5f,
    collapseAfter: Int = 40,
    highlightLines: Set<Int> = emptySet(),
) {
    val colors = rememberCodeColors()
    val lang = remember(fileName, language) {
        val fromFence = CodeLangs.of(language)
        if (fromFence.isPlain) CodeLangs.of(fileName) else fromFence
    }
    val text = remember(code) { normalizeCode(code).trimEnd('\n') }
    val allLines = remember(text) { text.split('\n') }
    val total = allLines.size

    var expanded by remember(text) { mutableStateOf(false) }
    val collapsible = collapseAfter > 0 && total > collapseAfter + COLLAPSE_SLACK
    val limit = if (collapsible && !expanded) collapseAfter else minOf(total, HARD_LINE_CAP)
    val remaining = total - limit
    val shownText = remember(text, limit) { if (limit >= total) text else allLines.take(limit).joinToString("\n") }

    // Small snippets are coloured immediately, so there is no flash of plain text. Big ones are done off the main thread.
    val small = shownText.length <= SYNC_HIGHLIGHT_CHARS
    val quick = remember(shownText, lang, colors) { if (small) highlightCode(shownText, lang, colors) else null }
    val slow by produceState<AnnotatedString?>(null, shownText, lang, colors) {
        value = if (small) null else withContext(Dispatchers.Default) { highlightCode(shownText, lang, colors) }
    }
    val body = quick ?: slow ?: AnnotatedString(shownText)

    val style = remember(fontSize, colors) { codeTextStyle(fontSize, colors.text) }
    val gutterStyle = remember(fontSize, colors) { codeTextStyle(fontSize, colors.lineNumber).copy(textAlign = TextAlign.End) }
    val gutterText = remember(limit, highlightLines, colors) {
        buildAnnotatedString {
            for (n in 1..limit) {
                val start = length
                append(n.toString())
                if (n < limit) append('\n')
                if (n in highlightLines) {
                    addStyle(SpanStyle(color = colors.lineNumberActive, fontWeight = FontWeight.Bold), start, start + n.toString().length)
                }
            }
        }
    }
    val lineHeightSp = fontSize * CODE_LINE_FACTOR
    val hScroll = rememberScrollState()
    val wrap = rememberWrapLines()

    CodePanel(modifier, colors) {
        if (showHeader) {
            val named = title != null || fileName != null
            CodeTitleBar(
                title = title ?: fileName?.substringAfterLast('/') ?: if (lang.isPlain) "Code" else lang.label,
                colors = colors,
                fileName = fileName,
                meta = buildList {
                    if (named && !lang.isPlain) add(lang.label)
                    add("$total ${if (total == 1) "line" else "lines"}")
                }.joinToString("  ·  "),
                actions = { CodeCopyButton(text, colors) },
            )
        }

        if (wrap) {
            WrappedCode(body, lineNumbers, highlightLines, fontSize, style, gutterStyle, colors)
        } else Row(
            Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                if (highlightLines.isNotEmpty()) {
                    val lh = lineHeightSp.sp.toPx()
                    val top = BlockPad.toPx()
                    for (n in highlightLines) {
                        if (n in 1..limit) drawRect(colors.activeLine, Offset(0f, top + (n - 1) * lh), Size(size.width, lh))
                    }
                }
            },
        ) {
            if (lineNumbers) {
                Text(
                    gutterText,
                    style = gutterStyle,
                    softWrap = false,
                    modifier = Modifier
                        .background(colors.gutter)
                        .drawBehind {
                            drawLine(colors.border, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1.dp.toPx())
                        }
                        .padding(start = 12.dp, end = 10.dp, top = BlockPad, bottom = BlockPad),
                )
            }
            Box(Modifier.weight(1f).horizontalScroll(hScroll)) {
                SelectionContainer {
                    Text(
                        body,
                        style = style,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = BlockPad),
                    )
                }
            }
        }

        if (remaining > 0 || (collapsible && expanded)) {
            HorizontalDivider(color = colors.border)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.chrome)
                    .then(if (collapsible) Modifier.clickable { expanded = !expanded } else Modifier)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        collapsible && !expanded -> "Show $remaining more ${if (remaining == 1) "line" else "lines"}"
                        remaining > 0 -> "Showing the first $limit of $total lines"
                        else -> "Show less"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (collapsible) MaterialTheme.colorScheme.primary else colors.muted,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- editor

private const val EDITOR_HIGHLIGHT_CHARS = 60_000

private class HighlightTransformation(private val lang: CodeLang, private val colors: CodeColors) : VisualTransformation {
    // Same length as the input and no characters added, so every offset maps to itself.
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlightCode(text.text, lang, colors, EDITOR_HIGHLIGHT_CHARS), OffsetMapping.Identity)
}

/**
 * An editable code field: line numbers that stay put while you scroll sideways, live syntax colours, no soft wrap
 * (so every number lines up with its line), a focus ring, and the same colours as the viewer.
 */
@Composable
fun CodeEditorField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fileName: String? = null,
    title: String = "Contents",
    placeholder: String? = null,
    minLines: Int = 12,
    fontSize: Float = 13f,
) {
    val colors = rememberCodeColors()
    val lang = remember(fileName) { CodeLangs.of(fileName) }
    val density = LocalDensity.current
    var focused by remember { mutableStateOf(false) }

    val lineCount = remember(value) { value.count { it == '\n' } + 1 }
    val rows = maxOf(lineCount, minLines)
    val style = remember(fontSize, colors) { codeTextStyle(fontSize, colors.text) }
    val gutterStyle = remember(fontSize, colors) { codeTextStyle(fontSize, colors.lineNumber).copy(textAlign = TextAlign.End) }
    val gutterText = remember(rows) { (1..rows).joinToString("\n") }
    val transformation = remember(lang, colors) { HighlightTransformation(lang, colors) }

    val charWidth: Dp = with(density) { (fontSize * CODE_CHAR_WIDTH_EM).sp.toDp() }
    val gutterWidth = charWidth * rows.toString().length.coerceAtLeast(2) + 24.dp
    val vPad = 12.dp
    val minHeight = with(density) { (fontSize * CODE_LINE_FACTOR * minLines).sp.toDp() } + vPad * 2
    val hScroll = rememberScrollState()

    CodePanel(
        modifier,
        colors,
        borderColor = if (focused) MaterialTheme.colorScheme.primary else colors.border,
    ) {
        CodeTitleBar(
            title = title,
            colors = colors,
            fileName = fileName?.takeIf { it.isNotBlank() },
            meta = buildList {
                if (!lang.isPlain) add(lang.label)
                add("$lineCount ${if (lineCount == 1) "line" else "lines"}")
            }.joinToString("  ·  "),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val codeMinWidth = (maxWidth - gutterWidth).coerceAtLeast(120.dp)
            Row(Modifier.fillMaxWidth()) {
                Text(
                    gutterText,
                    style = gutterStyle,
                    softWrap = false,
                    modifier = Modifier
                        .width(gutterWidth)
                        .background(colors.gutter)
                        .drawBehind {
                            drawLine(colors.border, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1.dp.toPx())
                        }
                        .padding(end = 10.dp, top = vPad, bottom = vPad),
                )
                Box(Modifier.weight(1f).horizontalScroll(hScroll)) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        textStyle = style,
                        cursorBrush = SolidColor(colors.cursor),
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                        modifier = Modifier
                            .widthIn(min = codeMinWidth)
                            .heightIn(min = minHeight)
                            .onFocusChanged { focused = it.isFocused },
                        decorationBox = { inner ->
                            Box(Modifier.padding(horizontal = 12.dp, vertical = vPad)) {
                                if (value.isEmpty() && placeholder != null) {
                                    Text(placeholder, style = style.copy(color = colors.lineNumber))
                                }
                                inner()
                            }
                        },
                    )
                }
            }
        }
    }
}

/** The "wrap long lines" setting, which is on unless it has been turned off. */
@Composable
internal fun rememberWrapLines(): Boolean {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.gitplay.app.GitPlayApp
    val flow = remember(app) { app?.container?.prefs?.wrapLines ?: kotlinx.coroutines.flow.MutableStateFlow(true) }
    val wrap by flow.collectAsStateWithLifecycle()
    return wrap
}

/** Wrapped code is drawn line by line, so each number stays beside the line it counts however tall that line gets. */
@Composable
private fun WrappedCode(
    body: AnnotatedString,
    lineNumbers: Boolean,
    highlightLines: Set<Int>,
    fontSize: Float,
    style: androidx.compose.ui.text.TextStyle,
    gutterStyle: androidx.compose.ui.text.TextStyle,
    colors: CodeColors,
) {
    val lines = remember(body) {
        var start = 0
        body.text.split('\n').map { line -> body.subSequence(start, start + line.length).also { start += line.length + 1 } }
    }
    val digits = lines.size.toString().length.coerceAtLeast(2)
    val numberWidth = with(androidx.compose.ui.platform.LocalDensity.current) { (fontSize * CODE_CHAR_WIDTH_EM).sp.toDp() } * digits + 22.dp
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(vertical = BlockPad)) {
            lines.forEachIndexed { i, line ->
                Row(Modifier.fillMaxWidth().background(if (i + 1 in highlightLines) colors.activeLine else androidx.compose.ui.graphics.Color.Transparent)) {
                    if (lineNumbers) {
                        androidx.compose.foundation.text.selection.DisableSelection {
                            Text((i + 1).toString(), style = gutterStyle, softWrap = false, modifier = Modifier.width(numberWidth).padding(start = 12.dp, end = 10.dp))
                        }
                    }
                    Text(if (line.isEmpty()) AnnotatedString(" ") else line, style = style, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                }
            }
        }
    }
}
