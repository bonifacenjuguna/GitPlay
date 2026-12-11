package com.gitplay.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

private val Glide = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val TabSpec = tween<Float>(durationMillis = 240, easing = Glide)

/**
 * The tabs of the home screen.
 *
 * Every tab is composed once and then kept alive, so switching never builds a screen: it only changes the alpha and
 * offset of layers that already exist, which is done on the GPU and cannot drop a frame. Scroll positions, lists and
 * typed text are kept for free. The tab on show is composed first; the others are composed one at a time shortly
 * afterwards, while the app is idle, so they are ready before anyone taps them.
 */
@Composable
fun TabHost(
    selected: Int,
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int) -> Unit,
) {
    val initial = remember { selected }
    val alive = remember { mutableStateListOf(selected) }
    LaunchedEffect(selected) { if (selected !in alive) alive.add(selected) }
    LaunchedEffect(Unit) {
        delay(1200)
        for (i in 0 until count) {
            if (i !in alive) {
                alive.add(i)
                delay(450)
            }
        }
    }

    // A text field left focused on a tab you walked away from would keep the keyboard up.
    val focus = LocalFocusManager.current
    LaunchedEffect(selected) { focus.clearFocus() }

    // New tab comes in from the side you moved towards; the old one leaves the other way.
    val last = remember { intArrayOf(selected) }
    val dir = remember(selected) {
        val d = if (selected >= last[0]) 1f else -1f
        last[0] = selected
        d
    }

    Box(modifier) {
        alive.forEach { index ->
            key(index) {
                val active = index == selected
                val progress = remember { Animatable(if (index == initial) 1f else 0f) }
                LaunchedEffect(active) { progress.animateTo(if (active) 1f else 0f, TabSpec) }

                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(if (active) 1f else 0f)
                        .then(if (active) Modifier else Modifier.clearAndSetSemantics { })
                        .graphicsLayer {
                            val p = progress.value
                            // The outgoing tab fades faster than the incoming one rises, so the two never pile up.
                            alpha = if (active) p else p * p
                            translationX = (1f - p) * dir * size.width * 0.08f * (if (active) 1f else -1f)
                        },
                ) {
                    content(index)
                    // A tab that is not on show is invisible but still there, so it must not catch touches.
                    if (!active) {
                        Box(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                awaitPointerEventScope { while (true) awaitPointerEvent() }
                            },
                        )
                    }
                }
            }
        }
    }
}
