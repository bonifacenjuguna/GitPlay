@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.repo

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhContributor
import com.gitplay.app.ui.components.*

/**
 * One glass capsule of sections. The pills are sized so four show in full and the fifth is cut in half,
 * which tells people to swipe. A solid pill slides to the selected one.
 */
@Composable
fun PillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val spots = remember { mutableStateMapOf<Int, Pair<Int, Int>>() } // index to (x, width) in px
    var viewport by remember { mutableIntStateOf(0) }
    val spot = spots[selected]
    val x by animateDpAsState(with(density) { (spot?.first ?: 0).toDp() }, label = "pillX")
    val width by animateDpAsState(with(density) { (spot?.second ?: 0).toDp() }, label = "pillWidth")
    LaunchedEffect(selected, spot, viewport) {
        val before = spots[selected - 1]?.second ?: 0
        spot?.let { scroll.animateScrollTo(if (selected == 0) 0 else (it.first - before / 2).coerceAtLeast(0)) }
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    // Padding that makes 4 pills plus half of the 5th fill the capsule, within comfortable limits.
    val side = with(density) {
        val texts = labels.take(5).map { measurer.measure(it, labelStyle, maxLines = 1).size.width }
        val used = texts.take(4).sum() + texts.last() / 2
        ((viewport - 4.dp.toPx() - used) / 9f).toDp().coerceIn(6.dp, 20.dp)
    }
    val shape = CircleShape

    // Opaque behind the capsule so rows do not show through while it is pinned.
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .liquidGlass(shape, 24.dp, rememberAmbient(), depth = 12.dp)
                .clip(shape)
                .onGloballyPositioned { viewport = it.size.width }
                .horizontalScroll(scroll)
                .padding(4.dp),
        ) {
            if (spot != null) {
                Box(Modifier.offset(x = x).width(width).height(36.dp).clip(shape).background(MaterialTheme.colorScheme.primary))
            }
            Row {
                labels.forEachIndexed { i, label ->
                    Box(
                        Modifier
                            .onGloballyPositioned { spots[i] = it.positionInParent().x.toInt() to it.size.width }
                            .height(36.dp)
                            .clip(shape)
                            .selectable(selected = i == selected, role = Role.Tab) { onSelect(i) }
                            .padding(horizontal = side),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (i == selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The coloured bar and the leading language. Tap for the full breakdown. */
@Composable
fun CompactLanguages(languages: List<Pair<String, Long>>) {
    val sorted = languages.filter { it.second > 0 }.sortedByDescending { it.second }
    val total = sorted.sumOf { it.second }
    if (total <= 0) return
    var open by remember { mutableStateOf(false) }
    val percent = sorted.first().second * 100 / total
    Column(Modifier.clickable(onClickLabel = "Show all languages") { open = true }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            sorted.take(6).forEach { (name, size) ->
                Box(Modifier.weight(size.toFloat()).fillMaxHeight().background(languageColor(name)))
            }
        }
        val more = if (sorted.size > 1) "  ·  ${sorted.size - 1} more ›" else ""
        Text("${sorted.first().first} $percent%$more", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        LanguageBar(sorted, Modifier.padding(horizontal = ScreenPadding).padding(bottom = 32.dp))
    }
}

/** Always one row, however many people there are. */
@Composable
fun ContributorsRow(people: List<GhContributor>, onUser: (String) -> Unit) {
    if (people.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Show contributors") { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Contributors", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            people.take(5).forEach {
                Avatar(it.avatarUrl, 30.dp, Modifier.border(2.dp, MaterialTheme.colorScheme.background, CircleShape), openable = false)
            }
        }
        // The request returns at most 100, so a full page means "at least".
        val extra = people.size - 5
        if (extra > 0) Text(" +$extra${if (people.size >= 100) "+" else ""}", style = MaterialTheme.typography.labelLarge)
        Text("  ›", style = MaterialTheme.typography.titleMedium)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        var query by remember { mutableStateOf("") }
        OutlinedTextField(
            query, { query = it },
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
            placeholder = { Text("Search contributors") },
            singleLine = true,
        )
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(people.filter { it.login.contains(query.trim(), ignoreCase = true) }) { person ->
                Row(
                    Modifier.fillMaxWidth().clickable { open = false; onUser(person.login) }.padding(horizontal = ScreenPadding, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(person.avatarUrl, 36.dp, openable = false)
                    Text(person.login, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${person.contributions} commits", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
