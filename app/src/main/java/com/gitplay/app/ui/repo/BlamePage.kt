@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gitplay.app.data.BlameRange
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.FileViewModel
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.GlassPage
import com.gitplay.app.ui.components.LocalBase
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.relativeTime

/** The file with, above each block of lines, who last changed it and when. Tap a heading to open the commit. */
@Composable
internal fun BlamePage(vm: FileViewModel, text: String, onDismiss: () -> Unit, onCommit: (String) -> Unit) {
    val result by produceState<Result<List<BlameRange>>?>(null) { value = vm.blame() }
    val lines = remember(text) { text.split('\n') }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(LocalBase.current)) {
            GlassPage {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = { BackTopBar("Blame", onBack = onDismiss, subtitle = vm.path) },
                ) { padding ->
                    val scheme = MaterialTheme.colorScheme
                    val r = result
                    when {
                        r == null -> CircularProgressIndicator(Modifier.padding(padding).padding(24.dp))
                        r.isFailure -> Text(r.exceptionOrNull()?.toUserMessage().orEmpty(), Modifier.padding(padding).padding(24.dp), color = scheme.error)
                        else -> LazyColumn(Modifier.padding(padding).fillMaxSize().navigationBarsPadding()) {
                            r.getOrThrow().forEach { range ->
                                item(key = "h${range.start}") {
                                    Column(
                                        Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh)
                                            .clickable { onCommit(range.sha) }
                                            .padding(horizontal = ScreenPadding, vertical = 6.dp),
                                    ) {
                                        Text(range.message, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        Text(
                                            "${range.author} · ${relativeTime(range.date)} · ${range.sha.take(7)}",
                                            style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                // Very large files arrive cut short, so only the lines we hold are drawn.
                                val last = minOf(range.end, lines.size)
                                items(maxOf(0, last - range.start + 1), key = { "l${range.start + it}" }) { i ->
                                    val number = range.start + i
                                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                                        Text(
                                            number.toString(), Modifier.width(48.dp).padding(start = 10.dp),
                                            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = scheme.onSurfaceVariant,
                                        )
                                        Text(
                                            lines[number - 1], Modifier.weight(1f).padding(end = 10.dp),
                                            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
