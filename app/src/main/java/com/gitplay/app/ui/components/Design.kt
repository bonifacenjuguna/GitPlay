@file:OptIn(ExperimentalLayoutApi::class)

package com.gitplay.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.ui.theme.MonoFont
import com.gitplay.app.ui.theme.StatusColors
import java.util.Locale

val ScreenPadding = 16.dp

// ---------- Headings ----------

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = ScreenPadding, end = if (action == null) ScreenPadding else 8.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        action?.invoke()
    }
}

@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = ScreenPadding),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f),
    )
}

// ---------- Small pieces ----------

/**
 * Small status chip. Without [accent] it is a quiet neutral pill; with one it is tinted and its text takes the colour.
 * [icon] is optional and sits before the label.
 */
@Composable
fun Tag(label: String, modifier: Modifier = Modifier, accent: Color? = null, icon: Int? = null) {
    val dark = LocalBase.current.luminance() < 0.5f
    val base = accent ?: MaterialTheme.colorScheme.onSurfaceVariant
    // Accents are picked for light pages; lift them a little on dark ones so the text stays readable.
    val ink = if (accent != null && dark) androidx.compose.ui.graphics.lerp(accent, Color.White, 0.35f) else base
    Row(
        modifier
            .clip(CircleShape)
            .background(base.copy(alpha = if (accent != null) (if (dark) 0.20f else 0.13f) else 0.12f))
            .border(1.dp, base.copy(alpha = if (accent != null) 0.28f else 0.16f), CircleShape)
            .padding(start = if (icon != null) 6.dp else 9.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(11.dp), tint = ink)
            Spacer(Modifier.width(4.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private val ForkAccent = Color(0xFF8B5CF6)
private val ArchiveAccent = Color(0xFFD97706)

/** Marks a repository that was forked from another one. */
@Composable
fun ForkTag(modifier: Modifier = Modifier) = Tag("Fork", modifier, accent = ForkAccent, icon = Ic.Fork)

@Composable
fun ArchivedTag(modifier: Modifier = Modifier) = Tag("Archived", modifier, accent = ArchiveAccent)

@Composable
fun TopicPill(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, modifier = modifier, color = color, fontFamily = MonoFont, style = MaterialTheme.typography.labelMedium)
}

/** Icon + short text, used for quiet metadata (stars, forks, comments …). */
@Composable
fun InfoChip(icon: Int, text: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(14.dp), tint = tint)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
fun StatusPill(label: String, color: Color, icon: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(color).padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(14.dp), tint = Color.White)
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LabelChip(label: GhLabel, modifier: Modifier = Modifier) {
    val (bg, fg) = labelColors(label.color)
    Text(
        label.name,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * Quiet inline stats separated by hairlines. By default a value over a label; with [compact] the value and label
 * sit on one line and the card is a slim bar (used on profiles, where three numbers shouldn't take a whole card).
 */
@Composable
fun StatStrip(
    items: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    selected: Int = -1,
    onSelect: ((Int) -> Unit)? = null,
    compact: Boolean = false,
) {
    val shape = RoundedCornerShape(if (compact) 18.dp else 24.dp)
    Row(
        modifier.fillMaxWidth()
            .liquidGlass(shape, if (compact) 18.dp else 24.dp, rememberAmbient(), depth = if (compact) 12.dp else 32.dp)
            .padding(vertical = if (compact) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, (value, label) ->
            if (index > 0) {
                Box(Modifier.width(1.dp).height(if (compact) 18.dp else 28.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
            }
            val picked = index == selected
            val ink = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            val muted = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            val tap = if (onSelect != null) Modifier.clickable { onSelect(index) } else Modifier
            if (compact) {
                // One line per stat; the open list is marked by a short line along the bottom edge.
                Box(Modifier.weight(1f).heightIn(min = 44.dp).then(tap), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(value, style = MaterialTheme.typography.titleSmall, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelLarge, color = muted, maxLines = 1)
                    }
                    if (onSelect != null && picked) {
                        Box(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).width(22.dp).height(2.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp))
                        )
                    }
                }
            } else {
                Column(Modifier.weight(1f).then(tap), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, style = MaterialTheme.typography.titleMedium, color = ink)
                    Text(label, style = MaterialTheme.typography.labelMedium, color = muted)
                    // A short accent line marks the open list; no filled box over the glass.
                    if (onSelect != null) {
                        Box(
                            Modifier.padding(top = 5.dp).width(22.dp).height(3.dp)
                                .background(if (picked) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

/** A proportional language bar with a legend. [segments] are (language, weight). */
@Composable
fun LanguageBar(segments: List<Pair<String, Long>>, modifier: Modifier = Modifier) {
    val total = segments.sumOf { it.second }.toDouble()
    if (total <= 0.0) return
    val sorted = segments.filter { it.second > 0 }.sortedByDescending { it.second }
    val top = sorted.take(6)
    val rest = sorted.drop(6).sumOf { it.second }
    val shown = if (rest > 0) top + ("Other" to rest) else top

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
            shown.forEachIndexed { index, (language, value) ->
                if (index > 0) Spacer(Modifier.width(2.dp))
                Box(
                    Modifier
                        .weight(value.toFloat().coerceAtLeast(1f))
                        .fillMaxHeight()
                        .background(languageColor(language))
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.forEach { (language, value) ->
                val pct = value * 100.0 / total
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(languageColor(language)))
                    Spacer(Modifier.width(6.dp))
                    Text(language, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (pct < 1) "<1%" else String.format(Locale.US, "%.0f%%", pct),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------- Search field ----------

/** The one search pill used everywhere (same size and glass as Home's). [modifier] goes on the text field, so a FocusRequester works. */
@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // A GitHub address goes straight to what it points at: at once when pasted, or from the row below when typed.
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.gitplay.app.GitPlayApp
    val link = com.gitplay.app.data.GitHubLinks.parse(value)
    fun follow(target: com.gitplay.app.data.DeepLink) {
        focus.clearFocus()
        onChange("")
        app?.container?.pendingLink?.value = target
    }
    Row(
        Modifier.padding(horizontal = ScreenPadding, vertical = 2.dp).fillMaxWidth().heightIn(min = 44.dp)
            .liquidGlass(CircleShape, 40.dp, rememberAmbient()).padding(start = 18.dp, end = if (value.isNotEmpty()) 6.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = muted)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    val pasted = if (next.length - value.length > 12) com.gitplay.app.data.GitHubLinks.parse(next) else null
                    if (pasted != null) follow(pasted) else onChange(next)
                },
                modifier = modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (link != null) follow(link) else onSearch?.invoke()
                    focus.clearFocus()
                }),
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Clear", Modifier.size(20.dp))
            }
        }
    }
    if (link != null) {
        androidx.compose.material3.TextButton(onClick = { follow(link) }, modifier = Modifier.padding(horizontal = ScreenPadding)) {
            Text("Open " + com.gitplay.app.data.GitHubLinks.describe(link), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- Loading skeletons ----------

fun Modifier.shimmer(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX",
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    drawBehind {
        val w = size.width
        drawRect(
            Brush.horizontalGradient(
                colors = listOf(base, highlight, base),
                startX = x * w,
                endX = x * w + w,
            )
        )
    }
}

@Composable
private fun SkeletonBar(widthFraction: Float, height: Int) {
    Box(
        Modifier
            .fillMaxWidth(widthFraction)
            .height(height.dp)
            .clip(RoundedCornerShape(6.dp))
            .shimmer()
    )
}

@Composable
fun SkeletonList(rows: Int = 5, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) {
        repeat(rows) {
            Column(Modifier.fillMaxWidth().rowRule().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBar(0.42f, 16)
                SkeletonBar(0.9f, 12)
                SkeletonBar(0.3f, 10)
            }
        }
    }
}

// ---------- Repository cards ----------

@Composable
private fun MetaLine(repo: GhRepo) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repo.language?.let { LanguageDot(it) }
        if (repo.stars > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(compactCount(repo.stars), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (repo.forks > 0) InfoChip(Ic.Fork, compactCount(repo.forks))
        val time = relativeTime(repo.lastActivity)
        if (time.isNotEmpty()) {
            Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


/** Draws a hairline along the bottom edge: lists read as ruled rows instead of stacks of cards. */
@Composable
fun Modifier.rowRule(): Modifier {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    return drawBehind {
        val y = size.height - 0.5.dp.toPx()
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

/** Private repositories carry a small amber lock instead of a boxed caption. */
@Composable
private fun PrivateMark() {
    Icon(
        Icons.Default.Lock,
        contentDescription = "Private",
        modifier = Modifier.size(14.dp),
        tint = MaterialTheme.colorScheme.tertiary,
    )
}

private val CardBorder
    @Composable get() = BorderStroke(1.dp, glassRim())

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun RepoCard(
    repo: GhRepo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showOwner: Boolean = false,
    /** Long press. When set, the row shows the quick menu instead of doing nothing. */
    onLongClick: (() -> Unit)? = null,
    pinned: Boolean = false,
    /** While rows are being selected every card shows a tick circle; [selected] fills it and tints the row. */
    selecting: Boolean = false,
    selected: Boolean = false,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth().rowRule().quickClickable(onClick, onLongClick?.let { go ->
            { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); go() }
        }),
        shape = RectangleShape,
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent,
    ) {
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selecting) SelectMark(selected)
                Avatar(repo.owner.avatarUrl, 24.dp, shape = RoundedCornerShape(6.dp))
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    if (showOwner) buildAnnotatedString {
                        withStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal)) { append(repo.owner.login + " / ") }
                        append(repo.name)
                    } else buildAnnotatedString { append(repo.name) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pinned) Icon(
                    painterResource(Ic.Pin), "Pinned", Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (repo.isPrivate) PrivateMark()
                if (repo.archived) ArchivedTag()
                if (repo.fork) ForkTag()
            }
            if (!repo.description.isNullOrBlank()) {
                Text(
                    repo.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MetaLine(repo)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.quickClickable(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier =
    this.then(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick))

/** Every recently-viewed card is this tall: the height of a card with a two-line description, so none look squashed. */
private val RepoTileHeight = 148.dp

/** Compact card used in horizontal carousels (recently viewed). Always the same size, whatever the repository shows. */
@Composable
fun RepoTile(repo: GhRepo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = (if (modifier == Modifier) modifier.width(196.dp) else modifier).height(RepoTileHeight)
            .liquidGlass(MaterialTheme.shapes.medium, 14.dp, rememberAmbient()),
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        border = CardBorder,
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Avatar(repo.owner.avatarUrl, 18.dp, shape = RoundedCornerShape(6.dp))
                Text(
                    repo.owner.login,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(repo.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!repo.description.isNullOrBlank()) Text(
                repo.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Language and stars always sit on the bottom edge, so cards line up even when the text above is short.
            Spacer(Modifier.weight(1f))
            if (repo.language != null || repo.stars > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    repo.language?.let { LanguageDot(it) }
                    if (repo.stars > 0) {
                        Icon(Icons.Default.Star, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(compactCount(repo.stars), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------- People ----------

@Composable
fun UserRow(user: GhUser, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().rowRule(),
        shape = RectangleShape,
        color = Color.Transparent,
    ) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The whole row opens the profile; the picture is viewed from there.
            Avatar(user.avatarUrl, 44.dp, openable = false)
            Column(Modifier.weight(1f)) {
                Text(user.name ?: user.login, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (user.name != null) "@${user.login}" else user.about ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (user.isOrg) Tag("ORG")
        }
    }
}

// ---------- Issues & pull requests ----------

class ThreadStatus(val label: String, val color: Color, val icon: Int)

fun GhIssue.status(): ThreadStatus = when {
    isPull && isMerged -> ThreadStatus("Merged", StatusColors.Merged, Ic.Pull)
    isPull && draft && isOpen -> ThreadStatus("Draft", StatusColors.Draft, Ic.PullDraft)
    isPull && isOpen -> ThreadStatus("Open", StatusColors.Open, Ic.Pull)
    isPull -> ThreadStatus("Closed", StatusColors.Closed, Ic.Pull)
    isOpen -> ThreadStatus("Open", StatusColors.Open, Ic.Issue)
    else -> ThreadStatus("Closed", StatusColors.Merged, Ic.IssueClosed)
}

@Composable
fun ThreadRow(raw: GhIssue, onClick: () -> Unit, modifier: Modifier = Modifier, showRepo: Boolean = false) {
    val issue = ThreadChanges.apply(raw)
    val status = issue.status()
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().rowRule(),
        shape = RectangleShape,
        color = Color.Transparent,
    ) {
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(status.icon), status.label, Modifier.padding(top = 2.dp).size(20.dp), tint = status.color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(issue.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val repoPart = if (showRepo) issue.repoFullName?.let { "$it " }.orEmpty() else ""
                val who = issue.user?.login?.let { " by $it" }.orEmpty()
                val time = relativeTime(if (issue.isOpen) issue.createdAt else issue.closedAt ?: issue.updatedAt)
                val verb = when {
                    issue.isMerged -> "merged"
                    issue.isOpen -> "opened"
                    else -> "closed"
                }
                Text(
                    "$repoPart#${issue.number} · $verb $time$who",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (issue.labels.isNotEmpty() || issue.comments > 0) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        issue.labels.take(3).forEach { LabelChip(it) }
                        if (issue.comments > 0) {
                            Text(
                                "${issue.comments} comment${if (issue.comments == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
