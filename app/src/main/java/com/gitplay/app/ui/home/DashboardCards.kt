package com.gitplay.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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

@Composable
fun HeroCard(avatar: String?, greeting: String, name: String) {
    val today = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) }
    Row(
        Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp).fillMaxWidth().card()
            .padding(horizontal = 22.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                name.substringBefore(' '),
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(today, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (avatar != null) Avatar(avatar, 68.dp)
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

/** A pulsing dot and "updated 12s ago": shows that Home is checking GitHub by itself. Hidden when auto refresh is off. */
@Composable
fun LiveStatus(updatedAt: Long, everySeconds: Int) {
    if (everySeconds <= 0 || updatedAt == 0L) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(updatedAt) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val pulse = rememberInfiniteTransition(label = "live")
    val glow by pulse.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot")
    val ago = ((now - updatedAt) / 1000).coerceAtLeast(0)
    val text = when {
        ago < 5 -> "Live · just updated"
        ago < 60 -> "Live · updated ${ago}s ago"
        else -> "Live · updated ${ago / 60} min ago"
    }
    Row(
        Modifier.padding(horizontal = ScreenPadding, vertical = 2.dp).padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).alpha(glow).background(Teal, CircleShape))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Tile(label: String, count: Int?, icon: Int, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val active = (count ?: 0) > 0
    Column(
        modifier.card(24).clip(RoundedCornerShape(24.dp))
            .background(accent.copy(alpha = if (active) .18f else .05f))
            .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(34.dp).background(accent.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = accent)
        }
        // A new number slides in, so a change is easy to notice.
        AnimatedContent(
            targetState = count,
            transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
            label = "count",
        ) { value ->
            Text(value?.toString() ?: "–", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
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
        Modifier.padding(horizontal = ScreenPadding).fillMaxWidth().card().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 14.dp.toPx()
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
                    Text(compactCount(repos), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("repos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            listOf("Stars" to stars, "Forks" to forks, "Followers" to followers).forEach { (label, n) ->
                Column(
                    Modifier.weight(1f).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(compactCount(n), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
