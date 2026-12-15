package com.gitplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/** Puts [before] and [after] around the selection, or around [hint] when nothing is selected, and keeps that text selected. */
internal fun TextFieldValue.wrapped(before: String, after: String = before, hint: String = ""): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val inner = text.substring(start, end).ifEmpty { hint }
    val out = text.substring(0, start) + before + inner + after + text.substring(end)
    return copy(text = out, selection = TextRange(start + before.length, start + before.length + inner.length))
}

/** A Markdown link around the selection, with the address part selected so it can be typed or pasted straight away. */
internal fun TextFieldValue.linked(): TextFieldValue {
    val start = selection.min
    val label = text.substring(start, selection.max).ifEmpty { "link text" }
    val address = "https://"
    val out = text.substring(0, start) + "[" + label + "](" + address + ")" + text.substring(selection.max)
    val from = start + label.length + 3
    return copy(text = out, selection = TextRange(from, from + address.length))
}

/**
 * Starts every selected line with [prefix]; when they all have it already it is taken off again. With [numbered] the
 * lines are counted 1., 2., 3. instead.
 */
internal fun TextFieldValue.prefixed(prefix: String, numbered: Boolean = false): TextFieldValue {
    val from = text.lastIndexOf('\n', selection.min - 1) + 1
    val stop = text.indexOf('\n', selection.max)
    val to = if (stop < 0) text.length else stop
    val lines = text.substring(from, to).split('\n')
    val allHave = !numbered && lines.all { it.startsWith(prefix) }
    val block = lines.mapIndexed { i, line ->
        when {
            numbered -> "${i + 1}. $line"
            allHave -> line.removePrefix(prefix)
            else -> prefix + line
        }
    }.joinToString("\n")
    return copy(text = text.substring(0, from) + block + text.substring(to), selection = TextRange(from, from + block.length))
}

/**
 * Formatting keys for a comment box, in the same soft capsules as the rest of the app. Keys never take the keyboard's
 * focus, so the comment box stays in use while they are tapped.
 */
@Composable
fun MarkdownBar(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FormatKey("B", "Bold", FontWeight.Bold) { onChange(value.wrapped("**", hint = "bold")) }
        FormatKey("I", "Italic", style = FontStyle.Italic) { onChange(value.wrapped("_", hint = "italic")) }
        FormatKey("Code", "Inline code", mono = true) { onChange(value.wrapped("`", hint = "code")) }
        FormatKey("Block", "Code block", mono = true) { onChange(value.wrapped("```\n", "\n```", "code")) }
        FormatKey("Link", "Link") { onChange(value.linked()) }
        FormatKey("List", "Bulleted list") { onChange(value.prefixed("- ")) }
        FormatKey("1.", "Numbered list") { onChange(value.prefixed("", numbered = true)) }
        FormatKey("Quote", "Quote") { onChange(value.prefixed("> ")) }
        FormatKey("Task", "Task list") { onChange(value.prefixed("- [ ] ")) }
    }
}

@Composable
private fun FormatKey(
    label: String,
    description: String,
    weight: FontWeight? = null,
    style: FontStyle? = null,
    mono: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 36.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .focusProperties { canFocus = false }
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge, fontWeight = weight, fontStyle = style,
            fontFamily = if (mono) FontFamily.Monospace else null,
        )
    }
}
