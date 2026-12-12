package com.gitplay.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.components.FileTypeIcon
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.glass
import com.gitplay.app.ui.components.rememberAmbient
import com.gitplay.app.ui.theme.MonoFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Green = Color(0xFF2EA043)
private val Red = Color(0xFFD1242F)
private val Blue = Color(0xFF1B6BFF)
private val Violet = Color(0xFF8B5CF6)
private val Amber = Color(0xFFD97706)

private class IntroPage(val title: String, val body: String)

private val Pages = listOf(
    IntroPage("GitHub, in your pocket", "Everything you do on GitHub, rebuilt for your thumb."),
    IntroPage("Read code like a native", "Browse branches, open files in colour and read READMEs and diagrams without squinting."),
    IntroPage("Review without the laptop", "Go through diffs line by line, comment on issues and pull requests, and follow up from anywhere."),
    IntroPage("Ship from your phone", "Upload files, folders or whole archives, see exactly what will change, then commit."),
)

/**
 * First-run tour: four short pages, each with a small live picture of the feature it talks about.
 * The pictures drift slower than the page, which gives the swipe some depth. Skippable at any time.
 */
@Composable
fun WelcomeScreen(onFinish: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ambient = rememberAmbient()
    val pager = rememberPagerState(pageCount = { Pages.size })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == Pages.lastIndex

    BackHandler(enabled = pager.currentPage > 0) {
        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
    }

    Box(Modifier.fillMaxSize().drawBehind { ambient(Offset.Zero) }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!last) TextButton(onClick = onFinish) { Text("Skip") }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                IntroPageContent(page, pager)
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(Pages.size) { index ->
                    val selected = pager.currentPage == index
                    val width by animateDpAsState(if (selected) 26.dp else 8.dp, tween(260, easing = FastOutSlowInEasing), label = "dot")
                    Box(
                        Modifier.padding(horizontal = 4.dp).height(8.dp).width(width).clip(CircleShape)
                            .background(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.18f)),
                    )
                }
            }

            Box(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp).animateContentSize()) {
                PrimaryButton(if (last) "Get started" else "Continue") {
                    if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }
            }
        }
    }
}

@Composable
private fun IntroPageContent(page: Int, pager: PagerState) {
    val scheme = MaterialTheme.colorScheme
    // 0 when this page is centred, -1 / +1 when it is one page to the right / left.
    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
    val active = pager.currentPage == page
    val info = Pages[page]

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                translationX = offset * size.width * 0.45f
                alpha = 1f - abs(offset).coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.Center,
        ) {
            when (page) {
                0 -> HeroArt()
                1 -> BrowseArt(active)
                2 -> ReviewArt(active)
                else -> ShipArt(active)
            }
        }
        Column(
            Modifier.padding(top = 12.dp, bottom = 4.dp).graphicsLayer { alpha = 1f - abs(offset).coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(info.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(info.body, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------------------------------------------- page 1: orbit

@Composable
private fun HeroArt() {
    val scheme = MaterialTheme.colorScheme
    val clock = rememberInfiniteTransition(label = "orbit")
    val angle by clock.animateFloat(0f, 360f, infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "angle")
    val bob by clock.animateFloat(-1f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")

    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(scheme.primary.copy(alpha = 0.18f), Color.Transparent)), radius = r * 0.75f)
            drawCircle(scheme.onSurface.copy(alpha = 0.07f), radius = r * 0.83f, style = Stroke(1.dp.toPx()))
            drawCircle(scheme.onSurface.copy(alpha = 0.05f), radius = r * 0.5f, style = Stroke(1.dp.toPx()))
        }
        Box(
            Modifier.size(104.dp).offset(y = (bob * 4f).dp).glass(RoundedCornerShape(32.dp), tint = 0.35f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Ic.Logo), null, Modifier.size(56.dp), tint = scheme.onSurface)
        }
        val chips = listOf(Ic.GitHub to 0f, Ic.Fork to 90f, Ic.StarOutline to 180f, Ic.Pull to 270f)
        chips.forEach { (icon, start) ->
            val radians = Math.toRadians((angle + start).toDouble())
            Box(
                Modifier
                    .offset {
                        val radius = 124.dp.toPx()
                        IntOffset((cos(radians) * radius).roundToInt(), (sin(radians) * radius).roundToInt())
                    }
                    .size(48.dp)
                    .glass(CircleShape, tint = 0.45f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), null, Modifier.size(24.dp), tint = scheme.onSurface)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- page 2: browse

@Composable
private fun BrowseArt(active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val files = listOf("app" to true, "build.gradle.kts" to false, "MainActivity.kt" to false, "README.md" to false)

    Box(Modifier.width(290.dp).height(310.dp)) {
        Column(
            Modifier.align(Alignment.TopStart).fillMaxWidth().glass(RoundedCornerShape(26.dp), tint = 0.4f).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(Ic.Code), null, Modifier.size(18.dp), tint = scheme.primary)
                Text("gitplay / main", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont), color = scheme.onSurfaceVariant)
            }
            files.forEachIndexed { index, (name, dir) ->
                val shown by animateFloatAsState(if (active) 1f else 0f, tween(420, delayMillis = 80 + index * 90), label = "row")
                Row(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = shown; translationY = (1f - shown) * 24f }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FileTypeIcon(name, dir, size = 22.dp)
                    Text(name, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont), fontWeight = FontWeight.Medium)
                }
            }
        }
        // A peek at the file view: coloured bars stand in for highlighted code.
        Column(
            Modifier.align(Alignment.BottomEnd).width(236.dp).rotate(-3f).glass(RoundedCornerShape(22.dp), tint = 0.6f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CodeLine(0, Violet to 34, Blue to 74)
            CodeLine(14, Amber to 58, scheme.onSurface.copy(alpha = 0.35f) to 60)
            CodeLine(14, Blue to 40, Green to 92)
            CodeLine(0, Violet to 24)
        }
    }
}

@Composable
private fun CodeLine(indent: Int, vararg parts: Pair<Color, Int>) {
    Row(Modifier.padding(start = indent.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEach { (color, width) ->
            Box(Modifier.height(7.dp).width(width.dp).clip(CircleShape).background(color.copy(alpha = if (color.alpha < 1f) color.alpha else 0.85f)))
        }
    }
}

// ---------------------------------------------------------------------------------------------------- page 3: review

@Composable
private fun ReviewArt(active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val reply by animateFloatAsState(if (active) 1f else 0f, tween(450, delayMillis = 550), label = "reply")

    Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), tint = 0.4f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(Ic.Pull), null, Modifier.size(20.dp), tint = Green)
                Text("Fix login redirect", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("#42", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont), color = scheme.onSurfaceVariant)
            }
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(scheme.onSurface.copy(alpha = 0.05f))) {
                DiffBar("−", Red, 124)
                DiffBar("+", Green, 150)
                DiffBar("+", Green, 98)
                DiffBar(" ", null, 132)
            }
        }
        Row(
            Modifier.align(Alignment.End).graphicsLayer { alpha = reply; translationY = (1f - reply) * 20f }
                .glass(RoundedCornerShape(22.dp), tint = 0.55f).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(Violet), contentAlignment = Alignment.Center) {
                Text("A", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
            }
            Text("Looks good, ship it", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DiffBar(sign: String, color: Color?, bar: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(color?.copy(alpha = 0.16f) ?: Color.Transparent).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(sign, style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont), color = color ?: scheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Box(Modifier.height(6.dp).width(bar.dp).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.32f)))
    }
}

// ---------------------------------------------------------------------------------------------------- page 4: upload

@Composable
private fun ShipArt(active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val names = listOf("index.html", "styles.css", "app.js")
    var ticked by remember { mutableIntStateOf(0) }
    // Each time the page comes into view the files tick one by one, and the button wakes up when all are chosen.
    LaunchedEffect(active) {
        ticked = 0
        if (active) {
            repeat(names.size) {
                delay(620)
                ticked++
            }
        }
    }
    val ready = ticked >= names.size
    val buttonColor by animateColorAsState(if (ready) scheme.primary else scheme.onSurface.copy(alpha = 0.12f), tween(300), label = "button")

    Column(
        Modifier.width(300.dp).glass(RoundedCornerShape(28.dp), tint = 0.4f).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(Ic.Add), null, Modifier.size(20.dp), tint = scheme.primary)
            Text("Upload", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("$ticked of ${names.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
        names.forEachIndexed { index, name ->
            val on = ticked > index
            val fill by animateColorAsState(if (on) scheme.primary else scheme.onSurface.copy(alpha = 0.10f), tween(220), label = "tick")
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(fill), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = scheme.onPrimary)
                }
                FileTypeIcon(name, false, size = 20.dp)
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont), fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Green))
                    Text("New", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(buttonColor), contentAlignment = Alignment.Center) {
            Text(
                if (ready) "Commit ${names.size} files" else "Choose files",
                style = MaterialTheme.typography.titleSmall,
                color = if (ready) scheme.onPrimary else scheme.onSurfaceVariant,
            )
        }
    }
}
