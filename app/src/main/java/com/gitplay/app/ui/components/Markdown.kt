package com.gitplay.app.ui.components

import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val marker: String, val indent: Int, val text: String, val checked: Boolean?) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String, val lang: String) : MdBlock
    data class Image(val url: String, val alt: String) : MdBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private val headingRegex = Regex("""^(#{1,6})\s+(.*?)\s*#*$""")
private val ruleRegex = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val bulletRegex = Regex("""^(\s*)([-*+]|\d+[.)])\s+(.*)$""")
private val mdImageRegex = Regex("""!\[([^\]]*)]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
private val htmlImgRegex = Regex("""<img\b[^>]*?\bsrc=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
private val htmlAltRegex = Regex("""\balt=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
private val emptyLinkRegex = Regex("""\[\s*]\([^)]*\)""")
private val tagRegex = Regex("""<[^>]+>""")
private val tableSepRegex = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?$""")
private val inlineRegex = Regex(
    """\[([^\]]+)]\(([^)\s]+)[^)]*\)|\*\*([^*]+)\*\*|`([^`]+)`|(?<![*\w])\*([^*\n]+)\*(?!\w)|~~([^~]+)~~"""
)

private val entityRegex = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")
private val entities = mapOf(
    "nbsp" to "\u00A0", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
    "middot" to "·", "bull" to "•", "mdash" to "—", "ndash" to "–", "hellip" to "…",
    "copy" to "©", "reg" to "®", "trade" to "™", "rarr" to "→", "larr" to "←", "times" to "×",
)

private fun decodeEntities(s: String): String = entityRegex.replace(s) { m ->
    val key = m.groupValues[1]
    val code = when {
        key.startsWith("#x") -> key.drop(2).toIntOrNull(16)
        key.startsWith("#") -> key.drop(1).toIntOrNull()
        else -> null
    }
    if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code))
    else entities[key] ?: m.value
}

private fun sanitize(s: String): String =
    s.replace(emptyLinkRegex, "").replace(tagRegex, "").trim()

private fun splitRow(row: String): List<String> =
    row.trim().trim('|').split('|').map { it.trim() }

private fun parseMarkdown(source: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val para = StringBuilder()
    fun flush() {
        if (para.isNotBlank()) out += MdBlock.Paragraph(para.toString().trim())
        para.clear()
    }

    val lines = source.replace("\r\n", "\n").lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val t = line.trim()
        when {
            t.startsWith("```") || t.startsWith("~~~") -> {
                flush()
                val lang = t.trimStart('`', '~').trim()
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```") && !lines[i].trim().startsWith("~~~")) {
                    code.appendLine(lines[i])
                    i++
                }
                out += MdBlock.Code(code.toString().trimEnd(), lang)
            }
            t.isEmpty() || t.startsWith("<!--") -> flush()
            headingRegex.matches(t) -> {
                flush()
                val m = headingRegex.matchEntire(t)!!
                out += MdBlock.Heading(m.groupValues[1].length, m.groupValues[2])
            }
            ruleRegex.matches(t) -> {
                flush()
                out += MdBlock.Rule
            }
            t.contains('|') && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim()) -> {
                flush()
                val header = splitRow(t)
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
                    rows += splitRow(lines[i])
                    i++
                }
                i--
                out += MdBlock.Table(header, rows)
            }
            bulletRegex.matches(line) -> {
                flush()
                val m = bulletRegex.matchEntire(line)!!
                val marker = m.groupValues[2].let { if (it[0].isDigit()) it else "•" }
                var text = m.groupValues[3]
                var checked: Boolean? = null
                when {
                    text.startsWith("[ ] ") -> { checked = false; text = text.drop(4) }
                    text.startsWith("[x] ") || text.startsWith("[X] ") -> { checked = true; text = text.drop(4) }
                }
                out += MdBlock.Bullet(marker, m.groupValues[1].length / 2, text, checked)
            }
            t.startsWith(">") -> {
                flush()
                out += MdBlock.Quote(t.trimStart('>', ' '))
            }
            else -> {
                // Images, either markdown or <img> tags, become their own blocks.
                val images = mdImageRegex.findAll(t).map { it.groupValues[2] to it.groupValues[1] }.toList() +
                    htmlImgRegex.findAll(t).map { m ->
                        m.groupValues[1] to (htmlAltRegex.find(m.value)?.groupValues?.get(1) ?: "")
                    }.toList()
                if (images.isNotEmpty()) {
                    flush()
                    images.forEach { (url, alt) -> out += MdBlock.Image(url, alt) }
                }
                val clean = sanitize(t.replace(mdImageRegex, "").replace(htmlImgRegex, ""))
                    .replace("[]()", "").trim()
                if (clean.isNotBlank()) {
                    if (para.isNotEmpty()) para.append(' ')
                    para.append(clean)
                }
            }
        }
        i++
    }
    flush()
    return out
}

private fun buildInline(raw: String, linkColor: Color, codeBg: Color): AnnotatedString =
    buildAnnotatedString { appendInline(sanitize(raw), linkColor, codeBg) }

/** Recursive, so links inside bold (and bold inside links) are both rendered. */
private fun AnnotatedString.Builder.appendInline(text: String, linkColor: Color, codeBg: Color) {
    var last = 0
    for (m in inlineRegex.findAll(text)) {
        append(decodeEntities(text.substring(last, m.range.first)))
        fun nested(style: SpanStyle, group: Int) =
            withStyle(style) { appendInline(m.groupValues[group], linkColor, codeBg) }
        when {
            m.groups[1] != null -> withLink(
                LinkAnnotation.Url(
                    m.groupValues[2],
                    TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                )
            ) { appendInline(m.groupValues[1], linkColor, codeBg) }
            m.groups[3] != null -> nested(SpanStyle(fontWeight = FontWeight.Bold), 3)
            m.groups[4] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                append(" ${m.groupValues[4]} ")
            }
            m.groups[5] != null -> nested(SpanStyle(fontStyle = FontStyle.Italic), 5)
            m.groups[6] != null -> nested(SpanStyle(textDecoration = TextDecoration.LineThrough), 6)
        }
        last = m.range.last + 1
    }
    append(decodeEntities(text.substring(last)))
}

/** Badges are SVGs, which this build can't draw, so they are skipped instead of showing as blank gaps. */
private fun shouldSkipImage(url: String): Boolean {
    val low = url.lowercase()
    return low.substringBefore('?').endsWith(".svg") || "shields.io" in low || "badgen" in low || "/badge" in low
}

private fun resolveImageUrl(src: String, rawBase: String?): String? {
    val s = src.trim()
    return when {
        s.startsWith("https://") -> s
        s.startsWith("http://") -> "https://" + s.removePrefix("http://")
        s.startsWith("//") -> "https:$s"
        s.startsWith("data:") || s.isEmpty() -> null
        rawBase == null -> null
        else -> rawBase + s.removePrefix("./").trimStart('/')
    }
}

/**
 * Lightweight Markdown renderer: headings, paragraphs, lists (with task boxes), quotes, code, tables, images.
 * [rawBase] (for example `https://raw.githubusercontent.com/owner/repo/main/`) resolves relative image paths.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier, rawBase: String? = null) {
    // Small documents are parsed at once; a long README is parsed off the UI thread so opening it never stalls a frame.
    val quick = remember(markdown) { if (markdown.length < 3_000) parseMarkdown(markdown) else null }
    val parsed by produceState<List<MdBlock>?>(quick, markdown) {
        value = quick ?: withContext(Dispatchers.Default) { parseMarkdown(markdown) }
    }
    val blocks = parsed ?: emptyList()
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val parent = LocalUriHandler.current
    val handler = remember(parent, rawBase) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val page = rawBase?.replace("raw.githubusercontent.com", "github.com")
                    ?.replaceFirst(Regex("(github\\.com/[^/]+/[^/]+/)"), "$1blob/")
                val target = when {
                    Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(uri) -> uri
                    page == null -> return
                    uri.startsWith("#") -> "${page}README.md$uri"
                    else -> page + uri.removePrefix("./").removePrefix("/")
                }
                runCatching { parent.openUri(target) }
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides handler) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Column {
                    Text(
                        buildInline(block.text, linkColor, codeBg),
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            3 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp),
                    )
                    if (block.level <= 2) {
                        HorizontalDivider(
                            Modifier.padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
                is MdBlock.Paragraph -> Text(
                    buildInline(block.text, linkColor, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                )
                is MdBlock.Bullet -> Row(Modifier.padding(start = (block.indent * 14).dp)) {
                    val marker = when (block.checked) {
                        true -> "☑"
                        false -> "☐"
                        null -> block.marker
                    }
                    Text(marker, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(24.dp))
                    Text(
                        buildInline(block.text, linkColor, codeBg),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    )
                    Text(
                        buildInline(block.text, linkColor, codeBg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                is MdBlock.Code -> CodeBlock(block.text, block.lang, codeBg)
                is MdBlock.Image -> {
                    val url = resolveImageUrl(block.url, rawBase)
                    if (url != null && !shouldSkipImage(url)) {
                        AsyncImage(
                            model = url,
                            contentDescription = block.alt.ifBlank { null },
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small),
                            contentScale = ContentScale.Inside,
                            alignment = Alignment.CenterStart,
                        )
                    }
                }
                is MdBlock.Table -> MdTable(block, linkColor, codeBg)
                MdBlock.Rule -> HorizontalDivider()
            }
        }
    }
    }
}

@Composable
private fun CodeBlock(text: String, lang: String, background: Color) {
    val context = LocalContext.current
    Surface(color = background, shape = MaterialTheme.shapes.medium) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    lang.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { copyText(context, "Code", text) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        painterResource(Ic.Copy), "Copy code", Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                softWrap = false,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun MdTable(table: MdBlock.Table, linkColor: Color, codeBg: Color) {
    val columns = table.header.size.coerceAtLeast(1)
    val widths = (0 until columns).map { c ->
        val longest = (listOf(table.header) + table.rows).maxOf { it.getOrNull(c)?.length ?: 0 }
        (longest * 8 + 24).coerceIn(72, 240).dp
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                table.header.forEachIndexed { c, cell ->
                    Text(
                        buildInline(cell, linkColor, codeBg),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(widths[c.coerceAtMost(columns - 1)]).padding(8.dp),
                    )
                }
            }
            table.rows.forEach { row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row {
                    for (c in 0 until columns) {
                        Text(
                            buildInline(row.getOrElse(c) { "" }, linkColor, codeBg),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.width(widths[c]).padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
