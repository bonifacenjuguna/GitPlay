package com.aveonix.app.ui.actions

import com.aveonix.app.ui.shell.Dock
import com.aveonix.app.ui.shell.DockItem
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aveonix.app.AveonixViewModel
import com.aveonix.app.R
import com.aveonix.app.data.openWithAnotherApp
import com.aveonix.app.data.shareFiles
import com.aveonix.app.ui.icons.Glyphs
import com.aveonix.app.ui.screens.Thumb
import com.aveonix.app.ui.theme.Motion
import com.aveonix.core.FileEntry
import com.aveonix.core.FileKind
import java.io.File
import java.text.DateFormat
import java.util.Date

private enum class Order(val label: Int) {
    NEWEST(R.string.sort_newest), OLDEST(R.string.sort_oldest), LARGEST(R.string.sort_largest), NAME(R.string.sort_name)
}

/** Folder tabs, date sections, list or zoomable grid, and actions on a selection. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CollectionPage(model: AveonixViewModel) {
    var last by remember { mutableStateOf<Pair<Int, List<FileEntry>>?>(null) }
    model.collection?.let { last = it }
    fun leave() {
        model.clearSelection()
        model.collection = null
    }
    BackHandler(enabled = model.collection != null) {
        if (model.selection.isNotEmpty()) model.clearSelection() else leave()
    }
    AnimatedVisibility(
        model.collection != null,
        enter = scaleIn(Motion.smooth(), 0.85f, TransformOrigin(0.5f, 0.7f)) + fadeIn(Motion.quick()),
        exit = scaleOut(Motion.quick(), 0.9f) + fadeOut(Motion.quick()),
    ) {
        val (title, all) = last ?: return@AnimatedVisibility
        val context = LocalContext.current
        var query by remember(title) { mutableStateOf("") }
        var searching by remember(title) { mutableStateOf(title == R.string.find) }
        var folder by remember(title) { mutableStateOf<String?>(null) }
        var order by remember(title) { mutableStateOf(Order.NEWEST) }
        var columns by remember(title) { mutableIntStateOf(3) }
        var grid by remember(title) { mutableStateOf<Boolean?>(null) }
        var menu by remember { mutableStateOf(false) }

        // Deleted files drop out as soon as the storage changes.
        val present = remember(all, model.revision) { all.filter { File(it.path).exists() } }
        val folders = remember(present) {
            present.groupingBy { File(it.path).parent.orEmpty() }.eachCount().entries.sortedByDescending { it.value }
        }
        val entries = remember(present, folder, query, order) {
            val kept = present.filter {
                (folder == null || File(it.path).parent == folder) && it.name.contains(query.trim(), ignoreCase = true)
            }
            when (order) {
                Order.NEWEST -> kept.sortedByDescending { it.modified }
                Order.OLDEST -> kept.sortedBy { it.modified }
                Order.LARGEST -> kept.sortedByDescending { it.size }
                Order.NAME -> kept.sortedBy { it.name.lowercase() }
            }
        }
        val today = stringResource(R.string.today)
        val yesterday = stringResource(R.string.yesterday)
        val sections = remember(entries, order) {
            if (order == Order.LARGEST || order == Order.NAME) {
                listOf("" to entries)
            } else {
                val format = DateFormat.getDateInstance(DateFormat.LONG)
                entries.groupBy {
                    when {
                        DateUtils.isToday(it.modified) -> today
                        DateUtils.isToday(it.modified + DateUtils.DAY_IN_MILLIS) -> yesterday
                        else -> format.format(Date(it.modified))
                    }
                }.toList()
            }
        }
        val visual = present.isNotEmpty() && present.all { it.kind == FileKind.IMAGE || it.kind == FileKind.VIDEO }
        val tiles = grid ?: visual
        val songs = entries.filter { it.kind == FileKind.AUDIO }
        val selecting = model.selection.isNotEmpty()

        fun open(entry: FileEntry) {
            when {
                selecting -> model.toggle(entry.path)
                entry.isFolder -> model.volumes.firstOrNull { entry.path.startsWith(it.path) }?.let {
                    leave()
                    model.browse(it.path, entry.path)
                }
                entry.kind == FileKind.AUDIO -> model.player.play(songs, songs.indexOf(entry))
                entry.kind == FileKind.IMAGE || entry.kind == FileKind.VIDEO -> {
                    val same = entries.filter { it.kind == entry.kind }
                    model.preview = same to same.indexOf(entry)
                }
                !openWithAnotherApp(context, entry) -> model.show(R.string.no_app_for_file)
            }
        }

        // The Surface also stops touches reaching the screen underneath.
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding()) {
                Text(
                    if (selecting) pluralStringResource(R.plurals.selected_count, model.selection.size, model.selection.size) else stringResource(title),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge,
                )
                AnimatedVisibility(searching) {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), singleLine = true,
                        shape = RoundedCornerShape(16.dp), placeholder = { Text(stringResource(R.string.search_hint)) },
                    )
                }
                // Albums as small prints.
                if (folders.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(listOf<String?>(null) + folders.map { it.key }) { path ->
                        Column(Modifier.width(60.dp).clickable { folder = path }, horizontalAlignment = Alignment.CenterHorizontally) {
                            present.firstOrNull { path == null || File(it.path).parent == path }?.let {
                                Thumb(it, Modifier.size(52.dp).border(if (folder == path) 3.dp else 0.dp, if (folder == path) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp)).padding(3.dp).clip(RoundedCornerShape(8.dp)))
                            }
                            Text(path?.let { File(it).name } ?: stringResource(R.string.all), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (songs.isNotEmpty() && !selecting) Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.player.play(songs, 0) }) { Text(stringResource(R.string.play_all)) }
                    OutlinedButton({ model.player.play(songs.shuffled(), 0) }) { Text(stringResource(R.string.shuffle)) }
                }
                if (model.pageLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (entries.isEmpty()) Text(stringResource(R.string.nothing_yet), Modifier.padding(16.dp))

                LazyVerticalGrid(
                    GridCells.Fixed(if (tiles) columns else 1),
                    // Pinch to change how many tiles fit across.
                    modifier = Modifier.weight(1f).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var zoom = 1f
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.size > 1) {
                                    zoom *= event.calculateZoom()
                                    if (zoom > 1.25f || zoom < 0.8f) {
                                        columns = (columns + if (zoom > 1f) -1 else 1).coerceIn(2, 5)
                                        zoom = 1f
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sections.forEach { (heading, files) ->
                        if (heading.isNotEmpty()) item(key = "h:$heading", span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.animateItem().padding(start = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                IconButton({
                                    val missing = files.filter { it.path !in model.selection }
                                    (if (missing.isEmpty()) files else missing).forEach { model.toggle(it.path) }
                                }) { Icon(Glyphs.SelectAll, stringResource(R.string.select_day)) }
                            }
                        }
                        items(files, key = { it.path }) { entry ->
                            val selected = entry.path in model.selection
                            val size = Formatter.formatShortFileSize(context, entry.size)
                            val press = Modifier.animateItem().combinedClickable(
                                onClick = { open(entry) }, onLongClick = { model.toggle(entry.path) },
                            )
                            if (tiles) {
                                Box(press.aspectRatio(1f).clip(RoundedCornerShape(if (selected) 32.dp else 14.dp))) {
                                    Thumb(entry, Modifier.fillMaxSize())
                                    Text(
                                        size,
                                        Modifier.align(Alignment.TopEnd).padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        color = Color.White, style = MaterialTheme.typography.labelSmall,
                                    )
                                    if (selected) Box(
                                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Glyphs.Check, null, tint = MaterialTheme.colorScheme.onPrimary) }
                                }
                            } else {
                                Row(
                                    press.clip(RoundedCornerShape(24.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Thumb(entry, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                        Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                        Text(
                                            "$size, ${DateUtils.getRelativeTimeSpanString(entry.modified)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (selected) {
                                        Icon(Glyphs.Check, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
                                    } else {
                                        IconButton({ model.details = entry.path }) { Icon(Glyphs.More, stringResource(R.string.info)) }
                                    }
                                }
                            }
                        }
                    }
                }
                Box(Modifier.navigationBarsPadding()) {
                    Dock(if (selecting) listOf(
                        DockItem(Glyphs.Close, R.string.back, click = model::clearSelection),
                        DockItem(Glyphs.Share, R.string.share) { if (!shareFiles(context, model.selection.toList())) model.show(R.string.problem_failed) },
                        DockItem(Glyphs.Trash, R.string.action_delete, click = model::askDelete),
                    ) else listOf(
                        DockItem(Glyphs.Back, R.string.back) { leave() },
                        DockItem(Glyphs.Sort, order.label, true) { menu = true },
                        DockItem(if (tiles) Glyphs.Rows else Glyphs.Grid, if (tiles) R.string.view_list else R.string.view_grid) { grid = !tiles },
                        DockItem(Glyphs.Search, R.string.find) { searching = !searching; query = "" },
                        DockItem(Glyphs.SelectAll, R.string.select_day) { entries.forEach { if (it.path !in model.selection) model.toggle(it.path) } },
                    ))
                    DropdownMenu(menu, { menu = false }) {
                        Order.entries.forEach { DropdownMenuItem({ Text(stringResource(it.label)) }, { order = it; menu = false }) }
                    }
                }
            }
        }
    }
}
