package com.gitplay.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp

/** What the whole app is painted with. */
data class Look(val dark: Boolean, val dynamic: Boolean, val pureBlack: Boolean) {
    val depth get() = if (pureBlack) 2 else if (dark) 1 else 0
}

/**
 * Swipes the new theme across the old one. A picture of the old frame stays on top and is uncovered
 * from the right when going darker, from the left when going lighter, with a thin line of light at the edge.
 */
@Composable
fun ThemeWipe(target: Look, content: @Composable (Look) -> Unit) {
    var shown by remember { mutableStateOf(target) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var fromRight by remember { mutableStateOf(true) }
    val progress = remember { Animatable(1f) }
    val layer = rememberGraphicsLayer()

    LaunchedEffect(target) {
        if (target == shown) {
            old = null
            return@LaunchedEffect
        }
        fromRight = target.depth >= shown.depth
        old = runCatching { layer.toImageBitmap() }.getOrNull()
        progress.snapTo(0f)
        shown = target
        progress.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        old = null
    }

    Box(
        Modifier.fillMaxSize().drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
            val picture = old ?: return@drawWithContent
            val edge = size.width * if (fromRight) 1f - progress.value else progress.value
            clipRect(left = if (fromRight) 0f else edge, right = if (fromRight) edge else size.width) {
                drawImage(picture)
            }
            drawRect(Color(0x669DBBFF), Offset(edge - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
        },
    ) { content(shown) }
}
