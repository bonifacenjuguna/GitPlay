package com.gitplay.app.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo

/** Widest a page of text or cards gets; beyond this it is centred. */
val ReadableWidth = 880.dp

/** Tablets, unfolded foldables and phones on their side: navigation moves to a side rail. */
@Composable
fun useSideRail(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp >= 600 || (c.screenHeightDp < 480 && c.screenWidthDp > c.screenHeightDp)
}

/**
 * Keeps the app clear of a hinge that separates the screen (dual-screen phones, half-open foldables):
 * book posture uses the wider side, tabletop posture uses the top half.
 */
@Composable
fun HingeSafe(activity: Activity, content: @Composable () -> Unit) {
    val flow = remember(activity) { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
    val info by flow.collectAsStateWithLifecycle<WindowLayoutInfo?>(null)
    val fold = info?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull { it.isSeparating }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        var left = 0.dp
        var right = 0.dp
        var bottom = 0.dp
        if (fold != null) with(LocalDensity.current) {
            val b = fold.bounds
            if (fold.orientation == FoldingFeature.Orientation.VERTICAL) {
                val before = b.left.toDp()
                val after = maxWidth - b.right.toDp()
                if (before >= after) right = maxWidth - before else left = b.right.toDp()
            } else bottom = maxHeight - b.top.toDp()
        }
        Box(Modifier.fillMaxSize().absolutePadding(left = left, right = right, bottom = bottom)) { content() }
    }
}

/** For full-height screens built with weights: in landscape or split screen they scroll instead of being cut off. */
@Composable
fun ScrollWhenShort(minHeight: Dp = 640.dp, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = max(maxHeight, minHeight)
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(full)) { content() }
        }
    }
}
