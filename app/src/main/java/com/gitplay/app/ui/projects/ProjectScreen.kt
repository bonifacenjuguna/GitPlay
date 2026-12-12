@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.projects

import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gitplay.app.data.BoardSort
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.data.arrangeCards
import com.gitplay.app.ui.components.SelectMark
import com.gitplay.app.ui.components.Selection
import com.gitplay.app.ui.components.SelectionTopBar
import com.gitplay.app.ui.components.rememberSelection
import com.gitplay.app.ui.components.shareText
import com.gitplay.app.ui.settings.ChoiceBlock
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.ItemKind
import com.gitplay.app.data.ProjectDetail
import com.gitplay.app.data.ProjectField
import com.gitplay.app.data.ProjectItem
import com.gitplay.app.data.ProjectOption
import com.gitplay.app.ui.Actions
import com.gitplay.app.ui.BoardColumn
import com.gitplay.app.ui.ProjectViewModel
import com.gitplay.app.ui.boardColumns
import com.gitplay.app.ui.components.Avatar
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.ErrorState
import com.gitplay.app.ui.components.GitPullToRefresh
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.LabelChip
import com.gitplay.app.ui.components.MessageState
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.SkeletonList
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.plural
import com.gitplay.app.ui.components.rememberAmbient
import com.gitplay.app.ui.groupField
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

/** One project as a board (swipe between columns) or a plain list. Cards open their issue or pull request; ⋮ moves them. */
@Composable
fun ProjectScreen(vm: ProjectViewModel, prefs: UserPrefs, actions: Actions) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val groupId by vm.groupId.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val uriHandler = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    val asList by prefs.boardAsList.collectAsStateWithLifecycle()
    val cardSort by prefs.boardSort.collectAsStateWithLifecycle()
    val hideEmpty by prefs.boardHideEmpty.collectAsStateWithLifecycle()
    val hideDone by prefs.boardHideDone.collectAsStateWithLifecycle()
    val board = !asList
    val context = LocalContext.current
    val selection = rememberSelection()
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    var removingMany by remember { mutableStateOf(emptyList<String>()) }
    var page by rememberSaveable { mutableStateOf(0) }
    var groupMenu by remember { mutableStateOf(false) }
    var sheetItem by remember { mutableStateOf<ProjectItem?>(null) }
    var addingCard by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<ProjectItem?>(null) }
    // The column on screen, so "Add a card" starts in the column you are looking at.
    var focusOption by remember { mutableStateOf<ProjectOption?>(null) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val detail = ui.detail
    val field = detail?.groupField(groupId)
    val columns = remember(detail, field, query, cardSort, hideDone, hideEmpty) {
        if (detail == null) emptyList()
        else {
            val all = boardColumns(detail.copy(items = arrangeCards(detail.items, cardSort, hideDone)), field, query)
            if (hideEmpty) all.filter { it.items.isNotEmpty() }.ifEmpty { all.take(1) } else all
        }
    }
    val shownIds = columns.flatMap { c -> c.items.map { it.id } }
    val picked = detail?.items.orEmpty().filter { selection.has(it.id) }
    // In board mode "select all" means the column you are looking at; in list mode, every card shown.
    val selectable = if (board) columns.getOrNull(page.coerceAtMost(columns.lastIndex))?.items?.map { it.id }.orEmpty() else shownIds
    LaunchedEffect(shownIds) { if (detail != null) selection.retain(shownIds) }
    LaunchedEffect(Unit) {
        vm.moved.collect { move ->
            val result = snackbar.showSnackbar(move.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) vm.undoMove(move)
        }
    }
    BackHandler(enabled = selection.active) { selection.clear() }
    val toggle: (ProjectItem) -> Unit = { selection.toggle(it.id) }
    val hold: (ProjectItem) -> Unit = { if (selection.active) selection.toggle(it.id) else selection.start(it.id) }

    val openItem: (ProjectItem) -> Unit = { item ->
        val repo = item.repo
        val number = item.number
        if (repo != null && number != null && '/' in repo) {
            actions.thread(repo.substringBefore('/'), repo.substringAfter('/'), number)
        } else sheetItem = item
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.active) {
                val everything = selectable.isNotEmpty() && selectable.all { selection.has(it) }
                SelectionTopBar(
                    count = selection.count,
                    onClose = selection::clear,
                    onSelectAll = { if (everything) selection.clear() else selectable.forEach { selection.start(it) } },
                    allSelected = everything,
                ) {
                    if (field != null) {
                        Box {
                            IconButton(onClick = { moveMenu = true }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Move") }
                            DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
                                (field.options.map<ProjectOption, ProjectOption?> { it } + null).forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option?.name ?: "No ${field.name}") },
                                        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(optionColor(option?.color))) },
                                        onClick = { moveMenu = false; vm.moveAll(picked.map { it.id }, field, option); selection.clear() },
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = {
                        val links = picked.mapNotNull { it.url }
                        if (links.isNotEmpty()) shareText(context, links.joinToString("\n"))
                        selection.clear()
                    }, enabled = picked.any { it.url != null }) { Icon(painterResource(Ic.Share), "Share") }
                    IconButton(onClick = { removingMany = picked.map { it.id } }) { Icon(Icons.Default.Delete, "Remove") }
                }
            } else {
                BackTopBar(
                    detail?.title ?: "Project", onBack = actions.back,
                    subtitle = detail?.let { "${it.ownerLogin} · #${it.number} · ${plural(it.total, "item")}" },
                    actions = {
                        if (detail != null) {
                            IconButton(onClick = { addingCard = true }) { Icon(Icons.Default.Add, "Add a card") }
                        }
                        if (detail != null && detail.fields.size > 1) {
                            Box {
                                IconButton(onClick = { groupMenu = true }) { Icon(painterResource(Ic.Filter), "Group by") }
                                DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                                    detail.fields.forEach { f ->
                                        DropdownMenuItem(
                                            text = { Text("Group by ${f.name}") },
                                            trailingIcon = { if (f.id == field?.id) Icon(Icons.Default.Check, null) },
                                            onClick = { groupMenu = false; vm.groupBy(f.id) },
                                        )
                                    }
                                }
                            }
                        }
                        if (detail != null) {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    if (selectable.isNotEmpty()) {
                                        DropdownMenuItem(text = { Text("Select cards") }, onClick = { menu = false; selection.start(selectable.first()) })
                                    }
                                    DropdownMenuItem(text = { Text("Board settings") }, onClick = { menu = false; settings = true })
                                    if (detail.url.isNotBlank()) {
                                        DropdownMenuItem(text = { Text("Share link") }, onClick = { menu = false; shareText(context, detail.url) })
                                        DropdownMenuItem(text = { Text("Open on GitHub") }, onClick = { menu = false; uriHandler.openUri(detail.url) })
                                    }
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                ui.loading -> SkeletonList(rows = 4)
                detail == null && ui.denied -> MessageState(
                    painterResource(Ic.Project), "This project needs more permission",
                    "Your sign-in can’t read this project. Personal projects need the “project” permission; organization projects need Projects access on the GitHub App.",
                )
                detail == null -> ErrorState(ui.error ?: "Couldn’t load the project.", vm::load)
                else -> {
                    SearchField(query, { query = it }, "Filter cards")
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ModeSwitch(board) { selection.clear(); prefs.setBoardAsList(!it) }
                        field?.let { Text("by ${it.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (detail.closed) Tag("Closed")
                    }
                    GitPullToRefresh(isRefreshing = ui.refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // A new grouping starts on its first column.
                        key(field?.id, board) {
                            val tap: (ProjectItem) -> Unit = if (selection.active) toggle else openItem
                            if (board) BoardView(
                                columns, detail, selection, tap, hold, onMenu = { sheetItem = it },
                                onPage = { index -> page = index; focusOption = columns.getOrNull(index)?.option },
                                onAdd = { addingCard = true },
                            )
                            else ListView(columns, detail, selection, tap, hold, onMenu = { sheetItem = it })
                        }
                    }
                }
            }
        }
    }

    sheetItem?.let { item ->
        // Always show the card as it is now (a move updates it while the sheet is open).
        val live = detail?.items?.firstOrNull { it.id == item.id } ?: item
        ItemSheet(
            item = live, field = field, detail = detail,
            onMove = { option -> field?.let { vm.move(live, it, option) }; sheetItem = null },
            onOpenThread = { sheetItem = null; openItem(live.copy(body = null)) },
            onOpenWeb = { live.url?.let(uriHandler::openUri); sheetItem = null },
            onRemove = { removing = live; sheetItem = null },
            onDismiss = { sheetItem = null },
        )
    }
    if (removingMany.isNotEmpty()) {
        val drafts = detail?.items.orEmpty().count { it.id in removingMany && it.kind == ItemKind.DRAFT }
        AlertDialog(
            onDismissRequest = { removingMany = emptyList() },
            title = { Text("Remove ${plural(removingMany.size, "card")} from this project?") },
            text = {
                Text(
                    (if (drafts > 0) "${plural(drafts, "draft card")} will be deleted for good. " else "") +
                        "Issues and pull requests aren’t touched, and you can add them again.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.removeAll(removingMany); removingMany = emptyList(); selection.clear() }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removingMany = emptyList() }) { Text("Cancel") } },
        )
    }
    if (settings) {
        ModalBottomSheet(onDismissRequest = { settings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                Text("Board settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
                SettingsGroup(title = "Card order", footer = "Only changes what you see here, not the project on GitHub.") {
                    row {
                        ChoiceBlock {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BoardSort.entries.forEach { o -> FilterChip(selected = o == cardSort, onClick = { prefs.setBoardSort(o) }, label = { Text(o.label) }) }
                            }
                        }
                    }
                }
                SettingsGroup(title = "Show") {
                    row { SwitchSetting("Open as a list", "Instead of swipeable columns", asList, onChange = { selection.clear(); prefs.setBoardAsList(it) }) }
                    row { SwitchSetting("Hide empty columns", null, hideEmpty, onChange = prefs::setBoardHideEmpty) }
                    row { SwitchSetting("Hide closed and merged", "Issues and pull requests that are done", hideDone, onChange = prefs::setBoardHideDone) }
                }
            }
        }
    }
    if (addingCard && detail != null) {
        AddCardSheet(
            vm = vm, detail = detail, field = field,
            startOption = focusOption?.takeIf { o -> field?.options?.any { it.id == o.id } == true },
            onDismiss = { addingCard = false },
        )
    }
    removing?.let { item ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove from this project?") },
            text = {
                Text(
                    if (item.kind == ItemKind.DRAFT) "This draft card will be deleted. It can’t be undone."
                    else "The card leaves the board. The ${if (item.kind == ItemKind.PULL) "pull request" else "issue"} itself isn’t touched, and you can add it again.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.remove(item); removing = null }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

// ---------- Controls ----------

@Composable
private fun ModeSwitch(board: Boolean, onChange: (Boolean) -> Unit) =
    PillSwitch(listOf("Board", "List"), if (board) 0 else 1) { onChange(it == 0) }

/** The small pill-shaped switch used for Board / List, reused wherever a screen needs two or three exclusive modes. */
@Composable
internal fun PillSwitch(labels: List<String>, selected: Int, onChange: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.07f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val on = selected == index
            Text(
                label, style = MaterialTheme.typography.labelLarge,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                color = if (on) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier.clip(CircleShape)
                    .background(if (on) scheme.primary else Color.Transparent)
                    .clickable { onChange(index) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
    }
}

/** GitHub names its option colours; these are the shades its own boards use. */
fun optionColor(name: String?): Color = when (name?.uppercase()) {
    "BLUE" -> Color(0xFF0969DA)
    "GREEN" -> Color(0xFF1F883D)
    "YELLOW" -> Color(0xFF9A6700)
    "ORANGE" -> Color(0xFFBC4C00)
    "RED" -> Color(0xFFCF222E)
    "PINK" -> Color(0xFFBF3989)
    "PURPLE" -> Color(0xFF8250DF)
    else -> Color(0xFF6E7781)
}

// ---------- Board: a tab strip over swipeable columns ----------

@Composable
private fun BoardView(
    columns: List<BoardColumn>, detail: ProjectDetail, selection: Selection, onOpen: (ProjectItem) -> Unit,
    onHold: (ProjectItem) -> Unit, onMenu: (ProjectItem) -> Unit, onPage: (Int) -> Unit, onAdd: () -> Unit,
) {
    val pager = rememberPagerState { columns.size }
    val scope = rememberCoroutineScope()
    val tabs = rememberLazyListState()
    LaunchedEffect(pager.currentPage) {
        onPage(pager.currentPage)
        tabs.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            state = tabs,
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(columns.size) { i ->
                ColumnTab(columns[i], selected = pager.currentPage == i) { scope.launch { pager.animateScrollToPage(i) } }
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 10.dp,
            verticalAlignment = Alignment.Top,
        ) { page ->
            val column = columns.getOrNull(page) ?: return@HorizontalPager
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (column.items.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Nothing in ${column.title}", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            TextButton(onClick = onAdd) {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add a card")
                            }
                        }
                    }
                }
                items(column.items, key = { it.id }) { item ->
                    ItemCard(item, selection.active, selection.has(item.id), { onOpen(item) }, { onHold(item) }, { onMenu(item) })
                }
                if (page == pager.currentPage && detail.truncated) item { TruncatedNote(detail) }
            }
        }
    }
}

@Composable
private fun ColumnTab(column: BoardColumn, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = optionColor(column.option?.color)
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.18f) else scheme.onSurface.copy(alpha = 0.06f))
            .border(1.dp, if (selected) accent.copy(alpha = 0.55f) else Color.Transparent, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(8.dp))
        Text(
            column.title, style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
        )
        Spacer(Modifier.width(7.dp))
        Text(column.items.size.toString(), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
    }
}

// ---------- List ----------

@Composable
private fun ListView(
    columns: List<BoardColumn>, detail: ProjectDetail, selection: Selection, onOpen: (ProjectItem) -> Unit,
    onHold: (ProjectItem) -> Unit, onMenu: (ProjectItem) -> Unit,
) {
    val shown = columns.filter { it.items.isNotEmpty() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        if (shown.isEmpty()) {
            item {
                Text(
                    "Nothing matches.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(ScreenPadding),
                )
            }
        }
        shown.forEach { column ->
            item(key = "h-${column.option?.id ?: column.title}") {
                Row(
                    Modifier.fillMaxWidth().padding(start = ScreenPadding, end = ScreenPadding, top = 18.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(optionColor(column.option?.color)))
                    Spacer(Modifier.width(10.dp))
                    Text(column.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(column.items.size.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(column.items, key = { "${column.title}-${it.id}" }) { item ->
                Box(Modifier.padding(horizontal = ScreenPadding, vertical = 5.dp)) {
                    ItemCard(item, selection.active, selection.has(item.id), { onOpen(item) }, { onHold(item) }, { onMenu(item) })
                }
            }
        }
        if (detail.truncated) item { TruncatedNote(detail) }
    }
}

@Composable
private fun TruncatedNote(detail: ProjectDetail) {
    val uriHandler = LocalUriHandler.current
    Text(
        "Showing the first ${detail.items.size} of ${detail.total} items. Tap to see all of them on GitHub.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable { if (detail.url.isNotBlank()) uriHandler.openUri(detail.url) }.padding(16.dp),
    )
}

// ---------- A card ----------

internal class Look(val icon: Int, val color: Color, val tag: String?)

internal fun ProjectItem.look(): Look = when (kind) {
    ItemKind.ISSUE -> if (state == "CLOSED") Look(Ic.IssueClosed, StatusColors.Merged, "Closed") else Look(Ic.Issue, StatusColors.Open, null)
    ItemKind.PULL -> when {
        state == "MERGED" -> Look(Ic.Pull, StatusColors.Merged, "Merged")
        state == "CLOSED" -> Look(Ic.Pull, StatusColors.Closed, "Closed")
        isDraftPull -> Look(Ic.Pull, StatusColors.Draft, "Draft")
        else -> Look(Ic.Pull, StatusColors.Open, null)
    }
    ItemKind.DRAFT -> Look(Ic.Issue, StatusColors.Draft, "Draft")
    ItemKind.OTHER -> Look(Ic.Pin, StatusColors.Draft, null)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemCard(item: ProjectItem, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onMenu: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val look = item.look()
    Column(
        Modifier.fillMaxWidth().liquidGlass(shape, 18.dp, rememberAmbient(), depth = 10.dp)
            .clip(shape).combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() })
            .padding(start = 14.dp, top = 10.dp, end = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                SelectMark(selected)
                Spacer(Modifier.width(10.dp))
            }
            Icon(painterResource(look.icon), null, Modifier.size(16.dp), tint = look.color)
            Spacer(Modifier.width(7.dp))
            Text(
                listOfNotNull(item.repo, item.number?.let { "#$it" }).joinToString(" ").ifEmpty { "Draft" },
                style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont, color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (selecting) Spacer(Modifier.size(36.dp))
            else IconButton(onClick = onMenu, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.MoreVert, "Card options", Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            }
        }
        Text(
            item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp),
        )
        if (item.labels.isNotEmpty()) {
            FlowRow(
                Modifier.padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) { item.labels.take(3).forEach { LabelChip(it) } }
        }
        if (look.tag != null || item.assignees.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                look.tag?.let { Tag(it, accent = look.color) }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    item.assignees.forEach { (_, avatar) ->
                        Box(Modifier.clip(CircleShape).border(2.dp, scheme.surface, CircleShape)) { Avatar(avatar, 24.dp, openable = false) }
                    }
                }
            }
        }
    }
}

// ---------- The card's sheet: move + open ----------

@Composable
private fun ItemSheet(
    item: ProjectItem,
    field: ProjectField?,
    detail: ProjectDetail?,
    onMove: (com.gitplay.app.data.ProjectOption) -> Unit,
    onOpenThread: () -> Unit,
    onOpenWeb: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val look = item.look()
    val canOpenThread = item.repo != null && item.number != null
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(look.icon), null, Modifier.size(18.dp), tint = look.color)
                    Text(
                        listOfNotNull(item.repo, item.number?.let { "#$it" }).joinToString(" ").ifEmpty { "Draft item" },
                        style = MaterialTheme.typography.labelLarge, fontFamily = MonoFont, color = scheme.onSurfaceVariant,
                    )
                    look.tag?.let { Tag(it, accent = look.color) }
                }
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                item.body?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 8, overflow = TextOverflow.Ellipsis)
                }
            }
            if (field != null && detail != null) {
                Text(
                    "MOVE TO ${field.name.uppercase()}", style = MaterialTheme.typography.labelSmall, color = scheme.outline,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 4.dp),
                )
                field.options.forEach { option ->
                    val current = item.values[field.id] == option.id
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = !current) { onMove(option) }.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(optionColor(option.color)))
                        Spacer(Modifier.width(14.dp))
                        Text(option.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (current) Icon(Icons.Default.Check, "Current", tint = scheme.primary)
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
            if (canOpenThread) SheetRow("Open ${if (item.kind == ItemKind.PULL) "pull request" else "issue"}", Ic.Issue, onOpenThread)
            if (item.url != null) SheetRow("Open on GitHub", Ic.OpenNew, onOpenWeb)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onRemove)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Delete, null, Modifier.size(20.dp), tint = scheme.error)
                Spacer(Modifier.width(14.dp))
                Text("Remove from project", style = MaterialTheme.typography.bodyLarge, color = scheme.error)
            }
        }
    }
}

@Composable
private fun SheetRow(label: String, icon: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
