@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.code.CodeColors
import com.gitplay.app.ui.code.codeTextStyle
import com.gitplay.app.ui.components.ScreenPadding

/** Longest file that is searched as you type. Bigger files are already shown without colours, and are left alone here. */
private const val FIND_LIMIT = 2_000_000

/**
 * What the editor's extra tools are doing right now: whether the find bar is open and what it looks for, and the two
 * dialogs. One of these per editor screen; the file editor and the repository editor use the same one.
 */
@Stable
class EditorTools {
    var findOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var replacement by mutableStateOf("")
    var matchCase by mutableStateOf(false)
    var wholeWord by mutableStateOf(false)
    var showReplace by mutableStateOf(false)
    var current by mutableIntStateOf(0)

    /** Goes up each time the editor should scroll to the cursor even though it is not focused (a find jump, Go to line). */
    var reveal by mutableIntStateOf(0)
    var goToOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)

    /** True while the text area itself has the keyboard, so the symbol row never types into some other field. */
    var editorFocused by mutableStateOf(false)

    /** Opens the find bar. A short selection on a single line becomes the search text. */
    fun openFind(selected: String) {
        if (selected.isNotEmpty() && selected.length <= 100 && '\n' !in selected) query = selected
        findOpen = true
    }

    fun closeFind() { findOpen = false }
}

@Composable
fun rememberEditorTools(): EditorTools = remember { EditorTools() }

/** Every match of the current search, for highlighting and for the find bar. Empty when the bar is closed. */
@Composable
internal fun rememberFound(tools: EditorTools, text: String): List<IntRange> =
    remember(text, tools.findOpen, tools.query, tools.matchCase, tools.wholeWord) {
        if (!tools.findOpen || tools.query.isEmpty() || text.length > FIND_LIMIT) emptyList()
        else Assist.findAll(text, tools.query, tools.matchCase, tools.wholeWord)
    }

// ---------------------------------------------------------------- typing helpers

/** Types [symbol] at the cursor as the keyboard would, so pairing and skipping over closers apply. */
internal fun insertSymbol(value: TextFieldValue, symbol: String, settings: EditorSettings, extension: String): TextFieldValue {
    val start = minOf(value.selection.start, value.selection.end)
    val end = maxOf(value.selection.start, value.selection.end)
    val text = value.text
    val closer = when (symbol) { "(" -> ")"; "[" -> "]"; "{" -> "}"; "\"" -> "\""; "'" -> "'"; "`" -> "`"; else -> null }
    if (start != end && closer != null) {
        // With text selected, an opener wraps it.
        val wrapped = text.substring(0, start) + symbol + text.substring(start, end) + closer + text.substring(end)
        return TextFieldValue(wrapped, TextRange(start + 1, end + 1))
    }
    val raw = text.substring(0, start) + symbol + text.substring(end)
    val rawValue = TextFieldValue(raw, TextRange(start + symbol.length))
    if (symbol.length != 1 || start != end) return rawValue
    val fixed = Assist.adjust(Typed(text, start), Typed(raw, start + 1), settings, extension) ?: return rawValue
    return TextFieldValue(fixed.text, TextRange(fixed.start, fixed.end))
}

private fun moveCaret(value: TextFieldValue, by: Int): TextFieldValue {
    val from = if (by < 0) minOf(value.selection.start, value.selection.end) else maxOf(value.selection.start, value.selection.end)
    val to = if (value.selection.collapsed) from + by else from
    return value.copy(selection = TextRange(to.coerceIn(0, value.text.length)))
}

// ---------------------------------------------------------------- symbol row

private val SYMBOLS = listOf(
    "{", "}", "(", ")", "[", "]", "<", ">", "\"", "'", "`", ";", ":", "=", "+", "-", "*", "/", "\\", "|", "&", "!", "?", "#", "$", "_", "~", "%", "@", ",", ".",
)

/** The keys a phone keyboard hides: Tab, arrows and the brackets. Sits right above the keyboard while the text area is focused. */
@Composable
internal fun SymbolRow(
    tools: EditorTools,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    settings: EditorSettings,
    extension: String,
    colors: CodeColors,
) {
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!keyboardUp || !tools.editorFocused) return
    Row(
        Modifier.fillMaxWidth().background(colors.chrome).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Key("⇥", colors, wide = true) {
            val r = Assist.indent(Typed(value.text, value.selection.start, value.selection.end), settings)
            onValueChange(TextFieldValue(r.text, TextRange(r.start, r.end)))
        }
        Key("⇤", colors, wide = true) {
            val r = Assist.outdent(Typed(value.text, value.selection.start, value.selection.end), settings)
            onValueChange(TextFieldValue(r.text, TextRange(r.start, r.end)))
        }
        fun apply(t: Typed) = onValueChange(TextFieldValue(t.text, TextRange(t.start, t.end)))
        fun now() = Typed(value.text, value.selection.start, value.selection.end)
        Key("←", colors, wide = true) { onValueChange(moveCaret(value, -1)) }
        Key("→", colors, wide = true) { onValueChange(moveCaret(value, +1)) }
        Key("↑", colors, wide = true) { apply(CaretMoves.vertical(now(), -1)) }
        Key("↓", colors, wide = true) { apply(CaretMoves.vertical(now(), +1)) }
        Key("↵↑", colors, wide = true) { apply(CaretMoves.blankLine(now(), above = true)) }
        Key("↵↓", colors, wide = true) { apply(CaretMoves.blankLine(now(), above = false)) }
        Key("⇤|", colors, wide = true) { apply(CaretMoves.lineEdge(now(), end = false)) }
        Key("|⇥", colors, wide = true) { apply(CaretMoves.lineEdge(now(), end = true)) }
        for (s in SYMBOLS) Key(s, colors) { onValueChange(insertSymbol(value, s, settings, extension)) }
    }
}

@Composable
private fun Key(label: String, colors: CodeColors, wide: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 38.dp)
            .widthIn(min = if (wide) 46.dp else 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = colors.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
    }
}

// ---------------------------------------------------------------- find and replace

/** The find bar under the top bar: search, step through matches, and replace one or all. */
@Composable
internal fun FindPanel(
    tools: EditorTools,
    found: List<IntRange>,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    colors: CodeColors,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        focus.requestFocus()
        keyboard?.show()
    }

    fun select(index: Int) {
        if (found.isEmpty()) return
        val i = ((index % found.size) + found.size) % found.size
        tools.current = i
        val r = found[i]
        onValueChange(value.copy(selection = TextRange(r.first, r.last + 1)))
        tools.reveal++
    }

    // A new search jumps to the first match at or after the cursor.
    LaunchedEffect(tools.query, tools.matchCase, tools.wholeWord) {
        if (found.isEmpty()) { tools.current = 0; return@LaunchedEffect }
        val at = found.indexOfFirst { it.first >= minOf(value.selection.start, value.selection.end) }.let { if (it < 0) 0 else it }
        select(at)
    }
    // Replacing shrinks the list, so the stored position can point past the end.
    val position = if (found.isEmpty()) 0 else tools.current.coerceIn(0, found.lastIndex)

    val textStyle = codeTextStyle(14f, colors.text)
    Column(Modifier.fillMaxWidth().background(colors.chrome).padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            FieldBox(Modifier.weight(1f)) {
                BasicTextField(
                    value = tools.query,
                    onValueChange = { tools.query = it },
                    singleLine = true,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(colors.cursor),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSearch = { select(position + 1) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (tools.query.isEmpty()) Text("Find", style = textStyle.copy(color = colors.muted))
                            inner()
                        }
                    },
                )
            }
            Text(
                when {
                    tools.query.isEmpty() -> ""
                    found.isEmpty() -> "None"
                    else -> "${position + 1}/${found.size}${if (found.size >= 5000) "+" else ""}"
                },
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.widthIn(min = 44.dp).padding(horizontal = 4.dp),
            )
            IconButton(onClick = { select(position - 1) }, enabled = found.isNotEmpty(), modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, "Previous match", tint = colors.text)
            }
            IconButton(onClick = { select(position + 1) }, enabled = found.isNotEmpty(), modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, "Next match", tint = colors.text)
            }
            IconButton(onClick = { tools.closeFind() }, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.Close, "Close find", tint = colors.text)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = tools.matchCase, onClick = { tools.matchCase = !tools.matchCase }, label = { Text("Aa") })
            FilterChip(selected = tools.wholeWord, onClick = { tools.wholeWord = !tools.wholeWord }, label = { Text("Whole word") })
            FilterChip(selected = tools.showReplace, onClick = { tools.showReplace = !tools.showReplace }, label = { Text("Replace") })
        }
        if (tools.showReplace) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldBox(Modifier.weight(1f)) {
                    BasicTextField(
                        value = tools.replacement,
                        onValueChange = { tools.replacement = it },
                        singleLine = true,
                        textStyle = textStyle,
                        cursorBrush = SolidColor(colors.cursor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (tools.replacement.isEmpty()) Text("Replace with", style = textStyle.copy(color = colors.muted))
                                inner()
                            }
                        },
                    )
                }
                TextButton(
                    enabled = found.isNotEmpty(),
                    onClick = {
                        val r = found.getOrNull(position) ?: return@TextButton
                        val text = Assist.replace(value.text, listOf(r), tools.replacement)
                        val caret = r.first + tools.replacement.length
                        onValueChange(TextFieldValue(text, TextRange(caret)))
                        // Step on to the next match after the replacement, if there is one.
                        val rest = Assist.findAll(text, tools.query, tools.matchCase, tools.wholeWord)
                        val next = rest.indexOfFirst { it.first >= caret }.let { if (it < 0) 0 else it }
                        if (rest.isNotEmpty()) {
                            tools.current = next
                            val n = rest[next]
                            onValueChange(TextFieldValue(text, TextRange(n.first, n.last + 1)))
                            tools.reveal++
                        }
                    },
                ) { Text("Replace") }
                TextButton(
                    enabled = found.isNotEmpty(),
                    onClick = {
                        val text = Assist.replace(value.text, found, tools.replacement)
                        onValueChange(TextFieldValue(text, TextRange(found.first().first + tools.replacement.length)))
                    },
                ) { Text("All") }
            }
        }
    }
}

@Composable
private fun FieldBox(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

// ---------------------------------------------------------------- dialogs

/** Go to line, and the editor settings sheet. Put once on each editor screen. */
@Composable
internal fun EditorToolDialogs(
    tools: EditorTools,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    settings: EditorSettings,
    onSettings: (EditorSettings) -> Unit,
    fontSize: Float,
    onFontSize: (Float) -> Unit,
) {
    if (tools.goToOpen) {
        val total = remember(value.text) { value.text.count { it == '\n' } + 1 }
        var input by remember { mutableStateOf("") }
        val line = input.toIntOrNull()
        val go = {
            if (line != null && line >= 1) {
                tools.goToOpen = false
                val at = Assist.lineStart(value.text, line)
                onValueChange(value.copy(selection = TextRange(at)))
                tools.reveal++
            }
        }
        AlertDialog(
            onDismissRequest = { tools.goToOpen = false },
            title = { Text("Go to line") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { v -> input = v.filter { it.isDigit() }.take(7) },
                    singleLine = true,
                    label = { Text("Line number (1 to $total)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { go() }),
                    modifier = Modifier.focusRequesterOnShow(),
                )
            },
            confirmButton = { TextButton(onClick = { go() }, enabled = line != null && line >= 1) { Text("Go") } },
            dismissButton = { TextButton(onClick = { tools.goToOpen = false }) { Text("Cancel") } },
        )
    }
    if (tools.settingsOpen) {
        ModalBottomSheet(
            onDismissRequest = { tools.settingsOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = ScreenPadding, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Editor settings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                SettingRow("Autosave", "Files on this phone are saved as you type. Repository files keep a private draft until you commit.", settings.autoSave) { onSettings(settings.copy(autoSave = it)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Code font size", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { onFontSize(fontSize - 1f) }) { Text("A−") }
                    Text("${fontSize.toInt()}", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { onFontSize(fontSize + 1f) }) { Text("A+") }
                }
                Text("Tab width", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    for (w in listOf(2, 4, 8)) {
                        FilterChip(selected = settings.tabWidth == w, onClick = { onSettings(settings.copy(tabWidth = w)) }, label = { Text("$w spaces") })
                    }
                }
                SettingRow("Indent with tabs", "Tab inserts a tab character instead of spaces.", settings.useTabs) { onSettings(settings.copy(useTabs = it)) }
                SettingRow("Auto-indent", "A new line starts at the same indent, and one deeper after { [ ( or a Python and YAML colon.", settings.autoIndent) { onSettings(settings.copy(autoIndent = it)) }
                SettingRow("Pair brackets and quotes", "Typing ( adds ), and typing the closer steps over it.", settings.autoPair) { onSettings(settings.copy(autoPair = it)) }
                SettingRow("Highlight current line", "A soft band behind the line you are on.", settings.highlightLine) { onSettings(settings.copy(highlightLine = it)) }
            }
        }
    }
}

@Composable
private fun Modifier.focusRequesterOnShow(): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(200)
        focus.requestFocus()
    }
    return this.focusRequester(focus)
}

@Composable
private fun SettingRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
