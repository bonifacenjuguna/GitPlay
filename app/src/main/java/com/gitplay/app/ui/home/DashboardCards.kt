package com.gitplay.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.sp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.WorkKind
import com.gitplay.app.ui.WorkRole
import com.gitplay.app.ui.components.*

private val Blue = Color(0xFF3B82F6)
private val Violet = Color(0xFF8B5CF6)
private val Teal = Color(0xFF14B8A6)

@Composable
private fun Modifier.card(radius: Int = 28) =
    liquidGlass(RoundedCornerShape(radius.dp), radius.dp, rememberAmbient())

/**
 * The greeting. Beyond "good evening" it says what needs you right now ([summary]) and how fresh that is ([synced]),
 * so a glance at Home answers "do I have anything to do?". Plain text on the glass card, nothing decorative.
 * Tapping the picture opens your profile; the picture can be viewed and downloaded from there.
 */
@Composable
fun HeroCard(
    avatar: String?,
    greeting: String,
    name: String,
    summary: String?,
    synced: String?,
    onProfile: (() -> Unit)? = null,
) {
    val today = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth().card(24)
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(greeting, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Text(
                name.substringBefore(' '),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                if (synced != null) "$today · $synced" else today,
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (avatar != null) {
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .border(1.dp, scheme.onSurface.copy(alpha = .12f), CircleShape)
                    .then(
                        if (onProfile != null) Modifier.clickable(onClickLabel = "Open your profile", onClick = onProfile)
                        else Modifier,
                    ),
            ) { Avatar(avatar, 64.dp, openable = false) }
        }
    }
}

/** One shortcut on Home. [icon] is a drawable id from [Ic]. */
class QuickAction(val label: String, val icon: Int, val onClick: () -> Unit)

/** A row of glass pills that jump straight to the things you open most. */
@Composable
fun QuickActions(actions: List<QuickAction>) {
    val ambient = rememberAmbient()
    LazyRow(
        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(actions, key = { it.label }) { action ->
            Row(
                Modifier.liquidGlass(CircleShape, 22.dp, ambient).clip(CircleShape).clickable(onClick = action.onClick)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(action.icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                Text(action.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
fun AttentionTiles(issues: Int?, pulls: Int?, reviews: Int?, open: (WorkKind, WorkRole) -> Unit) {
    Row(Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val m = Modifier.weight(1f).fillMaxHeight()
        Tile("Issues", issues, Ic.Issue, Teal, m) { open(WorkKind.ISSUES, WorkRole.ASSIGNED) }
        Tile("Open PRs", pulls, Ic.Pull, Violet, m) { open(WorkKind.PULLS, WorkRole.CREATED) }
        Tile("Reviews", reviews, Ic.Eye, Blue, m) { open(WorkKind.PULLS, WorkRole.REVIEW) }
    }
}

@Composable
private fun Tile(label: String, count: Int?, icon: Int, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val active = (count ?: 0) > 0
    Column(
        modifier.card(20).clip(RoundedCornerShape(20.dp))
            .background(accent.copy(alpha = if (active) .18f else .05f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.size(26.dp).background(accent.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(14.dp), tint = accent)
        }
        // A new number slides in, so a change is easy to notice.
        AnimatedContent(
            targetState = count,
            transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
            label = "count",
        ) { value ->
            Text(value?.toString() ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun CodeCard(languages: List<Pair<String, Long>>, repos: Int, stars: Int, forks: Int, followers: Int) {
    val sorted = languages.sortedByDescending { it.second }
    val rest = sorted.drop(4).sumOf { it.second }
    val shown = if (rest > 0) sorted.take(4) + ("Other" to rest) else sorted
    val total = shown.sumOf { it.second }.coerceAtLeast(1).toFloat()

    Column(
        Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().card(22).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 10.dp.toPx()
                    var start = -90f
                    shown.forEach { (language, value) ->
                        val sweep = value / total * 360f
                        drawArc(
                            languageColor(language), start + 1.5f, (sweep - 3f).coerceAtLeast(1f), false,
                            topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w),
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(compactCount(repos), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("repos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                shown.forEach { (language, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).background(languageColor(language), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(language, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text("${(value * 100 / total).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf((if (stars == 1) "Star" else "Stars") to stars, (if (forks == 1) "Fork" else "Forks") to forks, (if (followers == 1) "Follower" else "Followers") to followers).forEach { (label, n) ->
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(compactCount(n), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
