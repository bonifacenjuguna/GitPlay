package com.aveonix.app.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aveonix.app.AveonixViewModel
import com.aveonix.app.Category
import com.aveonix.app.R
import java.io.File

@Composable
fun StorageScreen(model: AveonixViewModel, onMenu: () -> Unit) {
    LaunchedEffect(model.volumes, model.revision) { model.countCategories() }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    @Composable
    fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surfaceContainerLow).padding(16.dp),
        Arrangement.spacedBy(10.dp), content = content,
    )
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(stringResource(R.string.storage_title), onMenu)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
            model.volumes.forEach { volume ->
                val total = File(volume.path).totalSpace.coerceAtLeast(1L)
                Panel {
                    Text(stringResource(R.string.free_only, size(volume.free)), style = MaterialTheme.typography.headlineMedium)
                    LinearProgressIndicator({ 1f - volume.free.toFloat() / total }, Modifier.fillMaxWidth().height(10.dp))
                    TextButton({ model.select(com.aveonix.app.Tab.BROWSE); model.browse(volume.path) }) { Text(stringResource(R.string.tab_browse)) }
                }
            }
            Panel {
                val most = model.sizes.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                Category.entries.filter { it != Category.DOWNLOADS }.sortedByDescending { model.sizes[it] ?: 0L }.forEach {
                    val bytes = model.sizes[it] ?: 0L
                    Column(Modifier.clickable { model.openCategory(it) }) {
                        Row { Text(stringResource(it.title), Modifier.weight(1f)); Text(size(bytes)) }
                        LinearProgressIndicator({ bytes.toFloat() / most }, Modifier.fillMaxWidth())
                    }
                }
            }
            listOf(R.string.duplicates, R.string.clean_up).forEach {
                Panel {
                    Text(stringResource(it), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.soon), color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
