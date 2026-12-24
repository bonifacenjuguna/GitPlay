package com.aveonix.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import com.aveonix.app.Tab
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aveonix.app.AveonixViewModel
import com.aveonix.app.BuildConfig
import com.aveonix.app.R
import com.aveonix.app.data.ThemeMode
import com.aveonix.app.ui.icons.Glyphs
import com.aveonix.app.ui.theme.Accents
import com.aveonix.core.Trash
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A plain list whose rows slide in as the drawer opens. */
@Composable
fun DrawerContent(model: AveonixViewModel, progress: () -> Float, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var settings by rememberSaveable { mutableStateOf(false) }
    var about by rememberSaveable { mutableStateOf(false) }
    val trashBytes by produceState<Long?>(null, model.volumes, model.revision, model.trash) {
        value = withContext(Dispatchers.IO) {
            model.volumes.flatMap { Trash.list(File(it.path)) }
                .sumOf { item -> item.item.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        // Scrolls on its own, so the themes stay pinned to the bottom.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.app_name), Modifier.padding(8.dp), style = MaterialTheme.typography.titleLarge)
        model.volumes.firstOrNull()?.let { volume ->
            val total = remember(volume.path) { java.io.File(volume.path).totalSpace.coerceAtLeast(1L) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.primaryContainer)
                    .clickable { onClose(); model.select(Tab.STORAGE) }.padding(14.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyphs.Pie, null, tint = colors.primary)
                    Text(stringResource(R.string.storage_title), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                }
                Text(stringResource(R.string.free_only, Formatter.formatShortFileSize(context, volume.free)), style = MaterialTheme.typography.headlineSmall)
                LinearProgressIndicator({ 1f - volume.free.toFloat() / total }, Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Square(Glyphs.Trash, R.string.drawer_trash, Modifier.weight(1f)) { onClose(); model.openTrash() }
            Square(Glyphs.Tools, R.string.tab_tools, Modifier.weight(1f)) { onClose(); model.select(Tab.TOOLS) }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Square(Glyphs.Gear, R.string.settings, Modifier.weight(1f)) { settings = !settings }
            Square(Glyphs.Lock, R.string.about, Modifier.weight(1f)) { about = true }
        }
        AnimatedVisibility(settings) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Toggle(R.string.drawer_reduce_motion, model.reduceMotion) { model.chooseReduceMotion(it) }
                Toggle(R.string.show_hidden, model.showHidden) { model.chooseShowHidden(it) }
            }
        }
        }
        Dock(named = false, items = ThemeMode.entries.map { mode ->
            val (icon, label) = when (mode) {
                ThemeMode.LIGHT -> Glyphs.Sun to R.string.theme_light
                ThemeMode.DARK -> Glyphs.Moon to R.string.theme_dark
                ThemeMode.BLACK -> Glyphs.Amoled to R.string.theme_black
            }
            DockItem(icon, label, model.themeMode == mode) { model.chooseTheme(mode) }
        })
    }
    if (about) AlertDialog(
        onDismissRequest = { about = false },
        confirmButton = { TextButton({ about = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.about)) },
        text = { Text(stringResource(R.string.about_body)) },
    )
}

@Composable
private fun Item(icon: ImageVector, label: Int, detail: String?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 20.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Toggle(label: Int, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun Square(icon: ImageVector, label: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(84.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(12.dp),
        Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
