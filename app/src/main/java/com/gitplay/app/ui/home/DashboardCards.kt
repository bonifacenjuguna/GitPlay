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

/** The greeting set straight on the page: the type is the design, so it needs no container. */
@Composable
fun HomeGreeting(avatar: String?, greeting: String, name: String, status: String, onProfile: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
            Text(
                name.substringBefore(' '),
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                lineHeight = 38.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(status, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (avatar != null) {
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .clickable(enabled = onProfile != null, onClickLabel = "Open your profile") { onProfile?.invoke() },
            ) { Avatar(avatar, 64.dp, openable = false) }
        }
    }
}

/**
 * Your open work drawn as a branch: one commit node per queue. A node is solid when something is waiting
 * and hollow when the queue is clear, so the shape alone answers "do I have anything to do?".
 */
@Composable
fun WorkGraph(issues: Int?, pulls: Int?, reviews: Int?, open: (WorkKind, WorkRole) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Branch("Reviews", "waiting for you", reviews, Blue, first = true) { open(WorkKind.PULLS, WorkRole.REVIEW) }
        Branch("Issues", "assigned to you", issues, Teal) { open(WorkKind.ISSUES, WorkRole.ASSIGNED) }
        Branch("Pull requests", "you opened", pulls, Violet, last = true) { open(WorkKind.PULLS, WorkRole.CREATED) }
    }
}

@Composable
private fun Branch(
    title: String, detail: String, count: Int?, accent: Color,
    first: Boolean = false, last: Boolean = false, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val trunk = scheme.onSurface.copy(alpha = 0.18f)
    val page = LocalBase.current
    val active = (count ?: 0) > 0
    Row(
        Modifier.height(48.dp).fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.width(32.dp).fillMaxHeight()) {
            val x = 9.dp.toPx()
            val y = size.height / 2
            val line = 2.dp.toPx()
            drawLine(trunk, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), line)
            if (active) drawCircle(accent, 8.dp.toPx(), Offset(x, y))
            else {
                // Break the trunk inside the ring so a clear queue reads as hollow.
                drawCircle(page, 7.dp.toPx(), Offset(x, y))
                drawCircle(accent, 7.dp.toPx(), Offset(x, y), style = Stroke(line))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Text(
            count?.toString() ?: "–",
            style = MaterialTheme.typography.headlineMedium,
            color = if (active) scheme.onSurface else scheme.onSurface.copy(alpha = 0.45f),
        )
    }
}

/** Two separate shortcut pills, side by side and within thumb reach. */
@Composable
fun HomeActions(onRecent: () -> Unit, onNewRepo: () -> Unit) {
    Row(
        // Clear space above, so the buttons read as their own row instead of hanging off the card above.
        Modifier.padding(horizontal = ScreenPadding).padding(top = 18.dp, bottom = 6.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(Triple("Recent", Ic.History, onRecent), Triple("New repo", Ic.Add, onNewRepo)).forEach { (label, icon, click) ->
            Row(
                Modifier.weight(1f).height(46.dp).card(23).clickable(onClick = click),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(painterResource(icon), null, Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
        }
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
