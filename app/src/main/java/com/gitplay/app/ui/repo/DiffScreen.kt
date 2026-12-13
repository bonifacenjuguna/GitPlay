@file:OptIn(ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.DiffHandoff
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.code.rememberCodeColors
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.DiffBody
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.ui.theme.StatusColors

/**
 * Every changed file of a commit or pull request, one at a time and full screen: previous and next buttons, a list of all the
 * files, and the diff with pinned line numbers. The font size follows the code font size in Settings.
 */
@Composable
fun DiffScreen(prefs: UserPrefs, actions: Actions) {
    val session = remember { DiffHandoff.session }
    if (session == null || session.files.isEmpty()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { BackTopBar(title = "Changes", onBack = actions.back) },
        ) { padding ->
            MessageState(painterResource(Ic.File), "Nothing to show", "Open the changes again from the commit or pull request.", Modifier.padding(padding))
        }
        return
    }
    val fontSize by prefs.codeFontSize.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var index by rememberSaveable { mutableIntStateOf(session.start.coerceIn(0, session.files.lastIndex)) }
    var list by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val file = session.files[index]
    val code = rememberCodeColors()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackTopBar(
                title = file.filename.substringAfterLast('/'),
                subtitle = "${index + 1} of ${session.files.size} · ${session.subtitle}",
                onBack = actions.back,
                actions = {
                    IconButton(onClick = { list = true }, modifier = Modifier.size(42.dp)) { Icon(painterResource(Ic.File), "All files", Modifier.size(22.dp)) }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Copy file path") }, onClick = { menu = false; copyText(context, "File path", file.filename) })
                            if (!file.patch.isNullOrEmpty()) {
                                DropdownMenuItem(text = { Text("Copy changes") }, onClick = { menu = false; copyText(context, "Diff", file.patch.orEmpty()) })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(code.chrome).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { index-- }, enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, "Previous file") }
                IconButton(onClick = { index++ }, enabled = index < session.files.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "Next file") }
                Text(
                    session.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = code.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                if (file.additions > 0) Text("+${file.additions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Open, fontWeight = FontWeight.SemiBold)
                if (file.deletions > 0) Text("  −${file.deletions}", style = MaterialTheme.typography.labelLarge, color = StatusColors.Closed, fontWeight = FontWeight.SemiBold)
                Box(Modifier.size(8.dp))
            }
        },
    ) { padding ->
        val scroll = rememberScrollState()
        // A new file starts at the top.
        androidx.compose.runtime.LaunchedEffect(index) { scroll.scrollTo(0) }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(scroll)) {
            file.previousFilename?.let {
                Text(
                    "Renamed from $it",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFont,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp),
                )
            }
            DiffBody(file.patch, file.filename, fontSize = fontSize, initialLines = 2000)
        }
    }

    if (list) {
        ModalBottomSheet(onDismissRequest = { list = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Text("Changed files", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp))
            LazyColumn(Modifier.navigationBarsPadding()) {
                items(session.files.size) { i ->
                    val f = session.files[i]
                    FileRow(f, selected = i == index, onClick = { index = i; list = false })
                }
            }
        }
    }
}

@Composable
private fun FileRow(f: GhFileChange, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = ScreenPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FileTypeIcon(f.filename, isDir = false, size = 24.dp)
        Column(Modifier.weight(1f)) {
            Text(f.filename.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val folder = f.filename.substringBeforeLast('/', "")
            if (folder.isNotEmpty()) {
                Text(folder, style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val color = when (f.status) {
            "added" -> StatusColors.Open
            "removed" -> StatusColors.Closed
            "renamed", "copied" -> StatusColors.Merged
            else -> Color(0xFF1B6BFF)
        }
        Box(Modifier.size(18.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Text(
                when (f.status) { "added" -> "A"; "removed" -> "D"; "renamed" -> "R"; "copied" -> "C"; else -> "M" },
                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            )
        }
        if (f.additions > 0) Text("+${f.additions}", style = MaterialTheme.typography.labelMedium, color = StatusColors.Open)
        if (f.deletions > 0) Text("−${f.deletions}", style = MaterialTheme.typography.labelMedium, color = StatusColors.Closed)
    }
}
