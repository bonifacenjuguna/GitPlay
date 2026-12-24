@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.GlassPage
import com.gitplay.app.ui.components.LocalBase
import com.gitplay.app.ui.components.ScreenPadding

private const val LICENSE_LIMIT = 200_000

/** A full page to type, paste or upload your own license. */
@Composable
internal fun CustomLicensePage(initial: String, note: String, confirmLabel: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(initial) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(LICENSE_LIMIT)
                    var used = 0
                    while (used < buffer.size) {
                        val n = reader.read(buffer, used, buffer.size - used)
                        if (n < 0) break
                        used += n
                    }
                    String(buffer, 0, used)
                }
            }.getOrNull()?.let { text = it }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(LocalBase.current)) {
            GlassPage {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        BackTopBar("Custom license", onBack = onDismiss, actions = {
                            TextButton(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text(confirmLabel) }
                        })
                    },
                ) { padding ->
                    Column(
                        Modifier.padding(padding).fillMaxSize().navigationBarsPadding().imePadding().padding(horizontal = ScreenPadding, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Upload from phone") }
                        OutlinedTextField(text, { text = it }, label = { Text("License text") }, modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
}
