package com.gitplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val marker: String, val indent: Int, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data object Rule : MdBlock
}

private val headingRegex = Regex("""^(#{1,6})\s+(.*?)\s*#*$""")
private val ruleRegex = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val bulletRegex = Regex("""^(\s*)([-*+]|\d+[.)])\s+(.*)$""")
private val imageRegex = Regex("""!\[[^\]]*]\([^)]*\)""")
private val emptyLinkRegex = Regex("""\[\s*]\([^)]*\)""")
private val tagRegex = Regex("""<[^>]+>""")
private val inlineRegex = Regex("""\[([^\]]+)]\(([^)\s]+)[^)]*\)|\*\*([^*]+)\*\*|`([^`]+)`|(?<![*\w])\*([^*\n]+)\*(?!\w)""")

private fun sanitize(s: String): String =
    s.replace(imageRegex, "").replace(emptyLinkRegex, "").replace(tagRegex, "").trim()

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
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```") && !lines[i].trim().startsWith("~~~")) {
                    code.appendLine(lines[i])
                    i++
                }
                out += MdBlock.Code(code.toString().trimEnd())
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
            bulletRegex.matches(line) -> {
                flush()
                val m = bulletRegex.matchEntire(line)!!
                val marker = m.groupValues[2].let { if (it[0].isDigit()) it else "•" }
                out += MdBlock.Bullet(marker, m.groupValues[1].length / 2, m.groupValues[3])
            }
            t.startsWith(">") -> {
                flush()
                out += MdBlock.Quote(t.trimStart('>', ' '))
            }
            t.startsWith("|") -> {
                flush()
                val table = StringBuilder()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    table.appendLine(lines[i].trim())
                    i++
                }
                i--
                out += MdBlock.Code(table.toString().trimEnd())
            }
            else -> {
                val clean = sanitize(t)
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

private fun buildInline(raw: String, linkColor: Color, codeBg: Color): AnnotatedString {
    val text = sanitize(raw)
    return buildAnnotatedString {
        var last = 0
        for (m in inlineRegex.findAll(text)) {
            append(text.substring(last, m.range.first))
            when {
                m.groups[1] != null -> {
                    val label = m.groupValues[1]
                    val url = m.groupValues[2]
                    if (url.startsWith("http")) {
                        withLink(
                            LinkAnnotation.Url(
                                url,
                                TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            )
                        ) { append(label) }
                    } else append(label)
                }
                m.groups[3] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[3]) }
                m.groups[4] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                    append(" ${m.groupValues[4]} ")
                }
                m.groups[5] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[5]) }
            }
            last = m.range.last + 1
        }
        append(text.substring(last))
    }
}

@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    buildInline(block.text, linkColor, codeBg),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                )
                is MdBlock.Paragraph -> Text(
                    buildInline(block.text, linkColor, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                )
                is MdBlock.Bullet -> Row(Modifier.padding(start = (block.indent * 12).dp)) {
                    Text(block.marker, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(24.dp))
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
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    Text(
                        buildInline(block.text, linkColor, codeBg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                is MdBlock.Code -> Surface(color = codeBg, shape = MaterialTheme.shapes.medium) {
                    Text(
                        block.text,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        softWrap = false,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
                MdBlock.Rule -> HorizontalDivider()
            }
        }
    }
}
